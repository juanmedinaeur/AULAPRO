package com.aulapro.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class StoredFile(val name: String, val mime: String, val storedName: String, val size: Long)

/** Guarda una copia privada de cada adjunto: sigue disponible aunque se mueva el original. */
class DocumentStore(private val context: Context) {
    private val folder get() = File(context.filesDir, "documents").apply { mkdirs() }

    suspend fun copy(uri: Uri): StoredFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name = "documento"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) name = cursor.getString(0) ?: name
        }
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val extension = name.substringAfterLast('.', "").filter { it.isLetterOrDigit() }.take(8)
        val storedName = UUID.randomUUID().toString() + if (extension.isEmpty()) "" else ".$extension"
        val target = File(folder, storedName)
        try {
            var total = 0L
            requireNotNull(resolver.openInputStream(uri)) { "No se pudo abrir el archivo" }.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        require(total <= MAX_BYTES) { "El archivo supera 25 MB" }
                        output.write(buffer, 0, n)
                    }
                }
            }
            StoredFile(name, mime, storedName, total)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    fun delete(storedName: String) {
        File(folder, storedName).delete()
    }

    /** Intent para abrir el adjunto con la app que elija el usuario (solo lectura). */
    fun openIntent(document: DocumentEntity): Intent {
        val file = File(folder, document.storedName)
        require(file.exists()) { "El archivo ya no está en el teléfono" }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file, document.name)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, document.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private companion object {
        const val MAX_BYTES = 25L * 1024 * 1024
    }
}
