package app.waraq.pdf.platform

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.waraq_core.PdfSourceInput
import uniffi.waraq_core.combinePdfs
import uniffi.waraq_core.createPdfFromImages
import uniffi.waraq_core.createPdfFromText
import uniffi.waraq_core.deletePdfPages
import uniffi.waraq_core.extractPdfPages
import uniffi.waraq_core.insertBlankPdfPage
import uniffi.waraq_core.movePdfPages
import uniffi.waraq_core.rotatePdfPages
import uniffi.waraq_core.splitPdfEvery
import uniffi.waraq_core.updatePdfMetadata
import java.io.ByteArrayOutputStream

/**
 * High-level Kotlin facade over Phase 2 UniFFI PDF manipulation, conversion, and SAF I/O helpers.
 */
object PdfOperations {

    suspend fun readUriBytes(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to open input stream for $uri")
    }

    suspend fun writeUriBytes(context: Context, uri: Uri, bytes: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: error("Unable to open output stream for $uri")
            }
        }

    fun displayNameForUri(uri: Uri, fallback: String = "document.pdf"): String {
        return uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
            ?: fallback
    }

    suspend fun rotatePages(bytes: ByteArray, pageIndices: List<Int>, degrees: Int): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                System.loadLibrary("waraq_core")
                rotatePdfPages(bytes, pageIndices.map { it.toUInt() }, degrees)
            }
        }

    suspend fun deletePages(bytes: ByteArray, pageIndices: List<Int>): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                System.loadLibrary("waraq_core")
                deletePdfPages(bytes, pageIndices.map { it.toUInt() })
            }
        }

    suspend fun movePages(bytes: ByteArray, pageIndices: List<Int>, toIndex: Int): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                System.loadLibrary("waraq_core")
                movePdfPages(bytes, pageIndices.map { it.toUInt() }, toIndex.toUInt())
            }
        }

    suspend fun insertBlankPage(bytes: ByteArray, atIndex: Int): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                System.loadLibrary("waraq_core")
                insertBlankPdfPage(bytes, atIndex.toUInt(), 595.0, 842.0)
            }
        }

    suspend fun extractPages(bytes: ByteArray, pageIndices: List<Int>): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                System.loadLibrary("waraq_core")
                extractPdfPages(bytes, pageIndices.map { it.toUInt() })
            }
        }

    suspend fun combine(context: Context, uris: List<Uri>): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                System.loadLibrary("waraq_core")
                val sources = uris.mapIndexed { idx, uri ->
                    PdfSourceInput(
                        name = displayNameForUri(uri, "file_${idx + 1}.pdf"),
                        bytes = readUriBytes(context, uri),
                    )
                }
                combinePdfs(sources)
            }
        }

    suspend fun splitEvery(bytes: ByteArray, pagesPerFile: Int): Result<List<ByteArray>> =
        withContext(Dispatchers.IO) {
            runCatching {
                System.loadLibrary("waraq_core")
                splitPdfEvery(bytes, pagesPerFile.coerceAtLeast(1).toUInt())
            }
        }

    suspend fun updateMetadata(
        bytes: ByteArray,
        title: String?,
        author: String?,
        subject: String?,
        keywords: String?,
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            System.loadLibrary("waraq_core")
            updatePdfMetadata(bytes, title, author, subject, keywords)
        }
    }

    suspend fun imagesToPdf(context: Context, uris: List<Uri>): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                System.loadLibrary("waraq_core")
                val images = uris.mapIndexed { idx, uri ->
                    PdfSourceInput(
                        name = displayNameForUri(uri, "image_${idx + 1}.jpg"),
                        bytes = readUriBytes(context, uri),
                    )
                }
                createPdfFromImages(images)
            }
        }

    suspend fun textToPdf(title: String, text: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                System.loadLibrary("waraq_core")
                createPdfFromText(title, text)
            }
        }

    fun compressBitmapToPng(bitmap: Bitmap): ByteArray {
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
    }
}
