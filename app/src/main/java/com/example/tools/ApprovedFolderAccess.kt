package com.example.tools

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.InputStream
import java.io.OutputStream

/**
 * Access to a user-approved folder selected with ACTION_OPEN_DOCUMENT_TREE.
 *
 * Android deliberately does not grant unrestricted filesystem access to ordinary apps.
 * This bridge uses the Storage Access Framework and persisted URI permissions instead.
 * Call [rememberGrant] with the result URI and grant flags from the picker result.
 */
class ApprovedFolderAccess(
    private val resolver: ContentResolver
) {
    fun rememberGrant(treeUri: Uri, resultFlags: Int) {
        val requestedFlags = resultFlags and
            (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        if (requestedFlags != 0) {
            try {
                resolver.takePersistableUriPermission(treeUri, requestedFlags)
                return
            } catch (_: SecurityException) {
                // Fall back to read-only below if write persistence was denied by provider.
            }
        }
        resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun releaseGrant(treeUri: Uri) {
        resolver.releasePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
    }

    fun listChildren(
        treeUri: Uri,
        parentDocumentId: String = DocumentsContract.getTreeDocumentId(treeUri)
    ): List<ApprovedDocument> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val results = mutableListOf<ApprovedDocument>()
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modifiedColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (cursor.moveToNext()) {
                results += ApprovedDocument(
                    documentId = cursor.getString(idColumn),
                    name = cursor.getString(nameColumn) ?: "Untitled",
                    mimeType = cursor.getString(mimeColumn).orEmpty(),
                    sizeBytes = sizeColumn.takeIf { it >= 0 && !cursor.isNull(it) }?.let(cursor::getLong),
                    lastModifiedMillis = modifiedColumn.takeIf { it >= 0 && !cursor.isNull(it) }?.let(cursor::getLong)
                )
            }
        }
        return results.sortedWith(
            compareByDescending<ApprovedDocument> { it.isDirectory }
                .thenBy { it.name.lowercase() }
        )
    }

    fun openForRead(treeUri: Uri, documentId: String): InputStream? {
        val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
        return resolver.openInputStream(documentUri)
    }

    fun openForWrite(treeUri: Uri, documentId: String, truncate: Boolean = true): OutputStream? {
        val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
        return resolver.openOutputStream(documentUri, if (truncate) "wt" else "wa")
    }

    fun createTextFile(treeUri: Uri, parentDocumentId: String, displayName: String): Uri {
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocumentId)
        return DocumentsContract.createDocument(
            resolver,
            parentUri,
            "text/plain",
            displayName
        ) ?: error("The selected document provider could not create the file.")
    }

    fun delete(treeUri: Uri, documentId: String): Boolean {
        val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
        return DocumentsContract.deleteDocument(resolver, documentUri)
    }

    fun hasPersistedAccess(treeUri: Uri): Boolean =
        resolver.persistedUriPermissions.any { permission ->
            permission.uri == treeUri && (permission.isReadPermission || permission.isWritePermission)
        }
}

data class ApprovedDocument(
    val documentId: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long?,
    val lastModifiedMillis: Long?
) {
    val isDirectory: Boolean
        get() = mimeType == DocumentsContract.Document.MIME_TYPE_DIR
}
