package app.waraq.pdf.platform

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.waraq_core.BookmarkItem
import uniffi.waraq_core.DocumentMetadata
import uniffi.waraq_core.PageDimensions
import uniffi.waraq_core.SearchHit
import uniffi.waraq_core.WaraqDocument
import uniffi.waraq_core.WaraqException
import java.io.Closeable
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** Result of attempting to open a PDF from a SAF URI or in-memory bytes. */
sealed interface OpenPdfResult {
    data class Opened(val session: DocumentSession) : OpenPdfResult
    data object NeedsPassword : OpenPdfResult
    data object WrongPassword : OpenPdfResult
    data class Failed(val message: String) : OpenPdfResult
}

/**
 * Owns an open native [WaraqDocument] handle, its current in-memory PDF bytes (for Phase 2
 * organize/save operations), and an [LruCache] of rendered page [Bitmap]s.
 */
class DocumentSession private constructor(
    val uri: Uri,
    val displayName: String,
    val sourceBytes: ByteArray,
    val metadata: DocumentMetadata,
    private val document: WaraqDocument,
) : Closeable {

    private val bitmapCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(
        calculateCacheSizeKb()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    val pageCount: Int get() = metadata.pageCount.toInt()
    val pages: List<PageDimensions> get() = metadata.pages
    val bookmarks: List<BookmarkItem> get() = metadata.bookmarks

    suspend fun renderPageBitmap(
        pageIndex: Int,
        scale: Float,
        preview: Boolean = false,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val pageDims = metadata.pages.getOrNull(pageIndex)
        val clampedScale = if (pageDims != null) {
            val maxPt = maxOf(pageDims.widthPt, pageDims.heightPt, 1f)
            val maxAllowedScale = (2048f / maxPt).coerceIn(0.25f, 3.0f)
            minOf(scale, maxAllowedScale)
        } else {
            scale
        }
        val bucket = (clampedScale * 100f).roundToInt().coerceIn(25, 300)
        val cacheKey = "$pageIndex:$bucket:${if (preview) 1 else 0}"
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        val rendered = runCatching {
            document.renderPage(
                pageIndex = pageIndex.toUInt(),
                scale = bucket / 100f,
                preview = preview,
            )
        }.getOrNull() ?: return@withContext null

        val width = rendered.width.toInt()
        val height = rendered.height.toInt()
        val expectedBytesLong = width.toLong() * height.toLong() * 4L
        if (width <= 0 || height <= 0 || expectedBytesLong <= 0L || expectedBytesLong > Int.MAX_VALUE) {
            return@withContext null
        }
        val expectedBytes = expectedBytesLong.toInt()
        if (rendered.rgba.size < expectedBytes) {
            return@withContext null
        }

        val bitmap = runCatching {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bmp ->
                bmp.copyPixelsFromBuffer(ByteBuffer.wrap(rendered.rgba, 0, expectedBytes))
            }
        }.getOrNull() ?: return@withContext null
        bitmapCache.put(cacheKey, bitmap)
        bitmap
    }

    suspend fun extractPageText(pageIndex: Int): String = withContext(Dispatchers.IO) {
        runCatching {
            document.extractPageText(pageIndex.toUInt())
        }.getOrDefault("")
    }

    suspend fun extractAllText(): String = withContext(Dispatchers.IO) {
        buildString {
            for (i in 0 until pageCount) {
                appendLine("--- Page ${i + 1} ---")
                appendLine(extractPageText(i))
                appendLine()
            }
        }
    }

    suspend fun search(query: String, maxResults: Int = 50): List<SearchHit> =
        withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            runCatching {
                document.search(query, maxResults.toUInt())
            }.getOrDefault(emptyList())
        }

    override fun close() {
        bitmapCache.evictAll()
        runCatching { document.close() }
    }

    companion object {
        private fun calculateCacheSizeKb(): Int {
            val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
            return (maxMemoryKb / 6).coerceIn(16 * 1024, 96 * 1024)
        }

        suspend fun openFromBytes(
            bytes: ByteArray,
            displayName: String,
            uri: Uri,
            password: String? = null,
        ): OpenPdfResult = withContext(Dispatchers.IO) {
            try {
                System.loadLibrary("waraq_core")
                val doc = WaraqDocument.open(bytes, password)
                OpenPdfResult.Opened(
                    DocumentSession(
                        uri = uri,
                        displayName = displayName,
                        sourceBytes = bytes,
                        metadata = doc.info(),
                        document = doc,
                    )
                )
            } catch (_: WaraqException.NeedsPassword) {
                OpenPdfResult.NeedsPassword
            } catch (_: WaraqException.WrongPassword) {
                OpenPdfResult.WrongPassword
            } catch (e: WaraqException) {
                OpenPdfResult.Failed(e.message ?: e::class.java.simpleName)
            } catch (t: Throwable) {
                OpenPdfResult.Failed(t.message ?: t::class.java.simpleName)
            }
        }

        suspend fun openFromUri(
            context: Context,
            uri: Uri,
            password: String? = null,
        ): OpenPdfResult = withContext(Dispatchers.IO) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not open input stream")
            }.getOrElse { err ->
                return@withContext OpenPdfResult.Failed(err.message ?: "Failed to read PDF")
            }

            val displayName = PdfOperations.displayNameForUri(uri)
            openFromBytes(bytes, displayName, uri, password)
        }
    }
}
