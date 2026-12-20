package com.example.export

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.ContentBlock
import com.example.data.ExportConfig
import com.example.data.ExportDestination
import com.example.data.ExportFormat
import com.example.data.NotebookDocument
import com.example.data.PngLayoutMode
import com.example.data.SamsungTransferMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val SAMSUNG_NOTES_PACKAGE = "com.samsung.android.app.notes"

data class ExportOutcome(
    val success: Boolean,
    val format: ExportFormat,
    val destination: ExportDestination,
    val pageCount: Int,
    val fileName: String,
    val primaryUri: Uri?,
    val shareUris: List<Uri> = emptyList(),
    val mimeType: String,
    val plainTextPayload: String? = null,
    val usedSamsungPackage: Boolean = false,
    val message: String
)

class ExportManager(private val context: Context) {

    private val renderer = DocumentRenderer(context)

    fun isSamsungNotesInstalled(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    SAMSUNG_NOTES_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(SAMSUNG_NOTES_PACKAGE, 0)
            }
            true
        }.getOrDefault(false)
    }

    suspend fun generatePreviews(
        document: NotebookDocument,
        selectedBlocks: List<ContentBlock>,
        config: ExportConfig
    ): List<Bitmap> = withContext(Dispatchers.Default) {
        renderer.renderPreviewBitmaps(document, selectedBlocks, config)
    }

    suspend fun savePdf(
        document: NotebookDocument,
        selectedBlocks: List<ContentBlock>,
        config: ExportConfig
    ): ExportOutcome = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = "${sanitizeFileName(document.title)}_${timestampSlug()}.pdf"
            val cacheFile = File(exportCacheDir(), fileName)
            val pageCount = renderer.writePdfToFile(document, selectedBlocks, config, cacheFile)
            val savedUri = persistPdfToDevice(fileName, cacheFile)
            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                cacheFile
            )
            ExportOutcome(
                success = true,
                format = ExportFormat.PDF,
                destination = ExportDestination.STORAGE,
                pageCount = pageCount,
                fileName = fileName,
                primaryUri = savedUri ?: shareUri,
                shareUris = listOf(shareUri),
                mimeType = "application/pdf",
                message = if (savedUri != null) {
                    "Saved $pageCount-page PDF to Downloads/NoteBridge"
                } else {
                    "Generated $pageCount-page PDF ready to share or save"
                }
            )
        }.getOrElse { error ->
            ExportOutcome(
                success = false,
                format = ExportFormat.PDF,
                destination = ExportDestination.STORAGE,
                pageCount = 0,
                fileName = "",
                primaryUri = null,
                mimeType = "application/pdf",
                message = error.localizedMessage ?: "Failed to create PDF"
            )
        }
    }

    suspend fun saveImages(
        document: NotebookDocument,
        selectedBlocks: List<ContentBlock>,
        config: ExportConfig
    ): ExportOutcome = withContext(Dispatchers.IO) {
        runCatching {
            val baseName = "${sanitizeFileName(document.title)}_${timestampSlug()}"
            val bitmaps = if (config.pngLayoutMode == PngLayoutMode.LONG_SCROLL) {
                listOf(renderer.renderLongScrollPng(document, selectedBlocks, config))
            } else {
                renderer.renderExportPngPages(document, selectedBlocks, config)
            }

            val savedUris = mutableListOf<Uri>()
            val shareUris = mutableListOf<Uri>()
            var lastFileName = "$baseName.png"

            bitmaps.forEachIndexed { idx, bitmap ->
                val name = if (bitmaps.size == 1) "$baseName.png" else "${baseName}_p${idx + 1}.png"
                lastFileName = name
                val cacheFile = File(exportCacheDir(), name)
                FileOutputStream(cacheFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.flush()
                }
                persistImageToGallery(name, cacheFile)?.let { savedUris.add(it) }
                shareUris.add(
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        cacheFile
                    )
                )
                bitmap.recycle()
            }

            val format = if (config.pngLayoutMode == PngLayoutMode.LONG_SCROLL) {
                ExportFormat.PNG_SINGLE
            } else {
                ExportFormat.PNG_PAGES
            }

            ExportOutcome(
                success = true,
                format = format,
                destination = ExportDestination.STORAGE,
                pageCount = bitmaps.size,
                fileName = lastFileName,
                primaryUri = savedUris.firstOrNull() ?: shareUris.firstOrNull(),
                shareUris = shareUris,
                mimeType = "image/png",
                message = if (savedUris.isNotEmpty()) {
                    "Saved ${bitmaps.size} PNG image${if (bitmaps.size > 1) "s" else ""} to Pictures/NoteBridge"
                } else {
                    "Rendered ${bitmaps.size} PNG image${if (bitmaps.size > 1) "s" else ""} ready to share"
                }
            )
        }.getOrElse { error ->
            ExportOutcome(
                success = false,
                format = ExportFormat.PNG_PAGES,
                destination = ExportDestination.STORAGE,
                pageCount = 0,
                fileName = "",
                primaryUri = null,
                mimeType = "image/png",
                message = error.localizedMessage ?: "Failed to render PNG images"
            )
        }
    }

    suspend fun prepareSamsungNotesTransfer(
        document: NotebookDocument,
        selectedBlocks: List<ContentBlock>,
        config: ExportConfig
    ): ExportOutcome = withContext(Dispatchers.IO) {
        val samsungInstalled = isSamsungNotesInstalled()
        val destination = if (samsungInstalled) {
            ExportDestination.SAMSUNG_NOTES
        } else {
            ExportDestination.SHARE_SHEET
        }

        runCatching {
            when (config.samsungMode) {
                SamsungTransferMode.TEXT -> {
                    val text = renderer.buildPlainTextForSamsungNotes(document, selectedBlocks, config)
                    ExportOutcome(
                        success = true,
                        format = ExportFormat.SAMSUNG_TEXT,
                        destination = destination,
                        pageCount = 1,
                        fileName = "${sanitizeFileName(document.title)}.txt",
                        primaryUri = null,
                        mimeType = "text/plain",
                        plainTextPayload = text,
                        usedSamsungPackage = samsungInstalled,
                        message = if (samsungInstalled) {
                            "Opening formatted note in Samsung Notes"
                        } else {
                            "Samsung Notes not found — opening system Share Sheet"
                        }
                    )
                }

                SamsungTransferMode.PDF -> {
                    val fileName = "${sanitizeFileName(document.title)}_${timestampSlug()}.pdf"
                    val cacheFile = File(exportCacheDir(), fileName)
                    val pages = renderer.writePdfToFile(document, selectedBlocks, config, cacheFile)
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        cacheFile
                    )
                    ExportOutcome(
                        success = true,
                        format = ExportFormat.SAMSUNG_PDF,
                        destination = destination,
                        pageCount = pages,
                        fileName = fileName,
                        primaryUri = uri,
                        shareUris = listOf(uri),
                        mimeType = "application/pdf",
                        usedSamsungPackage = samsungInstalled,
                        message = if (samsungInstalled) {
                            "Sending $pages-page PDF to Samsung Notes"
                        } else {
                            "Samsung Notes not found — sharing PDF via system sheet"
                        }
                    )
                }

                SamsungTransferMode.IMAGE -> {
                    val baseName = "${sanitizeFileName(document.title)}_${timestampSlug()}"
                    val bitmaps = if (config.pngLayoutMode == PngLayoutMode.LONG_SCROLL) {
                        listOf(renderer.renderLongScrollPng(document, selectedBlocks, config))
                    } else {
                        renderer.renderExportPngPages(document, selectedBlocks, config)
                    }
                    val shareUris = bitmaps.mapIndexed { idx, bitmap ->
                        val fileName = if (bitmaps.size == 1) "$baseName.png" else "${baseName}_p${idx + 1}.png"
                        val file = File(exportCacheDir(), fileName)
                        FileOutputStream(file).use { out ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                            out.flush()
                        }
                        bitmap.recycle()
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                    }
                    ExportOutcome(
                        success = true,
                        format = ExportFormat.SAMSUNG_IMAGE,
                        destination = destination,
                        pageCount = shareUris.size,
                        fileName = if (shareUris.size == 1) "$baseName.png" else "${baseName}_pages.png",
                        primaryUri = shareUris.firstOrNull(),
                        shareUris = shareUris,
                        mimeType = "image/png",
                        usedSamsungPackage = samsungInstalled,
                        message = if (samsungInstalled) {
                            "Sending ${shareUris.size} styled page${if (shareUris.size > 1) "s" else ""} to Samsung Notes"
                        } else {
                            "Samsung Notes not found — sharing images via system sheet"
                        }
                    )
                }
            }
        }.getOrElse { error ->
            ExportOutcome(
                success = false,
                format = ExportFormat.SAMSUNG_PDF,
                destination = destination,
                pageCount = 0,
                fileName = "",
                primaryUri = null,
                mimeType = "application/pdf",
                message = error.localizedMessage ?: "Failed to prepare transfer"
            )
        }
    }

    fun launchShareIntent(
        outcome: ExportOutcome,
        title: String,
        targetSamsungDirectly: Boolean
    ): Boolean {
        val intent = if (outcome.mimeType == "text/plain" && outcome.plainTextPayload != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, outcome.plainTextPayload)
            }
        } else if (outcome.shareUris.size > 1) {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = outcome.mimeType
                putExtra(Intent.EXTRA_SUBJECT, title)
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(outcome.shareUris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val uri = outcome.shareUris.firstOrNull() ?: outcome.primaryUri ?: return false
            Intent(Intent.ACTION_SEND).apply {
                type = outcome.mimeType
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        if (targetSamsungDirectly && isSamsungNotesInstalled()) {
            val samsungIntent = Intent(intent).apply {
                setPackage(SAMSUNG_NOTES_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(samsungIntent)
                return true
            } catch (_: ActivityNotFoundException) {
                // Fall through cleanly to system chooser
            }
        }

        val chooser = Intent.createChooser(intent, "Share to Note App").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun openUri(uriString: String, mimeType: String): Boolean {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareUri(uriString: String, mimeType: String, title: String, targetSamsung: Boolean): Boolean {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (targetSamsung && isSamsungNotesInstalled()) {
            val samsungIntent = Intent(intent).apply {
                setPackage(SAMSUNG_NOTES_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(samsungIntent); true }.getOrDefault(false)) {
                return true
            }
        }
        return runCatching {
            context.startActivity(
                Intent.createChooser(intent, "Share Export").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        }.getOrDefault(false)
    }

    fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("NoteBridge", text))
    }

    fun readClipboardText(): String? {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val clip = clipboard.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
    }

    private fun persistPdfToDevice(fileName: String, sourceFile: File): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NoteBridge")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return null
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }

    private fun persistImageToGallery(fileName: String, sourceFile: File): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NoteBridge")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }

    private fun exportCacheDir(): File {
        return File(context.cacheDir, "exports").apply { mkdirs() }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.lowercase(Locale.getDefault())
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(40)
        return cleaned.ifBlank { "notebridge_export" }
    }

    private fun timestampSlug(): String {
        return SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
    }
}
