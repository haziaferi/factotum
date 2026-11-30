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
        return resolver.query(uri, columns, null, null, null)?.use { c ->
            buildList {
                while (c.moveToNext()) add(Documents.Doc(c.getString(0), c.getString(1), c.getString(2) == Document.MIME_TYPE_DIR))
            }
        } ?: throw FileNotFoundException("the sync folder cannot be listed: $tree")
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
        resolver.openInputStream(uri(id))?.use { it.readBytes() }
    } catch (_: FileNotFoundException) {
        null
    }

    override fun size(id: String): Long? =
        resolver.query(uri(id), arrayOf(Document.COLUMN_SIZE), null, null, null)?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }

    override fun rename(id: String, name: String): String {
        val renamed = DocumentsContract.renameDocument(resolver, uri(id), name) ?: return id
        return DocumentsContract.getDocumentId(renamed)
    }

    override fun delete(id: String) {
        DocumentsContract.deleteDocument(resolver, uri(id))
    }

    private companion object {
        // Not application/json: some providers then add an extension to the name.
        const val OCTET = "application/octet-stream"
    }
}
