package com.hazia.factotum.data

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SPEC:R214: Android's own backup is off: the manifest sets `allowBackup="false"`, and Auto Backup,
 * cloud backup and device transfer each exclude every domain. SPEC:R32: each also names the device-id
 * file. It runs here, with the gate, because the shell has no tests of its own; it reads the shell's
 * files from the repository, since the test runs in `data/`.
 */
class AndroidBackupRulesTest {

    private val main = File("../android/src/main")
    private val ns = "http://schemas.android.com/apk/res/android"

    /** Every domain Android's backup rules name, the device-protected ones included. */
    private val domains = listOf(
        "root", "file", "database", "sharedpref", "external",
        "device_root", "device_file", "device_database", "device_sharedpref",
    )

    private fun read(path: String): Element =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(File(main, path)).documentElement

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>().filter { it.tagName == tag }

    private fun Element.excludes(domain: String, path: String) =
        children("exclude").any { it.getAttribute("domain") == domain && it.getAttribute("path") == path }

    private fun Element.excludesTheDeviceId() = excludes("file", DEVICE_ID_FILE)

    private fun Element.domainsLeftIn() = domains.filterNot { excludes(it, ".") }

    /** The three rule sets Android reads: Android 11's Auto Backup, and Android 12's cloud backup and device transfer. */
    private fun ruleSets(): Map<String, Element> {
        val extraction = read("res/xml/data_extraction_rules.xml")
        return mapOf(
            "full-backup-content" to read("res/xml/backup_rules.xml"),
            "cloud-backup" to extraction.children("cloud-backup").single(),
            "device-transfer" to extraction.children("device-transfer").single(),
        )
    }

    @Test
    fun theManifestTurnsBackupOffAndNamesBothRuleFiles() {
        val app = read("AndroidManifest.xml").children("application").single()

        assertEquals("false", app.getAttributeNS(ns, "allowBackup"))
        assertEquals("@xml/backup_rules", app.getAttributeNS(ns, "fullBackupContent"))
        assertEquals("@xml/data_extraction_rules", app.getAttributeNS(ns, "dataExtractionRules"))
    }

    @Test
    fun everyBackupExcludesEveryDomain() {
        for ((name, rules) in ruleSets()) {
            assertEquals(emptyList(), rules.domainsLeftIn(), name)
            assertTrue(rules.children("include").isEmpty(), "$name includes nothing")
        }
    }

    @Test
    fun everyBackupLeavesTheDeviceIdOut() {
        for ((name, rules) in ruleSets()) {
            assertTrue(rules.excludesTheDeviceId(), name)
        }
    }
}
