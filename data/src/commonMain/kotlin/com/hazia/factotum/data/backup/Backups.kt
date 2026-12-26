package com.hazia.factotum.data.backup

import com.hazia.factotum.core.image.BlobName
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.Factotum
import com.hazia.factotum.data.image.sha256Hex
import com.hazia.factotum.data.image.verified
import com.hazia.factotum.data.settings.BackedUpSetting
import com.hazia.factotum.data.settings.SettingsBackup
import com.hazia.factotum.data.settings.VALUE
import com.hazia.factotum.data.sync.RecordCodec
import com.hazia.factotum.data.sync.RowRecord
import com.hazia.factotum.data.sync.SyncFolder
import com.hazia.factotum.data.sync.TEMP_PREFIX
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What asking for a backup did (SPEC:R216). */
sealed interface BackupOutcome {
    /** Written to [path] in the backup folder. */
    data class Made(val path: String) : BackupOutcome

    /** This device's last automatic backup is less than a day old. */
    data object NotDue : BackupOutcome

    /** Nothing a backup carries changed since this device's last automatic backup. */
    data object Unchanged : BackupOutcome

    /** No backup folder chosen (SPEC:R215). */
    data object NoFolder : BackupOutcome

    /** No passphrase set on this device, which has no backup of its own in the folder (SPEC:R218). */
    data object NoPassphrase : BackupOutcome

    /**
     * This device's passphrase reads as no secret while its own earlier backups are in the folder: none
     * is written until it is entered again or a new one is set (SPEC:R235).
     */
    data object PassphraseLost : BackupOutcome
}

/** What was entered as the lost passphrase does not open this device's last backup (SPEC:R235). */
class PassphraseNotTheLast : Exception("That passphrase doesn't open your last backup. Try again, or set a new one.")

/** This device could not keep what a restore merged, as with its storage full: the backup folder is not at fault (SPEC:R219). */
class RestoreNotSaved(cause: Exception) : Exception("this device could not keep what the backup holds", cause)

/** What a backup restore did (SPEC:R219). */
sealed interface RestoreOutcome {
    /**
     * Merged: [changed] rows and purges, and [pictures] pictures brought back. [leftOut] counts the
     * lines of each table this version lacks, which the app says it left out; [picturesMissing] the
     * pictures the backup names that its folder no longer held whole.
     */
    data class Restored(val changed: Int, val pictures: Int, val leftOut: Map<String, Int>, val picturesMissing: Int) : RestoreOutcome

    /** Neither this device's passphrase nor the one given opens the file (SPEC:R218). */
    data object NeedsPassphrase : RestoreOutcome

    /** The file is no backup this version reads. */
    data object NotABackup : RestoreOutcome
}

/** A backup's file name (SPEC:R217): `factotum-<auto|export>-<device>-<yyyymmddThhmmssmmmZ>.fbak`. */
data class BackupName(val automatic: Boolean, val device: String, val madeAt: Long) {
    val path: String get() = "factotum-${if (automatic) AUTO else EXPORT}-$device-${utc(madeAt)}.fbak"

    companion object {
        private const val AUTO = "auto"
        private const val EXPORT = "export"
        private val NAME = Regex("""factotum-($AUTO|$EXPORT)-([^-/]+)-(\d{8}T\d{9}Z)\.fbak""")

        fun parse(name: String): BackupName? = NAME.matchEntire(name)?.let { m ->
            BackupName(m.groupValues[1] == AUTO, m.groupValues[2], millis(m.groupValues[3]) ?: return null)
        }
    }
}

/**
 * When a due backup last found nothing changed, and in which backup folder, so [Backups.backupIfDue]
 * reads the whole database at most hourly. In memory only: a shell keeps one for as long as the app runs.
 */
internal class BackupCheck {
    @kotlin.concurrent.Volatile var foundUnchanged: Pair<String, Long>? = null
}

/**
 * The app's own backup (SPEC:R213): sealed JSON files in the folder the person chose (SPEC:R215),
 * which apps like Syncthing-fork carry off the device.
 *
 * - [backupIfDue] at a start or a sync pass (on Android, in `devicePass`): one automatic backup a
 *   day, only when something it carries changed; this device's newest [keep] are kept (SPEC:R216).
 * - [export] whenever the person asks: a manual export, never deleted by the app (SPEC:R216).
 * - [restore] merges a backup or manual export into what this device holds (SPEC:R219).
 *
 * [folder] opens the backup folder this device keeps in `backup_folder`.
 */
internal class Backups(
    private val app: Factotum,
    private val device: String,
    private val folder: (String) -> SyncFolder,
    /** A cipher for one run (a backup, an export, a restore): it derives a key once for all the files of that run (SPEC:R218). */
    private val newCipher: () -> BackupCipher,
    private val wallMillis: () -> Long,
    private val lastCheck: BackupCheck,
    private val keep: Int = KEEP,
) {
    private val settings = app.settings

    /**
     * Saves [path] as this device's backup folder, refusing the sync folder, a folder inside it and
     * one holding it (SPEC:R215).
     */
    suspend fun chooseFolder(path: String) {
        val sync = settings.get(Settings.SYNC_FOLDER)
        if (sync.isNotEmpty()) folderClash(path, sync)?.let { throw BackupFolderRefused(it) }
        settings.set(Settings.BACKUP_FOLDER, path)
    }

    /**
     * Sets the passphrase this device's backups are sealed with, once (SPEC:R218); it stays in the
     * secret store. A different one later is refused: a picture is sealed once and named by every
     * later backup, so under a new passphrase those backups would restore without it.
     *
     * With none held after earlier backups of this device, the passphrase was lost: one that does not
     * open the last of them is a slip and is refused, unless the person sets it [asNew] (SPEC:R235).
     */
    suspend fun setPassphrase(passphrase: String, asNew: Boolean = false) {
        require(passphrase.isNotEmpty()) { "a passphrase cannot be empty" }
        val held = settings.get(Settings.BACKUP_PASSPHRASE)
        check(held.isEmpty() || held == passphrase) { "this device's backup passphrase is set; changing it is not ruled" }
        if (held.isEmpty() && !asNew && !opensLast(passphrase)) throw PassphraseNotTheLast()
        settings.set(Settings.BACKUP_PASSPHRASE, passphrase)
    }

    /**
     * Whether [passphrase] opens this device's last backup in its folder: told by the key id in the
     * header, or by opening one written before key ids. One that cannot be read says nothing, so the
     * one before it is asked; true when none is left to ask.
     */
    private suspend fun opensLast(passphrase: String): Boolean {
        val dir = folder(settings.get(Settings.BACKUP_FOLDER).ifEmpty { return true })
        val made = own(dir).sortedByDescending { it.first.madeAt }.ifEmpty { return true }
        val cipher = newCipher()
        for ((_, path) in made) {
            val header = headerOf(cipher, dir, path) ?: continue
            val id = keyIdOf(header) ?: return dir.read(path)?.let { cipher.open(passphrase, it) } != null
            return id == cipher.keyId(passphrase, device)
        }
        return true
    }

    /**
     * An automatic backup when this device's last is a day old or more, or there is none, and only
     * when something a backup carries changed since that one (SPEC:R216). Finding nothing changed
     * reads the whole database, so once it has, the next check waits an hour: a change made since is
     * backed up that much later, never left out.
     */
    suspend fun backupIfDue(): BackupOutcome {
        val path = settings.get(Settings.BACKUP_FOLDER).ifEmpty { return BackupOutcome.NoFolder }
        val dir = folder(path)
        val now = wallMillis()
        // One dated after now, made while the clock ran ahead, is not the last: taken as it, it would
        // hold every backup back until that date (SPEC:R216).
        val newest = own(dir).filter { it.first.automatic && it.first.madeAt <= now }.maxByOrNull { it.first.madeAt }
        if (newest != null && now - newest.first.madeAt < DAY_MILLIS) return BackupOutcome.NotDue
        lastCheck.foundUnchanged?.let { (at, checked) -> if (newest != null && at == path && now >= checked && now - checked < RECHECK_MILLIS) return BackupOutcome.Unchanged }
        val cipher = newCipher()
        val content = content()
        val last = newest?.let { headerOf(cipher, dir, it.second) }
        if (last != null && digestOf(last) == content.digest(carried(content, dir, keyIdOf(last)))) {
            lastCheck.foundUnchanged = path to now
            return BackupOutcome.Unchanged
        }
        // Only now, so a lost passphrase is told when a backup is due, not before (SPEC:R235).
        val passphrase = settings.get(Settings.BACKUP_PASSPHRASE).ifEmpty { return noPassphrase(dir) }
        val made = write(cipher, dir, passphrase, content, BackupName(automatic = true, device, now))
        rotate(dir, now)
        collectPictures(cipher, dir)
        return made
    }

    /** A manual export, made whenever the person asks; the app never deletes it (SPEC:R216). */
    suspend fun export(): BackupOutcome {
        val dir = folder(settings.get(Settings.BACKUP_FOLDER).ifEmpty { return BackupOutcome.NoFolder })
        val passphrase = settings.get(Settings.BACKUP_PASSPHRASE).ifEmpty { return noPassphrase(dir) }
        val cipher = newCipher()
        val made = write(cipher, dir, passphrase, content(), BackupName(automatic = false, device, wallMillis()))
        collectPictures(cipher, dir)
        return made
    }

    /**
     * Restores the backup or manual export at [path] in the backup folder (SPEC:R219), opened with
     * this device's passphrase, or else [passphrase] (SPEC:R218). Its rows merge as an import's do;
     * its settings part restores as R123 rules, so only known settings with values they take, and
     * app lock never on; its pictures come back when this device lacks them. A row that takes back a
     * purge owes the next import a read of every file, kept in the database (SPEC:R28).
     */
    suspend fun restore(path: String, passphrase: String? = null): RestoreOutcome {
        val dir = folder(settings.get(Settings.BACKUP_FOLDER).ifEmpty { return RestoreOutcome.NotABackup })
        val cipher = newCipher()
        // By its first bytes: any file can be picked, and reading a long film whole would end the app out of memory.
        if (dir.start(path, cipher.mark.size)?.contentEquals(cipher.mark) != true) return RestoreOutcome.NotABackup
        val sealed = dir.read(path) ?: return RestoreOutcome.NotABackup
        if (cipher.header(sealed) == null) return RestoreOutcome.NotABackup
        val tried = listOfNotNull(settings.get(Settings.BACKUP_PASSPHRASE).ifEmpty { null }, passphrase).distinct()
        val (opener, plain) = tried.firstNotNullOfOrNull { p -> cipher.open(p, sealed)?.let { p to it } } ?: return RestoreOutcome.NeedsPassphrase
        // Read only once the file opened, so the seal vouches for it: the key its pictures were written under (SPEC:R235).
        val keyId = keyIdOf(cipher.header(sealed)?.let(::parseHeader))
        val parsed = readBody(plain) ?: return RestoreOutcome.NotABackup
        val (maker, records, body) = parsed

        // The settings part goes through R123's restore, not the merge: only settings this version knows.
        val personal = mutableMapOf<String, BackedUpSetting>()
        val lines = mutableListOf<String>()
        for (element in records) {
            val text = element.toString()
            val row = (runCatching { RecordCodec.decode(text) }.getOrNull() as? RowRecord)?.row
            if (row?.table == SETTING_TABLE) {
                val group = row.groups[VALUE] ?: continue
                personal[row.id.removePrefix(SETTING_ID)] = BackedUpSetting(group.values[VALUE] as? String, group.stamp.hlc, group.stamp.device)
            } else {
                lines += text
            }
        }
        // This device's own backup holds its own past: read as its own files are, it asks nothing (SPEC:R219).
        // Its purges merge as an import's do, so an earlier one leaves a later purge here as it is (SPEC:R27).
        val merged = saving { app.sync.restore(lines, own = maker == device) }
        val prefs = (body[PREFS_KEY] as? JsonObject)?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.takeIf { it.isString }?.let { k to it.content } }?.toMap().orEmpty()
        saving { settings.restore(SettingsBackup(personal, prefs)) }

        var pictures = 0
        var missing = 0
        val names = (body[PICTURES_KEY] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.orEmpty()
        for (name in names) {
            if (!BlobName.isValid(name) || app.blobs.size(name) != null) continue
            val bytes = dir.read(picturePath(maker, pictureFile(name, keyId)))?.let { cipher.open(opener, it) }?.takeIf { sha256Hex(it) == BlobName.hashOf(name) }
            if (bytes == null) missing++ else saving { app.blobs.write(name, bytes) }.also { pictures++ }
        }
        return RestoreOutcome.Restored(merged.changed, pictures, merged.leftOut, missing)
    }

    /** [write] to this device's own storage; its failure is told apart from one of the backup folder. */
    private inline fun <T> saving(write: () -> T): T = try {
        write()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw RestoreNotSaved(e)
    }

    /**
     * The maker, the records and the whole body of a backup's JSON, or null when it is no backup this
     * version reads: not JSON, another format, or a maker that is not one name, which a picture's
     * path is built from.
     */
    private fun readBody(plain: ByteArray): Triple<String, JsonArray, JsonObject>? {
        val body = try {
            Json.parseToJsonElement(plain.decodeToString()) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        } ?: return null
        if ((body[FORMAT_KEY] as? JsonPrimitive)?.content != FORMAT.toString()) return null
        val maker = (body[DEVICE_KEY] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        if (!ONE_NAME.matches(maker)) return null
        val records = body[RECORDS_KEY] as? JsonArray ?: return null
        return Triple(maker, records, body)
    }

    /** This device's backups and manual exports in [dir], by name, with their paths. */
    private fun own(dir: SyncFolder): List<Pair<BackupName, String>> =
        dir.list("").mapNotNull { n -> BackupName.parse(n)?.takeIf { it.device == device }?.let { it to n } }

    /** No passphrase: lost, when this device's own backups are in [dir] (SPEC:R235), or never set. */
    private fun noPassphrase(dir: SyncFolder): BackupOutcome =
        if (own(dir).isEmpty()) BackupOutcome.NoPassphrase else BackupOutcome.PassphraseLost

    /** What a backup carries (SPEC:R217): the pictures its rows name are [named], of which this device holds [held]. */
    private class Content(val records: List<String>, val prefs: Map<String, String>, val named: List<String>, val held: Set<String>) {
        /**
         * The digest of it with only the pictures [sealed], leaving out when and how the backup was made: one
         * the backup had to leave out makes the next backup due once a good copy is back (SPEC:R216).
         */
        fun digest(sealed: List<String>): String = sha256Hex(JsonObject(mapOf(
            RECORDS_KEY to JsonArray(records.map { JsonPrimitive(it) }),
            PREFS_KEY to JsonObject(prefs.mapValues { JsonPrimitive(it.value) }),
            PICTURES_KEY to JsonArray(sealed.map { JsonPrimitive(it) }),
        )).toString().encodeToByteArray())
    }

    private suspend fun content(): Content {
        val records = app.sync.records().sorted()
        val prefs = settings.export().device.toSortedMap()
        // Every picture a synced row names, a block's or an item's (SPEC:R220), the Trash's included; History is the device's own (SPEC:R149).
        // An open notice's too: the picture a sync replaced, which it still offers to put back (SPEC:R170).
        val named = app.db.pageDao().pictured().mapNotNull { it.image } + app.db.pageDao().lostImages() + app.db.itemDao().pictured().mapNotNull { it.picture }
        return Content(records, prefs, named.distinct().sorted(), app.blobs.list().toSet())
    }

    /**
     * The pictures of [content] a backup under the key [keyId] names: those this device holds, and those sealed
     * already whose copy here is gone since, or the rotation would collect what may be the last good copy.
     */
    private fun carried(content: Content, dir: SyncFolder, keyId: String?): List<String> {
        val sealed = dir.list(pictureDir(device)).toSet()
        return content.named.filter { it in content.held || pictureFile(it, keyId) in sealed }
    }

    private fun write(cipher: BackupCipher, dir: SyncFolder, passphrase: String, content: Content, name: BackupName): BackupOutcome {
        // What a write the app was stopped in left beside the backups: nothing reads it, and each is as large as a backup.
        for (left in dir.list("")) if (left.startsWith(TEMP_PREFIX) && BackupName.parse(left.removePrefix(TEMP_PREFIX))?.device == device) dir.delete(left)
        // A picture is written once under each passphrase: one sealed under another stays for the backups that name it (SPEC:R235).
        val keyId = cipher.keyId(passphrase, device)
        val pictures = carried(content, dir, keyId)
        val sealed = pictures.filter { picture ->
            val path = picturePath(device, pictureFile(picture, keyId))
            if (dir.size(path) != null) return@filter true
            // Never a copy damaged here: sealed once, it would stand for the picture in every later backup.
            val bytes = verified(app.blobs, picture) ?: return@filter false
            dir.replace(path, cipher.seal(passphrase, ByteArray(0), bytes))
            true
        }
        val body = JsonObject(mapOf(
            FORMAT_KEY to JsonPrimitive(FORMAT),
            DEVICE_KEY to JsonPrimitive(device),
            MADE_KEY to JsonPrimitive(name.madeAt),
            KIND_KEY to JsonPrimitive(if (name.automatic) "auto" else "export"),
            PREFS_KEY to JsonObject(content.prefs.mapValues { JsonPrimitive(it.value) }),
            PICTURES_KEY to JsonArray(pictures.map { JsonPrimitive(it) }),
            RECORDS_KEY to JsonArray(content.records.map { Json.parseToJsonElement(it) }),
        ))
        val header = JsonObject(mapOf(
            FORMAT_KEY to JsonPrimitive(FORMAT),
            DIGEST_KEY to JsonPrimitive(content.digest(sealed)),
            PICTURES_KEY to JsonArray(pictures.map { JsonPrimitive(it) }),
            KEY_ID_KEY to JsonPrimitive(keyId),
        ))
        dir.replace(name.path, cipher.seal(passphrase, header.toString().encodeToByteArray(), body.toString().encodeToByteArray()))
        return BackupOutcome.Made(name.path)
    }

    /**
     * Keeps this device's newest [keep] automatic backups; never a manual export, nor another device's file
     * (SPEC:R216). One dated after [now], made while the clock ran ahead, is older than any dated before it: taken
     * as the newest, seven of them would have the backup just made deleted at once.
     */
    private fun rotate(dir: SyncFolder, now: Long) {
        own(dir).filter { it.first.automatic }.sortedWith(compareBy({ it.first.madeAt > now }, { -it.first.madeAt })).drop(keep).forEach { dir.delete(it.second) }
    }

    /** Deletes this device's pictures that none of its backups or manual exports names any more (SPEC:R217). */
    private fun collectPictures(cipher: BackupCipher, dir: SyncFolder) {
        val headers = own(dir).map { (_, path) -> headerOf(cipher, dir, path) }
        // A file whose header does not read might name any picture: none is collected while it is there.
        if (headers.any { it == null }) return
        val named = headers.flatMap { h ->
            val keyId = keyIdOf(h)
            (h?.get(PICTURES_KEY) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content?.let { p -> pictureFile(p, keyId) } }.orEmpty()
        }.toSet()
        for (file in dir.list(pictureDir(device))) if (file !in named) dir.delete(picturePath(device, file))
    }

    /** The plain header of the backup at [path], read without the rest: every backup and export here is asked for its own after each new one. */
    private fun headerOf(cipher: BackupCipher, dir: SyncFolder, path: String): JsonObject? {
        val needs = dir.start(path, cipher.lead)?.let(cipher::headerNeeds) ?: return null
        // Never more than the file holds, whatever length its header claims.
        if (needs > (dir.size(path) ?: return null)) return null
        return dir.start(path, needs.toInt())?.let(cipher::header)?.let(::parseHeader)
    }

    private fun parseHeader(bytes: ByteArray): JsonObject? =
        runCatching { Json.parseToJsonElement(bytes.decodeToString()) as? JsonObject }.getOrNull()

    /** The key id a backup's header names, or null for one written before key ids, whose pictures are named by their hash alone. */
    private fun keyIdOf(header: JsonObject?): String? =
        (header?.get(KEY_ID_KEY) as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { ONE_NAME.matches(it) }

    private fun digestOf(header: JsonObject): String? = (header[DIGEST_KEY] as? JsonPrimitive)?.content

    companion object {
        /** How many automatic backups a device keeps (SPEC:R216). */
        const val KEEP = 7
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
        /** How long a due backup that found nothing changed waits before it looks again. */
        const val RECHECK_MILLIS = 60L * 60 * 1000
        private const val FORMAT = 1
        private const val FORMAT_KEY = "factotum_backup"
        private const val DEVICE_KEY = "device"
        private const val MADE_KEY = "made"
        private const val KIND_KEY = "kind"
        private const val PREFS_KEY = "device_prefs"
        private const val PICTURES_KEY = "pictures"
        private const val RECORDS_KEY = "records"
        private const val DIGEST_KEY = "digest"
        private const val KEY_ID_KEY = "key"
        private const val SETTING_TABLE = "setting"
        private const val SETTING_ID = "setting:"
        private const val PICTURES = "pictures"
        /** A device id as a picture's path takes it: one name, never a path. */
        private val ONE_NAME = Regex("""[A-Za-z0-9_]+""")

        fun pictureDir(device: String) = "$PICTURES/$device"
        fun picturePath(device: String, file: String) = "${pictureDir(device)}/$file"

        /** A picture's file name under the key [keyId], or its blob name alone in a backup written before key ids (SPEC:R235). */
        fun pictureFile(name: String, keyId: String?) = keyId?.let { "$it-$name" } ?: name
    }
}

/** [millis] as `yyyymmddThhmmssmmmZ`, in UTC. */
internal fun utc(millis: Long): String {
    val days = millis.floorDiv(86_400_000L)
    val inDay = millis.mod(86_400_000L)
    val (y, m, d) = civil(days)
    fun p(v: Long, n: Int) = v.toString().padStart(n, '0')
    return "${p(y, 4)}${p(m, 2)}${p(d, 2)}T${p(inDay / 3_600_000, 2)}${p(inDay / 60_000 % 60, 2)}${p(inDay / 1000 % 60, 2)}${p(inDay % 1000, 3)}Z"
}

private fun millis(stamp: String): Long? {
    val y = stamp.substring(0, 4).toLong()
    val m = stamp.substring(4, 6).toLong()
    val d = stamp.substring(6, 8).toLong()
    val h = stamp.substring(9, 11).toLong()
    val mi = stamp.substring(11, 13).toLong()
    val s = stamp.substring(13, 15).toLong()
    val ms = stamp.substring(15, 18).toLong()
    if (m !in 1..12 || d !in 1..31 || h > 23 || mi > 59 || s > 59) return null
    return days(y, m, d) * 86_400_000L + h * 3_600_000 + mi * 60_000 + s * 1000 + ms
}

/** Howard Hinnant's civil-from-days: the proleptic Gregorian date of a day count from 1970-01-01. */
private fun civil(z0: Long): Triple<Long, Long, Long> {
    val z = z0 + 719_468
    val era = z.floorDiv(146_097L)
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    return Triple(yoe + era * 400 + if (m <= 2) 1 else 0, m, d)
}

/** Howard Hinnant's days-from-civil, the inverse of [civil]. */
private fun days(y0: Long, m: Long, d: Long): Long {
    val y = if (m <= 2) y0 - 1 else y0
    val era = y.floorDiv(400L)
    val yoe = y - era * 400
    val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146_097 + doe - 719_468
}
