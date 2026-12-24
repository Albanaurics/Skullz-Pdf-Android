package com.skullz.pdf.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

class PreferencesStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): ReaderSettings {
        val fitName = prefs.getString(KEY_FIT_MODE, FitMode.WIDTH.name) ?: FitMode.WIDTH.name
        val fitMode = FitMode.entries.find { it.name == fitName } ?: FitMode.WIDTH
        val modeName = prefs.getString(KEY_READING_MODE, ReadingMode.SCROLL.name) ?: ReadingMode.SCROLL.name
        val readingMode = ReadingMode.entries.find { it.name == modeName } ?: ReadingMode.SCROLL
        val animName = prefs.getString(KEY_PAGE_TURN_ANIM, PageTurnAnimation.CURL.name) ?: PageTurnAnimation.CURL.name
        val pageTurnAnim = PageTurnAnimation.entries.find { it.name == animName } ?: PageTurnAnimation.CURL
        val rawActions = prefs.getString(KEY_QUICK_ACTIONS, null)
        val quickActions = if (rawActions.isNullOrBlank()) {
            QuickAction.defaultActions
        } else {
            rawActions.split(",")
                .mapNotNull { name -> QuickAction.entries.find { it.name == name.trim() } }
                .ifEmpty { QuickAction.defaultActions }
        }
        return ReaderSettings(
            recolor = prefs.getBoolean(KEY_RECOLOR, false),
            defaultRecolorEnabled = prefs.getBoolean(KEY_DEFAULT_RECOLOR, false),
            recolorLightHex = prefs.getString(KEY_RECOLOR_LIGHT, "#111111") ?: "#111111",
            recolorDarkHex = prefs.getString(KEY_RECOLOR_DARK, "#E5E5E5") ?: "#E5E5E5",
            recolorKeepHue = prefs.getBoolean(KEY_RECOLOR_KEEP_HUE, false),
            recolorReverseVideo = prefs.getBoolean(KEY_RECOLOR_REVERSE_VIDEO, false),
            fitMode = fitMode,
            readingMode = readingMode,
            pageTurnAnimation = pageTurnAnim,
            quickActions = quickActions,
            dualPage = prefs.getBoolean(KEY_DUAL_PAGE, false),
            showStatusBar = prefs.getBoolean(KEY_SHOW_STATUS_BAR, true),
            autoCropMargins = prefs.getBoolean(KEY_AUTO_CROP, false),
            screenDimmer = prefs.getFloat(KEY_DIMMER, 0f).coerceIn(0f, 0.8f),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
            tapZonesEnabled = prefs.getBoolean(KEY_TAP_ZONES, true),
            volumeKeyPageTurn = prefs.getBoolean(KEY_VOLUME_KEYS, true),
            landscapeMode = prefs.getBoolean(KEY_LANDSCAPE, false),
            reflowFontSizeSp = prefs.getFloat(KEY_REFLOW_FONT_SIZE, 17f).coerceIn(13f, 30f)
        )
    }

    fun saveSettings(settings: ReaderSettings) {
        prefs.edit()
            .putBoolean(KEY_RECOLOR, settings.recolor)
            .putBoolean(KEY_DEFAULT_RECOLOR, settings.defaultRecolorEnabled)
            .putString(KEY_RECOLOR_LIGHT, settings.recolorLightHex)
            .putString(KEY_RECOLOR_DARK, settings.recolorDarkHex)
            .putBoolean(KEY_RECOLOR_KEEP_HUE, settings.recolorKeepHue)
            .putBoolean(KEY_RECOLOR_REVERSE_VIDEO, settings.recolorReverseVideo)
            .putString(KEY_FIT_MODE, settings.fitMode.name)
            .putString(KEY_READING_MODE, settings.readingMode.name)
            .putString(KEY_PAGE_TURN_ANIM, settings.pageTurnAnimation.name)
            .putString(KEY_QUICK_ACTIONS, settings.quickActions.joinToString(",") { it.name })
            .putBoolean(KEY_DUAL_PAGE, settings.dualPage)
            .putBoolean(KEY_SHOW_STATUS_BAR, settings.showStatusBar)
            .putBoolean(KEY_AUTO_CROP, settings.autoCropMargins)
            .putFloat(KEY_DIMMER, settings.screenDimmer.coerceIn(0f, 0.8f))
            .putBoolean(KEY_KEEP_SCREEN_ON, settings.keepScreenOn)
            .putBoolean(KEY_TAP_ZONES, settings.tapZonesEnabled)
            .putBoolean(KEY_VOLUME_KEYS, settings.volumeKeyPageTurn)
            .putBoolean(KEY_LANDSCAPE, settings.landscapeMode)
            .putFloat(KEY_REFLOW_FONT_SIZE, settings.reflowFontSizeSp.coerceIn(13f, 30f))
            .apply()
    }

    fun loadRecentDocuments(): List<RecentDocument> {
        val raw = prefs.getString(KEY_RECENTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        RecentDocument(
                            uriString = obj.getString("uri"),
                            displayName = obj.optString("name", "Document.pdf"),
                            lastPage = obj.optInt("lastPage", 0),
                            totalPages = obj.optInt("totalPages", 0),
                            lastOpenedAt = obj.optLong("lastOpenedAt", 0L),
                            fileSizeBytes = obj.optLong("fileSizeBytes", 0L)
                        )
                    )
                }
            }.sortedByDescending { it.lastOpenedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun upsertRecentDocument(doc: RecentDocument) {
        val current = loadRecentDocuments()
            .filterNot { it.uriString == doc.uriString }
            .toMutableList()
        current.add(0, doc)
        val trimmed = current.take(MAX_RECENTS)
        saveRecentDocuments(trimmed)
    }

    fun removeRecentDocument(uriString: String) {
        val filtered = loadRecentDocuments().filterNot { it.uriString == uriString }
        saveRecentDocuments(filtered)
    }

    fun clearAllRecents() {
        prefs.edit().remove(KEY_RECENTS).apply()
    }

    private fun saveRecentDocuments(list: List<RecentDocument>) {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject().apply {
                    put("uri", item.uriString)
                    put("name", item.displayName)
                    put("lastPage", item.lastPage)
                    put("totalPages", item.totalPages)
                    put("lastOpenedAt", item.lastOpenedAt)
                    put("fileSizeBytes", item.fileSizeBytes)
                }
            )
        }
        prefs.edit().putString(KEY_RECENTS, arr.toString()).apply()
    }

    fun loadHistory(uriString: String): DocPositionHistory {
        val raw = prefs.getString(KEY_HISTORY_PREFIX + docKey(uriString), null)
            ?: return DocPositionHistory()
        return try {
            val obj = JSONObject(raw)
            DocPositionHistory(
                pageIndex = obj.optInt("page", 0),
                zoom = obj.optDouble("zoom", 1.0).toFloat(),
                rotationDegrees = obj.optInt("rotation", 0),
                recolor = if (obj.has("recolor") && !obj.isNull("recolor")) {
                    obj.getBoolean("recolor")
                } else {
                    null
                }
            )
        } catch (_: Exception) {
            DocPositionHistory()
        }
    }

    fun saveHistory(uriString: String, history: DocPositionHistory) {
        val obj = JSONObject().apply {
            put("page", history.pageIndex)
            put("zoom", history.zoom.toDouble())
            put("rotation", history.rotationDegrees)
            if (history.recolor != null) {
                put("recolor", history.recolor)
            }
        }
        prefs.edit().putString(KEY_HISTORY_PREFIX + docKey(uriString), obj.toString()).apply()
    }

    fun loadBookmarks(uriString: String): List<BookmarkEntry> {
        val raw = prefs.getString(KEY_BOOKMARKS_PREFIX + docKey(uriString), null)
            ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        BookmarkEntry(
                            id = obj.getString("id"),
                            title = obj.optString("title", "Page ${obj.optInt("page", 0) + 1}"),
                            pageIndex = obj.optInt("page", 0),
                            createdAt = obj.optLong("createdAt", 0L)
                        )
                    )
                }
            }.sortedBy { it.pageIndex }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveBookmarks(uriString: String, bookmarks: List<BookmarkEntry>) {
        val arr = JSONArray()
        for (bm in bookmarks.sortedBy { it.pageIndex }) {
            arr.put(
                JSONObject().apply {
                    put("id", bm.id)
                    put("title", bm.title)
                    put("page", bm.pageIndex)
                    put("createdAt", bm.createdAt)
                }
            )
        }
        prefs.edit().putString(KEY_BOOKMARKS_PREFIX + docKey(uriString), arr.toString()).apply()
    }

    private fun docKey(uriString: String): String = uriString.hashCode().toUInt().toString(16)

    companion object {
        private const val PREFS_NAME = "skullz_pdf_prefs"
        private const val MAX_RECENTS = 25

        private const val KEY_RECOLOR = "recolor"
        private const val KEY_DEFAULT_RECOLOR = "default_recolor_enabled"
        private const val KEY_RECOLOR_LIGHT = "recolor_light"
        private const val KEY_RECOLOR_DARK = "recolor_dark"
        private const val KEY_RECOLOR_KEEP_HUE = "recolor_keep_hue"
        private const val KEY_RECOLOR_REVERSE_VIDEO = "recolor_reverse_video"
        private const val KEY_FIT_MODE = "fit_mode"
        private const val KEY_READING_MODE = "reading_mode"
        private const val KEY_PAGE_TURN_ANIM = "page_turn_animation"
        private const val KEY_QUICK_ACTIONS = "quick_actions"
        private const val KEY_DUAL_PAGE = "dual_page"
        private const val KEY_SHOW_STATUS_BAR = "show_status_bar"
        private const val KEY_AUTO_CROP = "auto_crop_margins"
        private const val KEY_DIMMER = "screen_dimmer"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_TAP_ZONES = "tap_zones_enabled"
        private const val KEY_VOLUME_KEYS = "volume_key_page_turn"
        private const val KEY_LANDSCAPE = "landscape_mode"
        private const val KEY_REFLOW_FONT_SIZE = "reflow_font_size_sp"
        private const val KEY_RECENTS = "recent_docs"
        private const val KEY_HISTORY_PREFIX = "hist_"
        private const val KEY_BOOKMARKS_PREFIX = "bmark_"
    }
}
