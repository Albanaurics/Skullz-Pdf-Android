package com.skullz.pdf.data

enum class FitMode(val label: String) {
    WIDTH("Fit Width"),
    BEST_FIT("Best Fit")
}

enum class ReadingMode(val label: String) {
    SCROLL("Scroll"),
    PAGED("Book"),
    REFLOW("Reflow")
}

data class RecolorPreset(
    val id: String,
    val name: String,
    val lightColorHex: String,
    val darkColorHex: String,
    val keepHue: Boolean = false
) {
    companion object {
        val presets = listOf(
            RecolorPreset("skullz", "Skullz Dark", "#111111", "#E5E5E5", keepHue = false),
            RecolorPreset("oled", "OLED Black", "#000000", "#CFCFCF", keepHue = false),
            RecolorPreset("sepia", "Warm Sepia", "#F4ECD8", "#3B3127", keepHue = false),
            RecolorPreset("night_amber", "Night Amber", "#14110E", "#D9B99B", keepHue = false),
            RecolorPreset("catppuccin", "Catppuccin", "#1E1E2E", "#CDD6F4", keepHue = true),
            RecolorPreset("gruvbox", "Gruvbox", "#1D2021", "#EBDBB2", keepHue = true),
            RecolorPreset("midnight", "Midnight", "#0B1020", "#D6E2FF", keepHue = true)
        )
    }
}

data class ReaderSettings(
    val recolor: Boolean = false,
    val recolorLightHex: String = "#111111",
    val recolorDarkHex: String = "#E5E5E5",
    val recolorKeepHue: Boolean = false,
    val recolorReverseVideo: Boolean = false,
    val fitMode: FitMode = FitMode.WIDTH,
    val readingMode: ReadingMode = ReadingMode.SCROLL,
    val dualPage: Boolean = false,
    val showStatusBar: Boolean = true,
    val autoCropMargins: Boolean = false,
    val screenDimmer: Float = 0f, // 0f = normal, up to 0.8f = ultra-dim night reading
    val keepScreenOn: Boolean = true,
    val tapZonesEnabled: Boolean = true,
    val volumeKeyPageTurn: Boolean = true,
    val landscapeMode: Boolean = false,
    val reflowFontSizeSp: Float = 17f
)

data class PageSizeInfo(
    val width: Int,
    val height: Int
)

data class TocEntry(
    val title: String,
    val pageIndex: Int,
    val level: Int
)

data class BookmarkEntry(
    val id: String,
    val title: String,
    val pageIndex: Int,
    val createdAt: Long = System.currentTimeMillis()
)

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class SearchMatch(
    val pageIndex: Int,
    val snippet: String,
    val rect: NormalizedRect? = null
)

data class RecentDocument(
    val uriString: String,
    val displayName: String,
    val lastPage: Int = 0,
    val totalPages: Int = 0,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val fileSizeBytes: Long = 0L
)

data class DocPositionHistory(
    val pageIndex: Int = 0,
    val zoom: Float = 1f,
    val rotationDegrees: Int = 0,
    val recolor: Boolean? = null
)

data class DocMetadata(
    val fileName: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val title: String? = null,
    val author: String? = null,
    val subject: String? = null,
    val creator: String? = null,
    val producer: String? = null,
    val pdfVersion: String? = null,
    val encrypted: Boolean = false
)

fun parseHexColor(hex: String, fallback: Int): Int {
    val clean = hex.trim().removePrefix("#")
    return try {
        when (clean.length) {
            6 -> android.graphics.Color.parseColor("#$clean")
            8 -> android.graphics.Color.parseColor("#$clean")
            3 -> {
                val r = clean[0]
                val g = clean[1]
                val b = clean[2]
                android.graphics.Color.parseColor("#$r$r$g$g$b$b")
            }
            else -> fallback
        }
    } catch (_: IllegalArgumentException) {
        fallback
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format("%.2f GB", bytes / gb)
        bytes >= mb -> String.format("%.2f MB", bytes / mb)
        bytes >= kb -> String.format("%.1f KB", bytes / kb)
        else -> "$bytes B"
    }
}
