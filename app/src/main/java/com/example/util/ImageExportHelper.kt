package com.example.util

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.WhatsAppAppPreference
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

enum class ExportImageFormat(
    val extension: String,
    val mimeType: String,
    val label: String,
    val compressFormat: Bitmap.CompressFormat,
    val quality: Int
) {
    JPG(
        extension = "jpg",
        mimeType = "image/jpeg",
        label = "JPG",
        compressFormat = Bitmap.CompressFormat.JPEG,
        quality = 95
    ),
    PNG(
        extension = "png",
        mimeType = "image/png",
        label = "PNG",
        compressFormat = Bitmap.CompressFormat.PNG,
        quality = 100
    )
}

sealed interface ImageSaveResult {
    data class SavedToGallery(val fileName: String, val folderLabel: String) : ImageSaveResult
    data object RequiresDocumentPicker : ImageSaveResult
    data class Failure(val message: String) : ImageSaveResult
}

object ImageExportHelper {
    private const val SHARED_CACHE_DIR = "shared_images"

    fun bitmapToBytes(bitmap: Bitmap, format: ExportImageFormat): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(format.compressFormat, format.quality, out)
        return out.toByteArray()
    }

    fun saveImageToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        format: ExportImageFormat,
        subFolder: String = "KUA Donorojo"
    ): ImageSaveResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return ImageSaveResult.RequiresDocumentPicker
        }
        return try {
            val bytes = bitmapToBytes(bitmap, format)
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$subFolder")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return ImageSaveResult.Failure("Tidak dapat membuat file gambar di Galeri.")
            try {
                resolver.openOutputStream(uri)?.use { os ->
                    os.write(bytes)
                    os.flush()
                } ?: return ImageSaveResult.Failure("Gagal membuka penyimpanan gambar.")
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, finalizeValues, null, null)
                ImageSaveResult.SavedToGallery(
                    fileName = fileName,
                    folderLabel = "Pictures/$subFolder"
                )
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                ImageSaveResult.Failure(e.localizedMessage ?: "Gagal menyimpan gambar ke Galeri.")
            }
        } catch (e: Exception) {
            ImageSaveResult.Failure(e.localizedMessage ?: "Gagal menyimpan gambar.")
        }
    }

    fun writeImageToUri(
        context: Context,
        uri: Uri,
        bitmap: Bitmap,
        format: ExportImageFormat
    ): Result<Unit> = runCatching {
        val bytes = bitmapToBytes(bitmap, format)
        context.contentResolver.openOutputStream(uri)?.use { os ->
            os.write(bytes)
            os.flush()
        } ?: error("Tidak dapat menulis file gambar ke lokasi tujuan.")
    }

    fun createShareableImageUri(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        format: ExportImageFormat
    ): Result<Uri> = runCatching {
        val dir = File(context.cacheDir, SHARED_CACHE_DIR).apply {
            if (!exists()) mkdirs()
        }
        // Keep cache tidy by removing stale shared posters older than 24 hours
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        dir.listFiles()?.forEach { old ->
            if (old.lastModified() < cutoff) {
                runCatching { old.delete() }
            }
        }
        val target = File(dir, fileName)
        FileOutputStream(target).use { fos ->
            bitmap.compress(format.compressFormat, format.quality, fos)
            fos.flush()
        }
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            target
        )
    }

    /**
     * Shares a rendered poster/schedule image + caption directly to WhatsApp / WhatsApp Business.
     * When [rawPhone] is provided, includes WhatsApp's `jid` extra (`62xxx@s.whatsapp.net`) so
     * supported WhatsApp versions route straight to the Catin's chat with the poster attached.
     */
    fun shareImageToWhatsApp(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        format: ExportImageFormat,
        caption: String,
        rawPhone: String = "",
        appPreference: WhatsAppAppPreference = WhatsAppAppPreference.AUTO
    ): Result<String> = runCatching {
        val uri = createShareableImageUri(context, bitmap, fileName, format).getOrThrow()
        val normalizedPhone = SmartReminderManager.normalizeIndonesianPhone(rawPhone)

        val candidatePackages = buildList {
            appPreference.packageName?.let { add(it) }
            if ("com.whatsapp" !in this) add("com.whatsapp")
            if ("com.whatsapp.w4b" !in this) add("com.whatsapp.w4b")
        }

        val installedPkg = candidatePackages.firstOrNull {
            SmartReminderManager.isPackageInstalled(context, it)
        }

        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (caption.isNotBlank()) {
                putExtra(Intent.EXTRA_TEXT, caption)
            }
            if (normalizedPhone.isNotBlank()) {
                putExtra("jid", "$normalizedPhone@s.whatsapp.net")
            }
            clipData = ClipData.newRawUri(fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        if (installedPkg != null) {
            baseIntent.setPackage(installedPkg)
            try {
                context.startActivity(baseIntent)
                return@runCatching if (installedPkg == "com.whatsapp.w4b") {
                    "WhatsApp Business"
                } else {
                    "WhatsApp"
                }
            } catch (_: Exception) {
                baseIntent.setPackage(null)
            }
        }

        val chooser = Intent.createChooser(baseIntent, "Kirim Gambar via WhatsApp / Aplikasi").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        "Bagikan Gambar"
    }
}
