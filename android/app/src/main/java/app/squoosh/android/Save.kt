package app.squoosh.android

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object Save {

    /** Save to Pictures/Squoosh in the gallery. Returns true on success. */
    fun saveToGallery(context: Context, bytes: ByteArray, fileName: String, mime: String): Boolean {
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= 29) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Squoosh")
                } else {
                    @Suppress("DEPRECATION")
                    put(MediaStore.Images.Media.DATA, "/sdcard/Pictures/Squoosh/$fileName")
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Share a single file via the system share sheet. */
    fun shareFile(context: Context, bytes: ByteArray, fileName: String, mime: String) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, fileName)
        file.outputStream().use { it.write(bytes) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share $fileName"))
    }

    /** Stream a ZIP of (name, bytes) pairs to a user-picked document. */
    fun writeZipToUri(context: Context, uri: Uri, items: List<Pair<String, ByteArray>>): Boolean {
        return try {
            val stream = context.contentResolver.openOutputStream(uri) ?: return false
            stream.use { raw ->
                ZipOutputStream(raw).use { zip ->
                    for ((name, bytes) in items) {
                        zip.putNextEntry(ZipEntry(name))
                        zip.write(bytes)
                        zip.closeEntry()
                    }
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Share a ZIP of all results via the system share sheet. */
    fun shareZip(context: Context, items: List<Pair<String, ByteArray>>, zipName: String) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, zipName)
        file.outputStream().use { stream ->
            ZipOutputStream(stream).use { zip ->
                for ((name, bytes) in items) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share $zipName"))
    }
}
