package com.skullz.pdf.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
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
 * Fast, thread-safe PDF engine combining:
 * - Cached random-access PDF files (instant re-open for books)
 * - Fast sampled page-size discovery (opens 500+ page books in milliseconds)
 * - Android native PdfRenderer for crisp bitmap rendering + optional white-margin auto-crop
 * - Background pdfbox-android loading for metadata, TOC, and smart-case search
 */
class PdfEngine(private val context: Context) {

    private val renderMutex = Mutex()
    private var renderer: PdfRenderer? = null
    private var pfd: ParcelFileDescriptor? = null
    private var currentDocFile: File? = null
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

    private val textCache = object : LruCache<Int, String>(40) {}

    private fun docsCacheDir(): File {
        val dir = File(context.cacheDir, "skullz_docs")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun resolveSourceSize(uri: Uri): Long {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                    } else -1L
                } ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }

    private fun pruneOldCachedDocs(keepFile: File) {
        try {
            val files = docsCacheDir().listFiles()?.sortedByDescending { it.lastModified() } ?: return
            var count = 0
            for (f in files) {
                if (f.absolutePath == keepFile.absolutePath) continue
                count++
                if (count > 5) f.delete()
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Opens the PDF as fast as possible so page 1 renders immediately.
     * Metadata and TOC are loaded asynchronously afterwards.
     */
    suspend fun open(uri: Uri, displayName: String): Result<DocMetadata> =
        withContext(Dispatchers.IO) {
            runCatching {
                closeInternal()

                val hash = uri.toString().hashCode().toUInt().toString(16)
                val cachedFile = File(docsCacheDir(), "doc_$hash.pdf")
                val expectedSize = resolveSourceSize(uri)

                val reuseCached = cachedFile.exists() && cachedFile.length() > 0L &&
                    (expectedSize <= 0L || cachedFile.length() == expectedSize)

                if (!reuseCached) {
                    val tempPart = File(docsCacheDir(), "doc_$hash.tmp")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempPart).use { output ->
                            input.copyTo(output, bufferSize = 64 * 1024)
                        }
                    } ?: throw IllegalStateException("Could not open PDF stream.")
                    if (cachedFile.exists()) cachedFile.delete()
                    tempPart.renameTo(cachedFile)
                }
                cachedFile.setLastModified(System.currentTimeMillis())
                pruneOldCachedDocs(cachedFile)

                val fd = ParcelFileDescriptor.open(cachedFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val pdfRenderer = PdfRenderer(fd)
                val total = pdfRenderer.pageCount

                // Fast page-size sampling: instant even on 800-page textbooks
                val sizes = MutableList(total) { PageSizeInfo(595, 842) }
                if (total <= 40) {
                    for (i in 0 until total) {
                        pdfRenderer.openPage(i).use { page ->
                            sizes[i] = PageSizeInfo(page.width.coerceAtLeast(1), page.height.coerceAtLeast(1))
                        }
                    }
                } else {
                    val sampleIndices = (0 until minOf(8, total)).toMutableList()
                    if (total - 1 !in sampleIndices) sampleIndices.add(total - 1)
                    val sampled = mutableListOf<PageSizeInfo>()
                    for (i in sampleIndices) {
                        pdfRenderer.openPage(i).use { page ->
                            val info = PageSizeInfo(page.width.coerceAtLeast(1), page.height.coerceAtLeast(1))
                            sizes[i] = info
                            sampled.add(info)
                        }
                    }
                    val fallback = sampled.firstOrNull() ?: PageSizeInfo(595, 842)
                    for (i in 0 until total) {
                        if (i !in sampleIndices) sizes[i] = fallback
                    }
                }

                renderMutex.withLock {
                    currentDocFile = cachedFile
                    currentFileSize = cachedFile.length()
                    pfd = fd
                    renderer = pdfRenderer
                    pageCount = total
                    pageSizes = sizes
                    bitmapCache.evictAll()
                    textCache.evictAll()
                }

                // Return fast basic metadata immediately; full PDFBox metadata loads in background
                DocMetadata(
                    fileName = displayName,
                    fileSizeBytes = cachedFile.length(),
                    pageCount = total
                )
            }
        }

    suspend fun loadFullMetadata(displayName: String): DocMetadata? = withContext(Dispatchers.IO) {
        val file = currentDocFile ?: return@withContext null
        val count = pageCount
        try {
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
            null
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
        reverseVideo: Boolean = false,
        autoCropMargins: Boolean = false
    ): Bitmap? = withContext(Dispatchers.Default) {
        val safeWidth = targetWidthPx.coerceIn(240, 3600)
        val normRot = ((rotationDegrees % 360) + 360) % 360
        val baseKey = "p${pageIndex}_w${safeWidth}_r${normRot}"
        val cropSuffix = if (autoCropMargins) "_crop" else ""
        val cacheKey = if (recolorActive && recolorKeepHue) {
            "${baseKey}${cropSuffix}_kh_${lightColor}_${darkColor}_${reverseVideo}"
        } else {
            "${baseKey}${cropSuffix}"
        }

        bitmapCache.get(cacheKey)?.let { return@withContext it }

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

        var working = baseBitmap
        if (autoCropMargins) {
            working = cropWhiteMargins(working)
        }

        if (recolorActive && recolorKeepHue) {
            working = RecolorProcessor.applyKeepHue(
                source = working,
                lightColor = lightColor,
                darkColor = darkColor,
                reverseVideo = reverseVideo
            )
        }

        if (working !== baseBitmap) {
            bitmapCache.put(cacheKey, working)
        }
        working
    }

    /**
     * Fast outer white-margin detection (Moon+ Reader style) so body text fills
     * the phone width cleanly without needing manual zoom.
     */
    private fun cropWhiteMargins(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 100 || h < 100) return src

        val strideX = (w / 120).coerceAtLeast(1)
        val strideY = (h / 160).coerceAtLeast(1)
        val whiteThresh = 246

        fun isInk(pixel: Int): Boolean {
            val r = (pixel ushr 16) and 0xFF
            val g = (pixel ushr 8) and 0xFF
            val b = pixel and 0xFF
            return r < whiteThresh || g < whiteThresh || b < whiteThresh
        }

        var top = 0
        var bottom = h - 1
        var left = 0
        var right = w - 1

        // Scan top
        run {
            var y = 0
            while (y < h / 3) {
                var x = 0
                while (x < w) {
                    if (isInk(src.getPixel(x, y))) {
                        top = y
                        return@run
                    }
                    x += strideX
                }
                y += strideY
            }
        }
        // Scan bottom
        run {
            var y = h - 1
            while (y > (h * 2) / 3) {
                var x = 0
                while (x < w) {
                    if (isInk(src.getPixel(x, y))) {
                        bottom = y
                        return@run
                    }
                    x += strideX
                }
                y -= strideY
            }
        }
        // Scan left
        run {
            var x = 0
            while (x < w / 3) {
                var y = top
                while (y <= bottom) {
                    if (isInk(src.getPixel(x, y))) {
                        left = x
                        return@run
                    }
                    y += strideY
                }
                x += strideX
            }
        }
        // Scan right
        run {
            var x = w - 1
            while (x > (w * 2) / 3) {
                var y = top
                while (y <= bottom) {
                    if (isInk(src.getPixel(x, y))) {
                        right = x
                        return@run
                    }
                    y += strideY
                }
                x -= strideX
            }
        }

        // Keep a comfortable subtle breathing margin (~2% of page width)
        val padX = (w * 0.022f).toInt()
        val padY = (h * 0.018f).toInt()
        val cLeft = (left - padX).coerceAtLeast(0)
        val cTop = (top - padY).coerceAtLeast(0)
        val cRight = (right + padX).coerceAtMost(w - 1)
        val cBottom = (bottom + padY).coerceAtMost(h - 1)

        val cropW = cRight - cLeft
        val cropH = cBottom - cTop

        // Skip crop if savings are negligible or if page looks mostly blank/degenerate
        if (cropW < w * 0.45f || cropH < h * 0.35f) return src
        if (cropW > w * 0.96f && cropH > h * 0.96f) return src

        return try {
            Bitmap.createBitmap(src, cLeft, cTop, cropW, cropH)
        } catch (_: Exception) {
            src
        }
    }

    suspend fun loadTableOfContents(): List<TocEntry> = withContext(Dispatchers.IO) {
        val file = currentDocFile ?: return@withContext emptyList()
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

    suspend fun search(
        query: String,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): List<SearchMatch> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val file = currentDocFile ?: return@withContext emptyList()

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
        }

        matches
    }

    /**
     * Extracts clean, reflow-friendly paragraph text for a page (Moon+ Reader style).
     * Rejoins hard PDF line wraps while preserving real paragraph breaks.
     */
    suspend fun extractPageText(pageIndex: Int): String = withContext(Dispatchers.IO) {
        textCache.get(pageIndex)?.let { return@withContext it }
        val file = currentDocFile ?: return@withContext ""
        val extracted = try {
            PDDocument.load(file).use { doc ->
                if (pageIndex < 0 || pageIndex >= doc.numberOfPages) return@use ""
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                    startPage = pageIndex + 1
                    endPage = pageIndex + 1
                }
                val raw = stripper.getText(doc) ?: ""
                cleanTextForReflow(raw)
            }
        } catch (_: Exception) {
            ""
        }
        textCache.put(pageIndex, extracted)
        extracted
    }

    private fun cleanTextForReflow(raw: String): String {
        val lines = raw.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val paragraphs = mutableListOf<String>()
        val buf = StringBuilder()

        fun flush() {
            val s = buf.toString().replace(Regex("\\s+"), " ").trim()
            if (s.isNotEmpty()) paragraphs.add(s)
            buf.clear()
        }

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                flush()
                continue
            }
            if (buf.isEmpty()) {
                buf.append(trimmed)
            } else if (buf.endsWith("-") && trimmed.firstOrNull()?.isLowerCase() == true) {
                // De-hyphenate words split across lines in PDFs
                buf.deleteCharAt(buf.length - 1)
                buf.append(trimmed)
            } else {
                val last = buf.lastOrNull()
                val looksLikeNewPara = (last == '.' || last == '!' || last == '?' || last == ':') &&
                    trimmed.length < 40 && trimmed.firstOrNull()?.isUpperCase() == true
                if (looksLikeNewPara && buf.length > 160) {
                    flush()
                    buf.append(trimmed)
                } else {
                    buf.append(' ').append(trimmed)
                }
            }
        }
        flush()
        return paragraphs.joinToString("\n\n")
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
            textCache.evictAll()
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
            // Note: keep cached file in docsCacheDir for instant re-open!
            currentDocFile = null
            pageCount = 0
            pageSizes = emptyList()
            currentFileSize = 0L
        }
    }
}
