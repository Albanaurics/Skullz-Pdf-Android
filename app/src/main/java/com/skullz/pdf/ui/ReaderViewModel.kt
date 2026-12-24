package com.skullz.pdf.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.skullz.pdf.data.BookmarkEntry
import com.skullz.pdf.data.DocMetadata
import com.skullz.pdf.data.DocPositionHistory
import com.skullz.pdf.data.FitMode
import com.skullz.pdf.data.PageSizeInfo
import com.skullz.pdf.data.PreferencesStore
import com.skullz.pdf.data.ReaderSettings
import com.skullz.pdf.data.RecentDocument
import com.skullz.pdf.data.RecolorPreset
import com.skullz.pdf.data.SearchMatch
import com.skullz.pdf.data.TocEntry
import com.skullz.pdf.data.parseHexColor
import com.skullz.pdf.pdf.PdfEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ReaderUiState(
    val isDocumentOpen: Boolean = false,
    val isOpening: Boolean = false,
    val currentUriString: String? = null,
    val metadata: DocMetadata? = null,
    val pageCount: Int = 0,
    val pageSizes: List<PageSizeInfo> = emptyList(),
    val currentPage: Int = 0,
    val rotationDegrees: Int = 0,
    val zoom: Float = 1f,
    val settings: ReaderSettings = ReaderSettings(),
    val recentDocuments: List<RecentDocument> = emptyList(),
    val tocEntries: List<TocEntry> = emptyList(),
    val isTocLoading: Boolean = false,
    val bookmarks: List<BookmarkEntry> = emptyList(),
    val isSearchActive: Boolean = false,
    val isSearching: Boolean = false,
    val searchQuery: String = "",
    val searchProgress: Float = 0f,
    val searchMatches: List<SearchMatch> = emptyList(),
    val activeMatchIndex: Int = -1,
    val errorMessage: String? = null,
    val toastMessage: String? = null,
    val jumpRequestPage: Int? = null,
    val jumpRequestNonce: Long = 0L
)

class ReaderViewModel(application: Application) : AndroidViewModel(application) {

    private val store = PreferencesStore(application)
    private val engine = PdfEngine(application)

    private val _uiState = MutableStateFlow(
        ReaderUiState(
            settings = store.loadSettings(),
            recentDocuments = store.loadRecentDocuments()
        )
    )
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var toastJob: Job? = null
    private var prefetchJob: Job? = null

    fun openDocument(uri: Uri, displayName: String) {
        persistCurrentPosition()
        searchJob?.cancel()

        val uriStr = uri.toString()
        _uiState.update {
            it.copy(
                isOpening = true,
                errorMessage = null,
                tocEntries = emptyList(),
                isTocLoading = false,
                searchMatches = emptyList(),
                activeMatchIndex = -1,
                isSearchActive = false,
                searchQuery = ""
            )
        }

        viewModelScope.launch {
            val result = engine.open(uri, displayName)
            result.onSuccess { meta ->
                val history = store.loadHistory(uriStr)
                val bookmarks = store.loadBookmarks(uriStr)
                val restoredPage = history.pageIndex.coerceIn(0, (meta.pageCount - 1).coerceAtLeast(0))
                val updatedSettings = _uiState.value.settings.let { s ->
                    if (history.recolor != null) s.copy(recolor = history.recolor) else s
                }

                store.upsertRecentDocument(
                    RecentDocument(
                        uriString = uriStr,
                        displayName = meta.fileName,
                        lastPage = restoredPage,
                        totalPages = meta.pageCount,
                        lastOpenedAt = System.currentTimeMillis(),
                        fileSizeBytes = meta.fileSizeBytes
                    )
                )

                _uiState.update {
                    it.copy(
                        isDocumentOpen = true,
                        isOpening = false,
                        currentUriString = uriStr,
                        metadata = meta,
                        pageCount = meta.pageCount,
                        pageSizes = engine.pageSizes,
                        currentPage = restoredPage,
                        rotationDegrees = history.rotationDegrees,
                        zoom = history.zoom.coerceIn(1f, 4f),
                        settings = updatedSettings,
                        bookmarks = bookmarks,
                        recentDocuments = store.loadRecentDocuments(),
                        isTocLoading = true,
                        jumpRequestPage = if (restoredPage > 0) restoredPage else null,
                        jumpRequestNonce = System.nanoTime()
                    )
                }

                if (restoredPage > 0) {
                    showToast("Resumed page ${restoredPage + 1}")
                }

                val toc = engine.loadTableOfContents()
                _uiState.update {
                    it.copy(tocEntries = toc, isTocLoading = false)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isOpening = false,
                        isDocumentOpen = false,
                        errorMessage = err.message ?: "Failed to open PDF file."
                    )
                }
            }
        }
    }

    fun closeDocument() {
        persistCurrentPosition()
        searchJob?.cancel()
        viewModelScope.launch {
            engine.close()
        }
        _uiState.update {
            it.copy(
                isDocumentOpen = false,
                isOpening = false,
                currentUriString = null,
                metadata = null,
                pageCount = 0,
                pageSizes = emptyList(),
                currentPage = 0,
                tocEntries = emptyList(),
                bookmarks = emptyList(),
                isSearchActive = false,
                isSearching = false,
                searchQuery = "",
                searchMatches = emptyList(),
                activeMatchIndex = -1,
                recentDocuments = store.loadRecentDocuments()
            )
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? {
        val state = _uiState.value
        val s = state.settings
        val light = parseHexColor(s.recolorLightHex, android.graphics.Color.parseColor("#111111"))
        val dark = parseHexColor(s.recolorDarkHex, android.graphics.Color.parseColor("#E5E5E5"))
        return engine.renderPage(
            pageIndex = pageIndex,
            targetWidthPx = targetWidthPx,
            rotationDegrees = state.rotationDegrees,
            recolorKeepHue = s.recolorKeepHue,
            recolorActive = s.recolor,
            lightColor = light,
            darkColor = dark,
            reverseVideo = s.recolorReverseVideo
        )
    }

    fun prefetchAround(pageIndex: Int, targetWidthPx: Int) {
        val count = _uiState.value.pageCount
        if (count <= 1) return
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            kotlinx.coroutines.delay(90)
            val neighbors = listOf(pageIndex + 1, pageIndex + 2, pageIndex - 1)
                .filter { it in 0 until count }
            for (p in neighbors) {
                renderPage(p, targetWidthPx)
            }
        }
    }

    fun onVisiblePageChanged(pageIndex: Int) {
        val clamped = pageIndex.coerceIn(0, (_uiState.value.pageCount - 1).coerceAtLeast(0))
        if (clamped != _uiState.value.currentPage) {
            _uiState.update { it.copy(currentPage = clamped) }
        }
    }

    fun jumpToPage(pageIndex: Int) {
        val max = (_uiState.value.pageCount - 1).coerceAtLeast(0)
        val target = pageIndex.coerceIn(0, max)
        _uiState.update {
            it.copy(
                currentPage = target,
                jumpRequestPage = target,
                jumpRequestNonce = System.nanoTime()
            )
        }
    }

    fun clearJumpRequest() {
        _uiState.update { it.copy(jumpRequestPage = null) }
    }

    fun updateZoom(zoom: Float) {
        _uiState.update { it.copy(zoom = zoom.coerceIn(1f, 5f)) }
    }

    fun rotateClockwise() {
        val next = (_uiState.value.rotationDegrees + 90) % 360
        engine.evictCache()
        _uiState.update { it.copy(rotationDegrees = next) }
        showToast("Rotation ${next}°")
    }

    fun setFitMode(mode: FitMode) {
        val next = _uiState.value.settings.copy(fitMode = mode)
        store.saveSettings(next)
        _uiState.update { it.copy(settings = next, zoom = 1f) }
        showToast(mode.label)
    }

    fun toggleDualPage() {
        val next = _uiState.value.settings.copy(dualPage = !_uiState.value.settings.dualPage)
        store.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
        showToast(if (next.dualPage) "Dual-page ON" else "Dual-page OFF")
    }

    fun toggleStatusBar() {
        val next = _uiState.value.settings.copy(showStatusBar = !_uiState.value.settings.showStatusBar)
        store.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
    }

    fun toggleRecolor() {
        val next = _uiState.value.settings.copy(recolor = !_uiState.value.settings.recolor)
        store.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
        showToast(if (next.recolor) "Recolor ON" else "Recolor OFF")
    }

    fun updateRecolorSettings(
        enabled: Boolean = _uiState.value.settings.recolor,
        lightHex: String = _uiState.value.settings.recolorLightHex,
        darkHex: String = _uiState.value.settings.recolorDarkHex,
        keepHue: Boolean = _uiState.value.settings.recolorKeepHue,
        reverseVideo: Boolean = _uiState.value.settings.recolorReverseVideo
    ) {
        val next = _uiState.value.settings.copy(
            recolor = enabled,
            recolorLightHex = lightHex,
            recolorDarkHex = darkHex,
            recolorKeepHue = keepHue,
            recolorReverseVideo = reverseVideo
        )
        store.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
    }

    fun applyRecolorPreset(preset: RecolorPreset) {
        updateRecolorSettings(
            enabled = true,
            lightHex = preset.lightColorHex,
            darkHex = preset.darkColorHex,
            keepHue = preset.keepHue
        )
        showToast("Theme: ${preset.name}")
    }

    // --- Bookmarks ---

    fun addBookmark(title: String, pageIndex: Int = _uiState.value.currentPage) {
        val uri = _uiState.value.currentUriString ?: return
        val cleanTitle = title.trim().ifEmpty { "Page ${pageIndex + 1}" }
        val entry = BookmarkEntry(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            pageIndex = pageIndex
        )
        val updated = (_uiState.value.bookmarks + entry).sortedBy { it.pageIndex }
        store.saveBookmarks(uri, updated)
        _uiState.update { it.copy(bookmarks = updated) }
        showToast("Bookmarked page ${pageIndex + 1}")
    }

    fun deleteBookmark(id: String) {
        val uri = _uiState.value.currentUriString ?: return
        val updated = _uiState.value.bookmarks.filterNot { it.id == id }
        store.saveBookmarks(uri, updated)
        _uiState.update { it.copy(bookmarks = updated) }
    }

    // --- Search ---

    fun openSearch() {
        _uiState.update { it.copy(isSearchActive = true) }
    }

    fun closeSearch() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                isSearchActive = false,
                isSearching = false,
                searchProgress = 0f
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun runSearch(query: String = _uiState.value.searchQuery) {
        val trimmed = query.trim()
        searchJob?.cancel()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(searchMatches = emptyList(), activeMatchIndex = -1, isSearching = false)
            }
            return
        }

        _uiState.update {
            it.copy(
                searchQuery = trimmed,
                isSearching = true,
                searchProgress = 0f,
                searchMatches = emptyList(),
                activeMatchIndex = -1
            )
        }

        searchJob = viewModelScope.launch {
            val matches = engine.search(trimmed) { done, total ->
                val p = if (total > 0) done.toFloat() / total.toFloat() else 0f
                _uiState.update { it.copy(searchProgress = p) }
            }
            val firstIdx = if (matches.isNotEmpty()) {
                val fromCurrent = matches.indexOfFirst { it.pageIndex >= _uiState.value.currentPage }
                if (fromCurrent >= 0) fromCurrent else 0
            } else {
                -1
            }
            _uiState.update {
                it.copy(
                    isSearching = false,
                    searchMatches = matches,
                    activeMatchIndex = firstIdx
                )
            }
            if (firstIdx >= 0) {
                jumpToPage(matches[firstIdx].pageIndex)
            } else {
                showToast("No matches for \"$trimmed\"")
            }
        }
    }

    fun nextSearchMatch() {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return
        val next = (_uiState.value.activeMatchIndex + 1) % matches.size
        _uiState.update { it.copy(activeMatchIndex = next) }
        jumpToPage(matches[next].pageIndex)
    }

    fun prevSearchMatch() {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return
        val prev = if (_uiState.value.activeMatchIndex <= 0) {
            matches.lastIndex
        } else {
            _uiState.value.activeMatchIndex - 1
        }
        _uiState.update { it.copy(activeMatchIndex = prev) }
        jumpToPage(matches[prev].pageIndex)
    }

    // --- Recents & History ---

    fun removeRecent(uriString: String) {
        store.removeRecentDocument(uriString)
        _uiState.update { it.copy(recentDocuments = store.loadRecentDocuments()) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun persistCurrentPosition() {
        val state = _uiState.value
        val uri = state.currentUriString ?: return
        val meta = state.metadata ?: return
        store.saveHistory(
            uri,
            DocPositionHistory(
                pageIndex = state.currentPage,
                zoom = state.zoom,
                rotationDegrees = state.rotationDegrees,
                recolor = state.settings.recolor
            )
        )
        store.upsertRecentDocument(
            RecentDocument(
                uriString = uri,
                displayName = meta.fileName,
                lastPage = state.currentPage,
                totalPages = meta.pageCount,
                lastOpenedAt = System.currentTimeMillis(),
                fileSizeBytes = meta.fileSizeBytes
            )
        )
    }

    private fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            kotlinx.coroutines.delay(1600)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    override fun onCleared() {
        persistCurrentPosition()
        super.onCleared()
    }
}
