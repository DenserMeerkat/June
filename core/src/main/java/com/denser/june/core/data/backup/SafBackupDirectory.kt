package com.denser.june.core.data.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.denser.june.core.domain.backup.BackupDirectory
import com.denser.june.core.domain.backup.BackupFile
import java.io.OutputStream

internal class SafBackupFile(
    private val contentResolver: ContentResolver,
    private var uri: Uri,
    override var name: String?,
    override var lastModified: Long,
    override val sizeBytes: Long?,
    override val isDirectory: Boolean
) : BackupFile {
    override val uriString: String
        get() = uri.toString()

    override fun openWriteStream(truncate: Boolean): OutputStream? {
        return contentResolver.openOutputStream(uri, if (truncate) "wt" else "w")
    }

    override fun renameTo(newName: String): Boolean {
        val renamedUri = runCatching {
            DocumentsContract.renameDocument(contentResolver, uri, newName)
        }.getOrNull() ?: return false
        uri = renamedUri
        name = newName
        lastModified = System.currentTimeMillis()
        return true
    }

    override fun delete(): Boolean {
        return runCatching {
            DocumentsContract.deleteDocument(contentResolver, uri)
        }.getOrDefault(false)
    }
}

internal class SafBackupDirectory(
    context: Context,
    private val treeUri: Uri,
    private val dirDoc: DocumentFile
) : BackupDirectory {
    private val contentResolver: ContentResolver = context.contentResolver

    override fun listFiles(): List<BackupFile> {
        return runCatching { queryChildrenSingleIpc() }.getOrNull()
            ?: dirDoc.listFiles().map { it.toSafBackupFile() }
    }

    override fun createZipFile(fileName: String): BackupFile? {
        return dirDoc.createFile("application/zip", fileName)?.toSafBackupFile(fallbackName = fileName)
    }

    private fun DocumentFile.toSafBackupFile(fallbackName: String? = null): SafBackupFile {
        return SafBackupFile(
            contentResolver = contentResolver,
            uri = uri,
            name = name ?: fallbackName,
            lastModified = lastModified(),
            sizeBytes = null,
            isDirectory = isDirectory
        )
    }

    private fun queryChildrenSingleIpc(): List<BackupFile>? {
        val parentDocId = DocumentsContract.getDocumentId(dirDoc.uri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        )

        val cursor = contentResolver.query(childrenUri, projection, null, null, null) ?: return null
        return cursor.use { c ->
            val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            if (idIdx < 0) return@use null
            val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val lastModIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

            buildList(c.count) {
                while (c.moveToNext()) {
                    val docId = c.getString(idIdx) ?: continue
                    val name = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else null
                    val mime = if (mimeIdx >= 0 && !c.isNull(mimeIdx)) c.getString(mimeIdx) else null
                    val lastMod = if (lastModIdx >= 0 && !c.isNull(lastModIdx)) c.getLong(lastModIdx) else 0L
                    val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else null
                    add(
                        SafBackupFile(
                            contentResolver = contentResolver,
                            uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
                            name = name,
                            lastModified = lastMod,
                            sizeBytes = size,
                            isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR
                        )
                    )
                }
            }
        }
    }
}
