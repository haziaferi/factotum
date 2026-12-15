package com.hazia.factotum.data.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** SPEC:R219: a picked file's place in the backup folder, found where the provider's ids (`doc0`, `doc1`…) are not paths. */
class DocumentPathTest {
    private val docs = SafDocuments()
    private val top = docs.createFile(null, "factotum-export-phone-20261214T100000000Z.fbak")
    private val old = docs.createDirectory(null, "old")
    private val nested = docs.createFile(old, "factotum-auto-phone-20261201T100000000Z.fbak")
    private val deep = docs.createDirectory(docs.createDirectory(docs.createDirectory(old, "a"), "b"), "c")
    private val tooDeep = docs.createFile(deep, "factotum-auto-phone-20261101T100000000Z.fbak")

    @Test
    fun aFileIsFoundByItsIdWithItsPathUnderTheFolder() {
        assertEquals("factotum-export-phone-20261214T100000000Z.fbak", docs.pathOf(top))
        assertEquals("old/factotum-auto-phone-20261201T100000000Z.fbak", docs.pathOf(nested))
    }

    @Test
    fun anIdTheFolderDoesNotHoldIsNotFound() {
        assertNull(docs.pathOf("doc999"))
        // A folder's id names no file to restore.
        assertNull(docs.pathOf(old))
    }

    @Test
    fun theWalkStopsThreeFoldersDown() {
        assertNull(docs.pathOf(tooDeep))
        assertEquals("old/a/b/c/factotum-auto-phone-20261101T100000000Z.fbak", docs.pathOf(tooDeep, depth = 4))
    }
}
