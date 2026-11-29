package com.hazia.factotum.data.backup

/** How a backup folder chosen would stand to the sync folder; each is refused (SPEC:R215). */
enum class FolderClash { SAME, INSIDE, HOLDS }

/** A backup folder refused because of how it stands to the sync folder (SPEC:R215). */
class BackupFolderRefused(val clash: FolderClash) : Exception("the backup folder would be $clash the sync folder")

/**
 * How [backup] stands to [sync], or null when neither holds the other (SPEC:R215). Both are folders
 * as a shell keeps them: a Windows path, or a SAF tree URI on Android, read as its volume and path.
 * Names are compared without case, as Windows and Android's shared storage compare them.
 */
fun folderClash(backup: String, sync: String): FolderClash? {
    val b = segments(backup)
    val s = segments(sync)
    if (b.isEmpty() || s.isEmpty()) return null
    return when {
        b == s -> FolderClash.SAME
        b.size > s.size && b.subList(0, s.size) == s -> FolderClash.INSIDE
        s.size > b.size && s.subList(0, b.size) == b -> FolderClash.HOLDS
        else -> null
    }
}

/** The folder's names from its root: `C:\Sync\A` and `content://…/tree/primary%3ASync%2FA` both read as their drive or volume, then each name. */
internal fun segments(folder: String): List<String> =
    (treeDocument(folder) ?: folder).replace('\\', '/').split('/', ':')
        .filter { it.isNotEmpty() && it != "." }
        .map { it.lowercase() }

/** The document id of a SAF tree URI (`primary:Sync/A`), or null when [folder] is not one. */
private fun treeDocument(folder: String): String? {
    if (!folder.startsWith("content://")) return null
    val tree = folder.substringAfter("/tree/", "").substringBefore('/')
    return tree.takeIf { it.isNotEmpty() }?.let(::percentDecoded)
}

private fun percentDecoded(s: String): String {
    val out = StringBuilder()
    val bytes = mutableListOf<Byte>()
    var i = 0
    fun flush() {
        if (bytes.isNotEmpty()) out.append(bytes.toByteArray().decodeToString()).also { bytes.clear() }
    }
    while (i < s.length) {
        val hex = if (s[i] == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
        if (hex != null) {
            bytes += hex.toByte()
            i += 3
        } else {
            flush()
            out.append(s[i++])
        }
    }
    flush()
    return out.toString()
}
