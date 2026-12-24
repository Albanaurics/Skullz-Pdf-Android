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
        return ReaderSettings(
            recolor = prefs.getBoolean(KEY_RECOLOR, false),
            recolorLightHex = prefs.getString(KEY_RECOLOR_LIGHT, "#111111") ?: "#111111",
            recolorDarkHex = prefs.getString(KEY_RECOLOR_DARK, "#E5E5E5") ?: "#E5E5E5",
            recolorKeepHue = prefs.getBoolean(KEY_RECOLOR_KEEP_HUE, false),
            recolorReverseVideo = prefs.getBoolean(KEY_RECOLOR_REVERSE_VIDEO, false),
            fitMode = fitMode,
            dualPage = prefs.getBoolean(KEY_DUAL_PAGE, false),
            showStatusBar = prefs.getBoolean(KEY_SHOW_STATUS_BAR, true)
        )
    }

    fun saveSettings(settings: ReaderSettings) {
        prefs.edit()
            .putBoolean(KEY_RECOLOR, settings.recolor)
            .putString(KEY_RECOLOR_LIGHT, settings.recolorLightHex)
            .putString(KEY_RECOLOR_DARK, settings.recolorDarkHex)
            .putBoolean(KEY_RECOLOR_KEEP_HUE, settings.recolorKeepHue)
            .putBoolean(KEY_RECOLOR_REVERSE_VIDEO, settings.recolorReverseVideo)
            .putString(KEY_FIT_MODE, settings.fitMode.name)
            .putBoolean(KEY_DUAL_PAGE, settings.dualPage)
            .putBoolean(KEY_SHOW_STATUS_BAR, settings.showStatusBar)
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
        private const val KEY_RECOLOR_LIGHT = "recolor_light"
        private const val KEY_RECOLOR_DARK = "recolor_dark"
        private const val KEY_RECOLOR_KEEP_HUE = "recolor_keep_hue"
        private const val KEY_RECOLOR_REVERSE_VIDEO = "recolor_reverse_video"
        private const val KEY_FIT_MODE = "fit_mode"
        private const val KEY_DUAL_PAGE = "dual_page"
        private const val KEY_SHOW_STATUS_BAR = "show_status_bar"
        private const val KEY_RECENTS = "recent_docs"
        private const val KEY_HISTORY_PREFIX = "hist_"
        private const val KEY_BOOKMARKS_PREFIX = "bmark_"
    }
}
