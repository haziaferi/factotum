package com.hazia.factotum.data.sync

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.FileNotFoundException

/**
 * [Documents] over a tree the person granted with the system folder picker (`ACTION_OPEN_DOCUMENT_TREE`),
 * through `DocumentsContract`. Ids are document ids; null is the tree's own root.
 */
class ContractDocuments(private val resolver: ContentResolver, private val tree: Uri) : Documents {

    private val rootId: String = DocumentsContract.getTreeDocumentId(tree)

    private fun uri(id: String?) = DocumentsContract.buildDocumentUriUsingTree(tree, id ?: rootId)

    override fun children(dir: String?): List<Documents.Doc> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir ?: rootId)
        val columns = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE)
        val rows = gone(emptyList<Documents.Doc>().takeIf { dir != null }) {
            resolver.query(uri, columns, null, null, null)?.use { c ->
                buildList {
                    while (c.moveToNext()) add(Documents.Doc(c.getString(0), c.getString(1), c.getString(2) == Document.MIME_TYPE_DIR))
                }
            }
        }
        // A provider answers a directory deleted under it with no cursor as well (DocumentsProvider.query
        // does on FileNotFoundException): gone like the one above, so SafSyncFolder walks again.
        return rows ?: if (dir != null) emptyList() else throw FileNotFoundException("the sync folder cannot be listed: $tree")
    }

    /**
     * [block], or [whenGone] when the document it names was deleted under it, as Syncthing deletes a
     * peer's older segments while a pass reads: Android's external storage provider then throws
     * IllegalArgumentException ("Failed to determine if ... is child of ..."), not FileNotFoundException.
     * The tree's own root gone is no such case: [whenGone] is null there, and the pass reports the folder
     * unreachable.
     */
    private inline fun <T> gone(whenGone: T?, block: () -> T?): T? = try {
        block()
    } catch (e: IllegalArgumentException) {
        if (whenGone == null) throw FileNotFoundException(e.message) else whenGone
    }

    override fun createFile(dir: String?, name: String): String = create(dir, OCTET, name)

    override fun createDirectory(dir: String?, name: String): String = create(dir, Document.MIME_TYPE_DIR, name)

    private fun create(dir: String?, mime: String, name: String): String {
        val made = DocumentsContract.createDocument(resolver, uri(dir), mime, name)
            ?: throw FileNotFoundException("cannot make $name in the sync folder")
        return DocumentsContract.getDocumentId(made)
    }

    override fun write(id: String, bytes: ByteArray) {
        // "wt": "w" alone does not truncate on some providers, which would leave an old tail.
        resolver.openOutputStream(uri(id), "wt")?.use { it.write(bytes) } ?: throw FileNotFoundException("cannot write $id")
    }

    override fun read(id: String): ByteArray? = try {
        gone(null) { resolver.openInputStream(uri(id))?.use { it.readBytes() } }
    } catch (_: FileNotFoundException) {
        null
    }

    override fun start(id: String, count: Int): ByteArray? = try {
        gone(null) { resolver.openInputStream(uri(id))?.use { it.start(count) } }
    } catch (_: FileNotFoundException) {
        null
    }

    override fun size(id: String): Long? = try {
        gone(null) {
            resolver.query(uri(id), arrayOf(Document.COLUMN_SIZE), null, null, null)?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }
        }
    } catch (_: FileNotFoundException) {
        null
    }

    override fun rename(id: String, name: String): String {
        val renamed = DocumentsContract.renameDocument(resolver, uri(id), name) ?: return id
        return DocumentsContract.getDocumentId(renamed)
    }

    /** Deleting a document already gone does nothing. */
    override fun delete(id: String) {
        try {
            gone(null) { DocumentsContract.deleteDocument(resolver, uri(id)) }
        } catch (_: FileNotFoundException) {
        }
    }

    private companion object {
        // Not application/json: some providers then add an extension to the name.
        const val OCTET = "application/octet-stream"
    }
}
