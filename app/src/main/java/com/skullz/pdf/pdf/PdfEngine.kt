package com.skullz.pdf.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.skullz.pdf.data.DocMetadata
import com.skullz.pdf.data.PageSizeInfo
import com.skullz.pdf.data.SearchMatch
import com.skullz.pdf.data.TocEntry
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Thread-safe PDF engine combining:
 * - Android native PdfRenderer for fast, crisp bitmap rendering
 * - pdfbox-android for Table of Contents (outline), metadata, and smart-case search on API 26+
 */
class PdfEngine(private val context: Context) {

    private val renderMutex = Mutex()
    private var renderer: PdfRenderer? = null
    private var pfd: ParcelFileDescriptor? = null
    private var localTempFile: File? = null
    private var currentFileSize: Long = 0L

    var pageCount: Int = 0
        private set

    var pageSizes: List<PageSizeInfo> = emptyList()
        private set

    private val cacheBytes = (Runtime.getRuntime().maxMemory() / 6L).toInt()
        .coerceIn(32 * 1024 * 1024, 128 * 1024 * 1024)

    private val bitmapCache = object : LruCache<String, Bitmap>(cacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun open(uri: Uri, displayName: String): Result<DocMetadata> =
        withContext(Dispatchers.IO) {
            runCatching {
                closeInternal()

                // Copy to a private temp file so PdfRenderer & PDFBox both have random-access File
                // even for one-time content:// URIs from chat/mail apps.
                val tempFile = File.createTempFile("skullz_doc_", ".pdf", context.cacheDir)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                } ?: throw IllegalStateException("Could not open PDF stream.")

                val fd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val pdfRenderer = PdfRenderer(fd)
                val sizes = ArrayList<PageSizeInfo>(pdfRenderer.pageCount)

                for (i in 0 until pdfRenderer.pageCount) {
                    pdfRenderer.openPage(i).use { page ->
                        sizes.add(PageSizeInfo(page.width.coerceAtLeast(1), page.height.coerceAtLeast(1)))
                    }
                }

                renderMutex.withLock {
                    localTempFile = tempFile
                    currentFileSize = tempFile.length()
                    pfd = fd
                    renderer = pdfRenderer
                    pageCount = pdfRenderer.pageCount
                    pageSizes = sizes
                    bitmapCache.evictAll()
                }

                extractMetadata(tempFile, displayName, pdfRenderer.pageCount)
            }
        }

    private fun extractMetadata(file: File, displayName: String, count: Int): DocMetadata {
        return try {
            PDDocument.load(file).use { doc ->
                val info = doc.documentInformation
                DocMetadata(
                    fileName = displayName,
                    fileSizeBytes = file.length(),
                    pageCount = count,
                    title = info?.title?.takeIf { it.isNotBlank() },
                    author = info?.author?.takeIf { it.isNotBlank() },
                    subject = info?.subject?.takeIf { it.isNotBlank() },
                    creator = info?.creator?.takeIf { it.isNotBlank() },
                    producer = info?.producer?.takeIf { it.isNotBlank() },
                    pdfVersion = doc.version.toString(),
                    encrypted = doc.isEncrypted
                )
            }
        } catch (_: Exception) {
            DocMetadata(
                fileName = displayName,
                fileSizeBytes = file.length(),
                pageCount = count
            )
        }
    }

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        rotationDegrees: Int,
        recolorKeepHue: Boolean = false,
        recolorActive: Boolean = false,
        lightColor: Int = Color.WHITE,
        darkColor: Int = Color.BLACK,
        reverseVideo: Boolean = false
    ): Bitmap? = withContext(Dispatchers.Default) {
        val safeWidth = targetWidthPx.coerceIn(240, 3600)
        val normRot = ((rotationDegrees % 360) + 360) % 360
        val cacheKey = if (recolorActive && recolorKeepHue) {
            "p${pageIndex}_w${safeWidth}_r${normRot}_kh_${lightColor}_${darkColor}_${reverseVideo}"
        } else {
            "p${pageIndex}_w${safeWidth}_r${normRot}"
        }

        bitmapCache.get(cacheKey)?.let { return@withContext it }

        val baseKey = "p${pageIndex}_w${safeWidth}_r${normRot}"
        var baseBitmap = bitmapCache.get(baseKey)

        if (baseBitmap == null) {
            baseBitmap = renderMutex.withLock {
                val r = renderer ?: return@withLock null
                if (pageIndex < 0 || pageIndex >= r.pageCount) return@withLock null
                r.openPage(pageIndex).use { page ->
                    val isSwapped = normRot == 90 || normRot == 270
                    val srcW = (if (isSwapped) page.height else page.width).coerceAtLeast(1)
                    val srcH = (if (isSwapped) page.width else page.height).coerceAtLeast(1)

                    var scale = safeWidth.toFloat() / srcW.toFloat()
                    var bmpW = safeWidth
                    var bmpH = (srcH * scale).toInt().coerceAtLeast(1)

                    // Guard against huge aspect ratios or OOM on scanned posters (max ~48 MB ARGB_8888)
                    val maxHeight = 5120
                    if (bmpH > maxHeight) {
                        val clamp = maxHeight.toFloat() / bmpH.toFloat()
                        bmpW = (bmpW * clamp).toInt().coerceAtLeast(120)
                        bmpH = maxHeight
                        scale = bmpW.toFloat() / srcW.toFloat()
                    }
                    val maxPixels = 12_000_000L
                    if (bmpW.toLong() * bmpH.toLong() > maxPixels) {
                        val clamp = kotlin.math.sqrt(maxPixels.toDouble() / (bmpW.toDouble() * bmpH.toDouble())).toFloat()
                        bmpW = (bmpW * clamp).toInt().coerceAtLeast(120)
                        bmpH = (bmpH * clamp).toInt().coerceAtLeast(120)
                        scale = bmpW.toFloat() / srcW.toFloat()
                    }

                    val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)

                    val matrix = if (normRot != 0) {
                        android.graphics.Matrix().apply {
                            postScale(scale, scale)
                            when (normRot) {
                                90 -> {
                                    postRotate(90f)
                                    postTranslate(bmpW.toFloat(), 0f)
                                }
                                180 -> {
                                    postRotate(180f)
                                    postTranslate(bmpW.toFloat(), bmpH.toFloat())
                                }
                                270 -> {
                                    postRotate(270f)
                                    postTranslate(0f, bmpH.toFloat())
                                }
                            }
                        }
                    } else {
                        null
                    }

                    page.render(
                        bmp,
                        null,
                        matrix,
                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                    )
                    bmp
                }
            } ?: return@withContext null

            bitmapCache.put(baseKey, baseBitmap)
        }

        if (recolorActive && recolorKeepHue) {
            val recolored = RecolorProcessor.applyKeepHue(
                source = baseBitmap,
                lightColor = lightColor,
                darkColor = darkColor,
                reverseVideo = reverseVideo
            )
            bitmapCache.put(cacheKey, recolored)
            return@withContext recolored
        }

        baseBitmap
    }

    suspend fun loadTableOfContents(): List<TocEntry> = withContext(Dispatchers.IO) {
        val file = localTempFile ?: return@withContext emptyList()
        try {
            PDDocument.load(file).use { doc ->
                val outline = doc.documentCatalog?.documentOutline ?: return@withContext emptyList()
                val result = mutableListOf<TocEntry>()
                traverseOutline(doc, outline, 0, result)
                result
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun traverseOutline(
        doc: PDDocument,
        node: PDOutlineNode,
        level: Int,
        out: MutableList<TocEntry>
    ) {
        if (level > 8 || out.size > 2000) return
        var current: PDOutlineItem? = node.firstChild
        while (current != null && out.size <= 2000) {
            val title = current.title?.trim().orEmpty()
            val page = try {
                current.findDestinationPage(doc)
            } catch (_: Exception) {
                null
            }
            val pageIndex = if (page != null) {
                doc.pages.indexOf(page).coerceAtLeast(0)
            } else {
                -1
            }
            if (title.isNotEmpty() && pageIndex >= 0) {
                out.add(TocEntry(title = title, pageIndex = pageIndex, level = level))
            }
            traverseOutline(doc, current, level + 1, out)
            current = current.nextSibling
        }
    }

    /**
     * Smart-case full-document search (matches desktop Skullz PDF:
     * case-insensitive if query is all lowercase, case-sensitive otherwise).
     */
    suspend fun search(
        query: String,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): List<SearchMatch> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val file = localTempFile ?: return@withContext emptyList()

        val ignoreCase = trimmed == trimmed.lowercase()
        val matches = mutableListOf<SearchMatch>()

        try {
            PDDocument.load(file).use { doc ->
                val total = doc.numberOfPages
                val stripper = PDFTextStripper()

                for (pageIdx in 0 until total) {
                    currentCoroutineContext().ensureActive()
                    stripper.startPage = pageIdx + 1
                    stripper.endPage = pageIdx + 1
                    val rawText = try {
                        stripper.getText(doc) ?: ""
                    } catch (_: Exception) {
                        ""
                    }
                    val normalized = rawText.replace(Regex("\\s+"), " ").trim()
                    if (normalized.isNotEmpty()) {
                        var startFrom = 0
                        while (startFrom < normalized.length) {
                            val idx = normalized.indexOf(trimmed, startFrom, ignoreCase = ignoreCase)
                            if (idx < 0) break
                            val snippetStart = (idx - 32).coerceAtLeast(0)
                            val snippetEnd = (idx + trimmed.length + 48).coerceAtMost(normalized.length)
                            val prefix = if (snippetStart > 0) "…" else ""
                            val suffix = if (snippetEnd < normalized.length) "…" else ""
                            val snippet = prefix + normalized.substring(snippetStart, snippetEnd) + suffix
                            matches.add(SearchMatch(pageIndex = pageIdx, snippet = snippet))
                            startFrom = idx + trimmed.length.coerceAtLeast(1)
                            if (matches.size >= 500) break
                        }
                    }
                    onProgress(pageIdx + 1, total)
                    if (matches.size >= 500) break
                }
            }
        } catch (_: Exception) {
            // Return whatever was collected before error/cancellation
        }

        matches
    }

    fun evictCache() {
        bitmapCache.evictAll()
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        closeInternal()
    }

    private suspend fun closeInternal() {
        renderMutex.withLock {
            bitmapCache.evictAll()
            try {
                renderer?.close()
            } catch (_: Exception) {
            }
            renderer = null
            try {
                pfd?.close()
            } catch (_: Exception) {
            }
            pfd = null
            try {
                localTempFile?.delete()
            } catch (_: Exception) {
            }
            localTempFile = null
            pageCount = 0
            pageSizes = emptyList()
            currentFileSize = 0L
        }
    }
}
