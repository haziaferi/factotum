package com.hazia.factotum.data.sync

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.FileNotFoundException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContractDocumentsTest {

    /** Lists "root" with one file, and answers a directory deleted under it either way a provider does. */
    class Provider : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor? =
            when (DocumentsContract.getDocumentId(uri)) {
                "root" -> if (rootGone) null else MatrixCursor(projection).apply { addRow(arrayOf("a.json", "root/a.json", "application/octet-stream")) }
                "no-cursor" -> null
                else -> throw IllegalArgumentException("Failed to determine if ${DocumentsContract.getDocumentId(uri)} is child of root")
            }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
    }

    private val docs = run {
        Robolectric.setupContentProvider(Provider::class.java, AUTHORITY)
        ContractDocuments(RuntimeEnvironment.getApplication().contentResolver, DocumentsContract.buildTreeDocumentUri(AUTHORITY, "root"))
    }

    /** SPEC:R36: a directory deleted under a remembered id lists as empty, either way the provider says so, so the folder walks again. */
    @Test
    fun aDirectoryDeletedUnderItListsAsEmptyAndOnlyTheRootGoneIsUnreachable() {
        rootGone = false
        assertEquals(listOf(Documents.Doc("a.json", "root/a.json", false)), docs.children(null))
        assertEquals(emptyList(), docs.children("no-cursor"))
        assertEquals(emptyList(), docs.children("thrown"))
        rootGone = true
        assertFailsWith<FileNotFoundException> { docs.children(null) }
    }

    companion object {
        const val AUTHORITY = "test.docs"
        @Volatile var rootGone = false
    }
}
