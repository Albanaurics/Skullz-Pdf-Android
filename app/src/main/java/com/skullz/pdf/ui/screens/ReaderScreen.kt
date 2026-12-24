package com.skullz.pdf.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skullz.pdf.data.FitMode
import com.skullz.pdf.data.parseHexColor
import com.skullz.pdf.pdf.RecolorProcessor
import com.skullz.pdf.ui.ReaderUiState
import com.skullz.pdf.ui.ReaderViewModel
import com.skullz.pdf.ui.components.BookmarksSheet
import com.skullz.pdf.ui.components.DocInfoDialog
import com.skullz.pdf.ui.components.RecolorSheet
import com.skullz.pdf.ui.components.SearchBarOverlay
import com.skullz.pdf.ui.components.TocSheet
import com.skullz.pdf.ui.theme.SkullzColors
import kotlin.math.abs

@Composable
fun ReaderScreen(
    uiState: ReaderUiState,
    viewModel: ReaderViewModel,
    onPickFile: () -> Unit,
    onCloseDocument: () -> Unit
) {
    var chromeVisible by remember { mutableStateOf(true) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showRecolorSheet by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }

    var scale by remember { mutableFloatStateOf(uiState.zoom.coerceIn(1f, 4f)) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var settledZoomBucket by remember { mutableFloatStateOf(1f) }

    // Quantize & debounce zoom so pinching stays smooth while settled zoom re-renders crisp vectors
    LaunchedEffect(scale) {
        val targetBucket = when {
            scale <= 1.15f -> 1.0f
            scale <= 1.75f -> 1.5f
            scale <= 2.5f -> 2.25f
            else -> 3.0f
        }
        if (targetBucket != settledZoomBucket) {
            kotlinx.coroutines.delay(140)
            settledZoomBucket = targetBucket
        }
    }

    val settings = uiState.settings
    val isDual = settings.dualPage
    val rowCount = remember(uiState.pageCount, isDual) {
        if (isDual) (uiState.pageCount + 1) / 2 else uiState.pageCount
    }

    val listState = rememberLazyListState()

    // Track visible page index
    val firstVisiblePage by remember(isDual, uiState.pageCount) {
        derivedStateOf {
            val row = listState.firstVisibleItemIndex
            val page = if (isDual) row * 2 else row
            page.coerceIn(0, (uiState.pageCount - 1).coerceAtLeast(0))
        }
    }
    LaunchedEffect(firstVisiblePage) {
        viewModel.onVisiblePageChanged(firstVisiblePage)
    }

    // Handle programmatic jumps (restore history, TOC, bookmark, search match)
    LaunchedEffect(uiState.jumpRequestNonce) {
        val target = uiState.jumpRequestPage ?: return@LaunchedEffect
        val row = if (isDual) target / 2 else target
        if (row in 0 until rowCount) {
            listState.scrollToItem(row)
        }
        viewModel.clearJumpRequest()
    }

    // Build GPU ColorFilter for fast standard recolor mode
    val recolorColorFilter: ColorFilter? = remember(
        settings.recolor,
        settings.recolorKeepHue,
        settings.recolorLightHex,
        settings.recolorDarkHex,
        settings.recolorReverseVideo
    ) {
        if (settings.recolor && !settings.recolorKeepHue) {
            val light = parseHexColor(settings.recolorLightHex, android.graphics.Color.parseColor("#111111"))
            val dark = parseHexColor(settings.recolorDarkHex, android.graphics.Color.parseColor("#E5E5E5"))
            val values = RecolorProcessor.buildColorMatrixValues(light, dark, settings.recolorReverseVideo)
            ColorFilter.colorMatrix(ColorMatrix(values))
        } else {
            null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SkullzColors.Background)
    ) {
        if (uiState.isOpening) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = SkullzColors.TextBright, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Opening PDF…",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = SkullzColors.TextMuted
                    )
                }
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                if (!uiState.isSearchActive) {
                                    chromeVisible = !chromeVisible
                                }
                            },
                            onDoubleTap = {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                    viewModel.updateZoom(1f)
                                } else {
                                    scale = 2.1f
                                    viewModel.updateZoom(2.1f)
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pointerCount = event.changes.count { it.pressed }
                                if (pointerCount >= 2 || scale > 1.02f) {
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                    val shouldZoom = pointerCount >= 2 && (abs(1f - zoomChange) > 0.005f || centroidSize > 0f)
                                    if (shouldZoom) {
                                        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                        val maxPanX = (size.width * (nextScale - 1f)) * 0.5f
                                        val maxPanY = (size.height * (nextScale - 1f)) * 0.5f
                                        scale = nextScale
                                        offset = if (nextScale <= 1.01f) {
                                            Offset.Zero
                                        } else {
                                            Offset(
                                                x = (offset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                                y = (offset.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                            )
                                        }
                                        viewModel.updateZoom(nextScale)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    } else if (scale > 1.02f && pointerCount == 1) {
                                        // Allow horizontal pan when zoomed in while letting vertical list scroll
                                        val maxPanX = (size.width * (scale - 1f)) * 0.5f
                                        if (abs(panChange.x) > abs(panChange.y) * 0.7f && maxPanX > 0f) {
                                            offset = Offset(
                                                x = (offset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                                y = offset.y
                                            )
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
            ) {
                val density = LocalDensity.current
                val containerWidthPx = with(density) { maxWidth.toPx().toInt() }.coerceAtLeast(320)
                val containerHeightDp = maxHeight
                val isBestFit = settings.fitMode == FitMode.BEST_FIT

                // Supersample 1.5x even at 1x zoom so small body text & equations look razor sharp
                val basePageWidthPx = if (isDual) (containerWidthPx / 2).coerceAtLeast(240) else containerWidthPx
                val renderWidthPx = (basePageWidthPx * 1.5f * settledZoomBucket).toInt().coerceIn(480, 3200)

                // Warm cache for adjacent pages so scrolling feels instant
                LaunchedEffect(firstVisiblePage, renderWidthPx, uiState.rotationDegrees, settings.recolor) {
                    viewModel.prefetchAround(firstVisiblePage, renderWidthPx)
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                    contentPadding = PaddingValues(
                        top = if (chromeVisible) 64.dp else 12.dp,
                        bottom = if (settings.showStatusBar) 44.dp else 12.dp,
                        start = 8.dp,
                        end = 8.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    items(count = rowCount, key = { it }) { rowIndex ->
                        if (isDual) {
                            val leftPage = rowIndex * 2
                            val rightPage = leftPage + 1
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PdfPageTile(
                                    pageIndex = leftPage,
                                    uiState = uiState,
                                    viewModel = viewModel,
                                    targetWidthPx = renderWidthPx,
                                    colorFilter = recolorColorFilter,
                                    bestFitHeightDp = if (isBestFit) (containerHeightDp - 80.dp) else null,
                                    modifier = Modifier.weight(1f)
                                )
                                if (rightPage < uiState.pageCount) {
                                    PdfPageTile(
                                        pageIndex = rightPage,
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        targetWidthPx = renderWidthPx,
                                        colorFilter = recolorColorFilter,
                                        bestFitHeightDp = if (isBestFit) (containerHeightDp - 80.dp) else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        } else {
                            PdfPageTile(
                                pageIndex = rowIndex,
                                uiState = uiState,
                                viewModel = viewModel,
                                targetWidthPx = renderWidthPx,
                                colorFilter = recolorColorFilter,
                                bestFitHeightDp = if (isBestFit) (containerHeightDp - 88.dp) else null,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Top Bar or Search Bar
        AnimatedVisibility(
            visible = chromeVisible || uiState.isSearchActive,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            if (uiState.isSearchActive) {
                SearchBarOverlay(
                    query = uiState.searchQuery,
                    isSearching = uiState.isSearching,
                    progress = uiState.searchProgress,
                    matchCount = uiState.searchMatches.size,
                    activeIndex = uiState.activeMatchIndex,
                    onQueryChange = { viewModel.updateSearchQuery(it) },
                    onSearch = { viewModel.runSearch(it) },
                    onNext = { viewModel.nextSearchMatch() },
                    onPrev = { viewModel.prevSearchMatch() },
                    onClose = { viewModel.closeSearch() }
                )
            } else {
                Surface(
                    color = SkullzColors.Surface.copy(alpha = 0.94f),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(52.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onCloseDocument) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = SkullzColors.TextBright
                            )
                        }
                        Text(
                            text = uiState.metadata?.fileName ?: "Skullz PDF",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SkullzColors.TextBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.openSearch() }) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = SkullzColors.TextPrimary
                            )
                        }
                        IconButton(onClick = { showTocSheet = true }) {
                            Icon(
                                imageVector = Icons.Rounded.List,
                                contentDescription = "Table of Contents",
                                tint = SkullzColors.TextPrimary
                            )
                        }
                        IconButton(onClick = { viewModel.toggleRecolor() }) {
                            Icon(
                                imageVector = Icons.Rounded.Contrast,
                                contentDescription = "Toggle Recolor",
                                tint = if (settings.recolor) SkullzColors.TextBright else SkullzColors.TextMuted
                            )
                        }
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More",
                                    tint = SkullzColors.TextPrimary
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                modifier = Modifier.background(SkullzColors.SurfaceElevated)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Bookmarks (${uiState.bookmarks.size})", color = SkullzColors.TextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.BookmarkBorder, null, tint = SkullzColors.TextMuted) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showBookmarksSheet = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Recolor Settings", color = SkullzColors.TextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.Palette, null, tint = SkullzColors.TextMuted) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showRecolorSheet = true
                                    }
                                )
                                HorizontalDivider(color = SkullzColors.Border)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (settings.fitMode == FitMode.WIDTH) "Fit: Best Fit" else "Fit: Width",
                                            color = SkullzColors.TextPrimary
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.FitScreen, null, tint = SkullzColors.TextMuted) },
                                    onClick = {
                                        showOverflowMenu = false
                                        val next = if (settings.fitMode == FitMode.WIDTH) FitMode.BEST_FIT else FitMode.WIDTH
                                        viewModel.setFitMode(next)
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (settings.dualPage) "Single-Page View" else "Dual-Page View",
                                            color = SkullzColors.TextPrimary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (settings.dualPage) Icons.Rounded.ViewAgenda else Icons.AutoMirrored.Rounded.MenuBook,
                                            null,
                                            tint = SkullzColors.TextMuted
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.toggleDualPage()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Rotate 90°", color = SkullzColors.TextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.RotateRight, null, tint = SkullzColors.TextMuted) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.rotateClockwise()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (settings.showStatusBar) "Hide Status Bar" else "Show Status Bar",
                                            color = SkullzColors.TextPrimary
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.toggleStatusBar()
                                    }
                                )
                                HorizontalDivider(color = SkullzColors.Border)
                                DropdownMenuItem(
                                    text = { Text("Document Info", color = SkullzColors.TextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.Info, null, tint = SkullzColors.TextMuted) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showInfoDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Open Another PDF", color = SkullzColors.TextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, tint = SkullzColors.TextMuted) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onPickFile()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Transient Toast pill
        AnimatedVisibility(
            visible = uiState.toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (settings.showStatusBar) 40.dp else 16.dp)
        ) {
            Surface(
                color = SkullzColors.SurfaceElevated.copy(alpha = 0.95f),
                shape = RoundedCornerShape(6.dp),
                shadowElevation = 4.dp
            ) {
                Text(
                    text = uiState.toastMessage.orEmpty(),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = SkullzColors.TextBright,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Minimalist Zathura-style bottom status bar
        AnimatedVisibility(
            visible = settings.showStatusBar && uiState.isDocumentOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = SkullzColors.Surface.copy(alpha = 0.96f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(28.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildString {
                            append(uiState.metadata?.fileName ?: "")
                            if (settings.recolor) append("  [recolor]")
                            if (settings.dualPage) append("  [2-up]")
                            if (uiState.rotationDegrees != 0) append("  [${uiState.rotationDegrees}°]")
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = SkullzColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val zoomPct = (scale * 100).toInt()
                    Text(
                        text = "${zoomPct}%  [${uiState.currentPage + 1}/${uiState.pageCount}]",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = SkullzColors.TextPrimary
                    )
                }
            }
        }
    }

    if (showTocSheet) {
        TocSheet(
            entries = uiState.tocEntries,
            isLoading = uiState.isTocLoading,
            currentPage = uiState.currentPage,
            onSelectPage = { page ->
                showTocSheet = false
                viewModel.jumpToPage(page)
            },
            onDismiss = { showTocSheet = false }
        )
    }

    if (showBookmarksSheet) {
        BookmarksSheet(
            bookmarks = uiState.bookmarks,
            currentPage = uiState.currentPage,
            onAddBookmark = { title -> viewModel.addBookmark(title) },
            onDeleteBookmark = { id -> viewModel.deleteBookmark(id) },
            onSelectPage = { page ->
                showBookmarksSheet = false
                viewModel.jumpToPage(page)
            },
            onDismiss = { showBookmarksSheet = false }
        )
    }

    if (showRecolorSheet) {
        RecolorSheet(
            settings = settings,
            onToggleEnabled = { viewModel.toggleRecolor() },
            onApplyPreset = { viewModel.applyRecolorPreset(it) },
            onUpdateCustom = { light, dark, keepHue, reverse ->
                viewModel.updateRecolorSettings(
                    lightHex = light,
                    darkHex = dark,
                    keepHue = keepHue,
                    reverseVideo = reverse
                )
            },
            onDismiss = { showRecolorSheet = false }
        )
    }

    if (showInfoDialog && uiState.metadata != null) {
        DocInfoDialog(
            metadata = uiState.metadata,
            onDismiss = { showInfoDialog = false }
        )
    }
}

@Composable
private fun PdfPageTile(
    pageIndex: Int,
    uiState: ReaderUiState,
    viewModel: ReaderViewModel,
    targetWidthPx: Int,
    colorFilter: ColorFilter?,
    bestFitHeightDp: androidx.compose.ui.unit.Dp?,
    modifier: Modifier = Modifier
) {
    val sizeInfo = uiState.pageSizes.getOrNull(pageIndex)
    val rot = ((uiState.rotationDegrees % 360) + 360) % 360
    val isSwapped = rot == 90 || rot == 270
    val ratio = if (sizeInfo != null && sizeInfo.height > 0 && sizeInfo.width > 0) {
        val w = if (isSwapped) sizeInfo.height.toFloat() else sizeInfo.width.toFloat()
        val h = if (isSwapped) sizeInfo.width.toFloat() else sizeInfo.height.toFloat()
        (w / h).coerceIn(0.3f, 3.0f)
    } else {
        0.707f // default A4 aspect ratio
    }

    val settings = uiState.settings
    // Key only by pageIndex/rotation so zoom & recolor updates never flash a blank page
    var bitmap by remember(pageIndex, rot) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(
        pageIndex,
        targetWidthPx,
        rot,
        settings.recolor,
        settings.recolorKeepHue,
        settings.recolorLightHex,
        settings.recolorDarkHex,
        settings.recolorReverseVideo
    ) {
        val rendered = viewModel.renderPage(pageIndex, targetWidthPx)
        if (rendered != null) {
            bitmap = rendered
        }
    }

    val hasSearchMatch = uiState.searchMatches.any { it.pageIndex == pageIndex }
    val placeholderColor = if (settings.recolor) SkullzColors.Surface else Color(0xFF1A1A1A)

    val boxModifier = if (bestFitHeightDp != null) {
        modifier.height(bestFitHeightDp).aspectRatio(ratio, matchHeightConstraintsFirst = true)
    } else {
        modifier.aspectRatio(ratio)
    }

    Box(
        modifier = boxModifier
            .background(placeholderColor)
            .border(0.5.dp, SkullzColors.Border.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                colorFilter = colorFilter,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = "${pageIndex + 1}",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = SkullzColors.TextSubtle
            )
        }

        if (hasSearchMatch) {
            Surface(
                color = SkullzColors.SurfaceElevated.copy(alpha = 0.88f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Text(
                    text = "MATCH",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    color = SkullzColors.TextBright,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
