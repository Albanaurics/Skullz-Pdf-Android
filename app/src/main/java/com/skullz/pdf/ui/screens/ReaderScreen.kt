package com.skullz.pdf.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Subject
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.skullz.pdf.data.FitMode
import com.skullz.pdf.data.PageTurnAnimation
import com.skullz.pdf.data.QuickAction
import com.skullz.pdf.data.ReadingMode
import com.skullz.pdf.data.parseHexColor
import com.skullz.pdf.pdf.RecolorProcessor
import com.skullz.pdf.ui.ReaderUiState
import com.skullz.pdf.ui.ReaderViewModel
import com.skullz.pdf.ui.components.BookmarksSheet
import com.skullz.pdf.ui.components.DocInfoDialog
import com.skullz.pdf.ui.components.ReadingSettingsSheet
import com.skullz.pdf.ui.components.RecolorSheet
import com.skullz.pdf.ui.components.SearchBarOverlay
import com.skullz.pdf.ui.components.TocSheet
import com.skullz.pdf.ui.theme.SkullzColors
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ReaderScreen(
    uiState: ReaderUiState,
    viewModel: ReaderViewModel,
    onPickFile: () -> Unit,
    onCloseDocument: () -> Unit
) {
    var chromeVisible by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showRecolorSheet by remember { mutableStateOf(false) }
    var showReadingSettings by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }

    val scaleAnim = remember { Animatable(uiState.zoom.coerceIn(1f, 4f)) }
    val offsetAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scale by remember { derivedStateOf { scaleAnim.value } }
    val offset by remember { derivedStateOf { offsetAnim.value } }
    var settledZoomBucket by remember { mutableFloatStateOf(1f) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPage by remember { mutableFloatStateOf(uiState.currentPage.toFloat()) }

    val settings = uiState.settings
    val readingMode = settings.readingMode
    val pageTurnAnim = settings.pageTurnAnimation
    val isDual = settings.dualPage && readingMode != ReadingMode.REFLOW
    val isPagedOrReflow = readingMode == ReadingMode.PAGED || readingMode == ReadingMode.REFLOW
    val rowCount = remember(uiState.pageCount, isDual) {
        if (isDual) (uiState.pageCount + 1) / 2 else uiState.pageCount
    }.coerceAtLeast(1)

    val listState = rememberLazyListState()
    val pagerState = rememberPagerState(
        initialPage = (if (isDual) uiState.currentPage / 2 else uiState.currentPage)
            .coerceIn(0, (rowCount - 1).coerceAtLeast(0)),
        pageCount = { rowCount }
    )
    val scope = rememberCoroutineScope()

    // Proper Android back button/gesture handling inside the reader
    BackHandler(enabled = true) {
        when {
            uiState.isSearchActive -> viewModel.closeSearch()
            chromeVisible -> chromeVisible = false
            else -> onCloseDocument()
        }
    }

    val latestReadingMode by rememberUpdatedState(readingMode)
    val latestTapZonesEnabled by rememberUpdatedState(settings.tapZonesEnabled)
    val latestChromeVisible by rememberUpdatedState(chromeVisible)
    val latestSearchActive by rememberUpdatedState(uiState.isSearchActive)

    // Debounce zoom bucket so pinching stays silky-smooth while settled zoom re-renders crisp vectors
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

    val activeRow by remember(isPagedOrReflow, rowCount) {
        derivedStateOf {
            if (isPagedOrReflow) pagerState.currentPage else listState.firstVisibleItemIndex
        }
    }
    LaunchedEffect(activeRow, isDual, uiState.pageCount) {
        val page = (if (isDual) activeRow * 2 else activeRow)
            .coerceIn(0, (uiState.pageCount - 1).coerceAtLeast(0))
        viewModel.onVisiblePageChanged(page)
        if (!isScrubbing) scrubPage = page.toFloat()
        if (isPagedOrReflow && scaleAnim.value > 1.02f) {
            offsetAnim.snapTo(Offset.Zero)
        }
    }

    LaunchedEffect(uiState.jumpRequestNonce) {
        val target = uiState.jumpRequestPage ?: return@LaunchedEffect
        val row = (if (isDual) target / 2 else target).coerceIn(0, rowCount - 1)
        if (isPagedOrReflow) {
            pagerState.scrollToPage(row)
        } else {
            listState.scrollToItem(row)
        }
        viewModel.clearJumpRequest()
    }

    LaunchedEffect(uiState.pageStepNonce) {
        val delta = uiState.pageStepDelta
        if (delta == 0) return@LaunchedEffect
        val targetRow = (activeRow + delta).coerceIn(0, rowCount - 1)
        if (isPagedOrReflow) {
            when (pageTurnAnim) {
                PageTurnAnimation.NONE -> pagerState.scrollToPage(targetRow)
                PageTurnAnimation.CURL -> pagerState.animateScrollToPage(
                    page = targetRow,
                    animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
                )
                PageTurnAnimation.BOOK_3D -> pagerState.animateScrollToPage(
                    page = targetRow,
                    animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing)
                )
                PageTurnAnimation.FADE -> pagerState.animateScrollToPage(
                    page = targetRow,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                )
                PageTurnAnimation.SLIDE -> pagerState.animateScrollToPage(
                    page = targetRow,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                )
            }
        } else {
            listState.animateScrollToItem(targetRow)
        }
        viewModel.clearPageStep()
    }

    LaunchedEffect(readingMode, isDual) {
        val row = (if (isDual) uiState.currentPage / 2 else uiState.currentPage)
            .coerceIn(0, rowCount - 1)
        offsetAnim.snapTo(Offset.Zero)
        if (readingMode == ReadingMode.REFLOW) {
            scaleAnim.snapTo(1f)
        }
        if (isPagedOrReflow) {
            pagerState.scrollToPage(row)
        } else {
            listState.scrollToItem(row)
        }
    }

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

    val readingBgColor = remember(
        settings.recolor,
        settings.recolorLightHex,
        settings.recolorDarkHex,
        settings.recolorReverseVideo
    ) {
        if (settings.recolor) {
            val hex = if (settings.recolorReverseVideo) settings.recolorDarkHex else settings.recolorLightHex
            Color(parseHexColor(hex, 0xFF0D0D0D.toInt()))
        } else {
            SkullzColors.Background
        }
    }

    val reflowTextColor = remember(
        settings.recolor,
        settings.recolorLightHex,
        settings.recolorDarkHex,
        settings.recolorReverseVideo
    ) {
        if (settings.recolor) {
            val hex = if (settings.recolorReverseVideo) settings.recolorLightHex else settings.recolorDarkHex
            Color(parseHexColor(hex, 0xFFE5E5E5.toInt()))
        } else {
            SkullzColors.TextPrimary
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(readingBgColor)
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
                            onTap = { tapOffset ->
                                if (latestSearchActive) return@detectTapGestures
                                val zoomed = scaleAnim.value > 1.05f
                                if (!latestTapZonesEnabled || latestChromeVisible || zoomed) {
                                    chromeVisible = !chromeVisible
                                    return@detectTapGestures
                                }
                                val relX = tapOffset.x / size.width.coerceAtLeast(1)
                                when {
                                    relX < 0.28f -> viewModel.requestPageStep(-1)
                                    relX > 0.72f -> viewModel.requestPageStep(1)
                                    else -> chromeVisible = true
                                }
                            },
                            onDoubleTap = { tapOffset ->
                                if (latestReadingMode == ReadingMode.REFLOW) return@detectTapGestures
                                scope.launch {
                                    if (scaleAnim.value > 1.05f) {
                                        launch { scaleAnim.animateTo(1f, spring(stiffness = 380f)) }
                                        launch { offsetAnim.animateTo(Offset.Zero, spring(stiffness = 380f)) }
                                        viewModel.updateZoom(1f)
                                    } else {
                                        val targetScale = 2.2f
                                        val center = Offset(size.width * 0.5f, size.height * 0.5f)
                                        val maxPanX = (size.width * (targetScale - 1f)) * 0.5f
                                        val maxPanY = (size.height * (targetScale - 1f)) * 0.5f
                                        // Zoom straight into the double-tapped point
                                        val rawX = (center.x - tapOffset.x) * (targetScale - 1f)
                                        val rawY = (center.y - tapOffset.y) * (targetScale - 1f)
                                        val targetOffset = Offset(
                                            x = rawX.coerceIn(-maxPanX, maxPanX),
                                            y = if (latestReadingMode == ReadingMode.PAGED) {
                                                rawY.coerceIn(-maxPanY, maxPanY)
                                            } else {
                                                0f
                                            }
                                        )
                                        launch { scaleAnim.animateTo(targetScale, spring(stiffness = 340f)) }
                                        launch { offsetAnim.animateTo(targetOffset, spring(stiffness = 340f)) }
                                        viewModel.updateZoom(targetScale)
                                    }
                                }
                            }
                        )
                    }
                    // True focal-point pinch zoom + silky-smooth 2D panning
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                if (latestReadingMode == ReadingMode.REFLOW) continue

                                val pointerCount = event.changes.count { it.pressed }
                                val currScale = scaleAnim.value
                                val currOffset = offsetAnim.value

                                if (pointerCount >= 2 || currScale > 1.02f) {
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                    val isPinch = pointerCount >= 2 &&
                                        (abs(1f - zoomChange) > 0.002f || centroidSize > 0f)

                                    if (isPinch) {
                                        val nextScale = (currScale * zoomChange).coerceIn(1f, 4f)
                                        val ratio = nextScale / currScale.coerceAtLeast(0.01f)
                                        val centroid = event.calculateCentroid(useCurrent = true)
                                        val center = Offset(size.width * 0.5f, size.height * 0.5f)
                                        val maxPanX = (size.width * (nextScale - 1f)) * 0.5f
                                        val maxPanY = (size.height * (nextScale - 1f)) * 0.5f

                                        val nextOffset = if (nextScale <= 1.01f) {
                                            Offset.Zero
                                        } else {
                                            // Anchor zoom strictly around the user's fingers
                                            val anchoredX = (currOffset.x + panChange.x) * ratio -
                                                (centroid.x - center.x) * (ratio - 1f)
                                            val anchoredY = if (latestReadingMode == ReadingMode.PAGED) {
                                                (currOffset.y + panChange.y) * ratio -
                                                    (centroid.y - center.y) * (ratio - 1f)
                                            } else {
                                                0f
                                            }
                                            Offset(
                                                x = anchoredX.coerceIn(-maxPanX, maxPanX),
                                                y = anchoredY.coerceIn(-maxPanY, maxPanY)
                                            )
                                        }

                                        scope.launch {
                                            scaleAnim.snapTo(nextScale)
                                            offsetAnim.snapTo(nextOffset)
                                        }
                                        viewModel.updateZoom(nextScale)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    } else if (currScale > 1.02f && pointerCount == 1) {
                                        val maxPanX = (size.width * (currScale - 1f)) * 0.5f
                                        val maxPanY = (size.height * (currScale - 1f)) * 0.5f

                                        if (latestReadingMode == ReadingMode.PAGED) {
                                            val nextOffset = Offset(
                                                x = (currOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                                y = (currOffset.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                            )
                                            scope.launch { offsetAnim.snapTo(nextOffset) }
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        } else {
                                            // Scroll mode: smooth horizontal pan while keeping vertical LazyColumn scroll effortless
                                            if (abs(panChange.x) > abs(panChange.y) * 0.6f && maxPanX > 0f) {
                                                val nextOffset = Offset(
                                                    x = (currOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                                    y = 0f
                                                )
                                                scope.launch { offsetAnim.snapTo(nextOffset) }
                                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                            }
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })

                            // Snap gently back to exact 1.0x centered if user pinched near minimum zoom
                            if (scaleAnim.value < 1.03f && scaleAnim.value != 1f) {
                                scope.launch {
                                    launch { scaleAnim.animateTo(1f, spring(stiffness = 420f)) }
                                    launch { offsetAnim.animateTo(Offset.Zero, spring(stiffness = 420f)) }
                                }
                                viewModel.updateZoom(1f)
                            }
                        }
                    }
            ) {
                val density = LocalDensity.current
                val containerWidthPx = with(density) { maxWidth.toPx().toInt() }.coerceAtLeast(320)
                val containerHeightDp = maxHeight
                val isBestFit = settings.fitMode == FitMode.BEST_FIT

                val basePageWidthPx = if (isDual) (containerWidthPx / 2).coerceAtLeast(240) else containerWidthPx
                val renderWidthPx = (basePageWidthPx * 1.4f * settledZoomBucket).toInt().coerceIn(480, 3200)

                if (readingMode != ReadingMode.REFLOW) {
                    LaunchedEffect(
                        uiState.currentPage,
                        renderWidthPx,
                        uiState.rotationDegrees,
                        settings.recolor,
                        settings.autoCropMargins
                    ) {
                        viewModel.prefetchAround(uiState.currentPage, renderWidthPx)
                    }
                }

                when (readingMode) {
                    ReadingMode.PAGED -> {
                        HorizontalPager(
                            state = pagerState,
                            pageSpacing = if (pageTurnAnim == PageTurnAnimation.SLIDE) 14.dp else 0.dp,
                            beyondViewportPageCount = 1,
                            userScrollEnabled = scale <= 1.02f,
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds()
                        ) { rowIndex ->
                            val pageOffset = ((pagerState.currentPage - rowIndex) +
                                pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                            val absOffset = abs(pageOffset)
                            val isTurningOut = pageOffset > 0f // page peeling away to the left
                            val zOrder = if (pageTurnAnim == PageTurnAnimation.CURL) {
                                // Keep the peeling top page ABOVE the revealed underlying page
                                if (pageOffset >= 0f) 1f else 0f
                            } else {
                                1f - absOffset
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(zOrder)
                                    .clipToBounds()
                                    .graphicsLayer {
                                        val s = scale
                                        val o = offset

                                        when (pageTurnAnim) {
                                            PageTurnAnimation.CURL -> {
                                                if (absOffset < 0.001f) {
                                                    // Resting page: ALWAYS pure center zoom & pan
                                                    transformOrigin = TransformOrigin.Center
                                                    scaleX = s
                                                    scaleY = s
                                                    translationX = o.x
                                                    translationY = o.y
                                                    rotationY = 0f
                                                    alpha = 1f
                                                } else if (isTurningOut) {
                                                    // Physical top leaf curving smoothly over the left spine
                                                    val eased = sin(absOffset * Math.PI * 0.5).toFloat()
                                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                                    cameraDistance = 12f * density.density
                                                    rotationY = -eased * 44f
                                                    translationX = (size.width * pageOffset * 0.35f) + o.x
                                                    translationY = o.y
                                                    scaleX = s * (1f - eased * 0.14f)
                                                    scaleY = s * (1f - eased * 0.04f)
                                                    alpha = (1f - eased * 0.28f).coerceIn(0f, 1f)
                                                } else {
                                                    // Underneath page stays flat & rises subtly into view
                                                    val reveal = 1f - absOffset
                                                    transformOrigin = TransformOrigin.Center
                                                    translationX = (size.width * pageOffset) + o.x
                                                    translationY = o.y
                                                    rotationY = 0f
                                                    val underScale = 0.965f + (0.035f * reveal)
                                                    scaleX = s * underScale
                                                    scaleY = s * underScale
                                                    alpha = 0.85f + (0.15f * reveal)
                                                }
                                            }
                                            PageTurnAnimation.BOOK_3D -> {
                                                val eased = sin(absOffset * Math.PI * 0.5).toFloat()
                                                transformOrigin = if (absOffset < 0.001f) {
                                                    TransformOrigin.Center
                                                } else {
                                                    TransformOrigin(
                                                        pivotFractionX = if (pageOffset >= 0f) 0f else 1f,
                                                        pivotFractionY = 0.5f
                                                    )
                                                }
                                                cameraDistance = 16f * density.density
                                                rotationY = (if (pageOffset >= 0f) -1f else 1f) * eased * 42f
                                                scaleX = s * (1f - eased * 0.08f)
                                                scaleY = s * (1f - eased * 0.06f)
                                                alpha = 1f - (eased * 0.35f)
                                                translationX = o.x
                                                translationY = o.y
                                            }
                                            PageTurnAnimation.FADE -> {
                                                transformOrigin = TransformOrigin.Center
                                                translationX = (size.width * pageOffset) + o.x
                                                translationY = o.y
                                                alpha = (1f - absOffset * 1.15f).coerceIn(0f, 1f)
                                                scaleX = s
                                                scaleY = s
                                                rotationY = 0f
                                            }
                                            PageTurnAnimation.SLIDE -> {
                                                transformOrigin = TransformOrigin.Center
                                                scaleX = s * (1f - absOffset * 0.025f)
                                                scaleY = s * (1f - absOffset * 0.025f)
                                                translationX = o.x
                                                translationY = o.y
                                                rotationY = 0f
                                                alpha = 1f
                                            }
                                            PageTurnAnimation.NONE -> {
                                                transformOrigin = TransformOrigin.Center
                                                scaleX = s
                                                scaleY = s
                                                translationX = o.x
                                                translationY = o.y
                                                rotationY = 0f
                                                alpha = 1f
                                            }
                                        }
                                    }
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 4.dp, vertical = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    BookSinglePageContent(
                                        rowIndex = rowIndex,
                                        isDual = isDual,
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        renderWidthPx = renderWidthPx,
                                        colorFilter = recolorColorFilter
                                    )
                                }

                                // Soft layered spine shadow for physical Paper Curl depth
                                if (pageTurnAnim == PageTurnAnimation.CURL && absOffset > 0.008f) {
                                    if (isTurningOut) {
                                        val edgeAlpha = (absOffset * 0.52f).coerceIn(0f, 0.52f)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.horizontalGradient(
                                                        0f to Color.Black.copy(alpha = edgeAlpha),
                                                        0.12f to Color.Black.copy(alpha = edgeAlpha * 0.42f),
                                                        0.4f to Color.Transparent,
                                                        0.94f to Color.Transparent,
                                                        1f to Color.Black.copy(alpha = edgeAlpha * 0.3f)
                                                    )
                                                )
                                        )
                                    } else {
                                        // Ambient cast shadow lifting off the underneath page
                                        val castAlpha = (absOffset * 0.38f).coerceIn(0f, 0.38f)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.horizontalGradient(
                                                        0f to Color.Black.copy(alpha = castAlpha),
                                                        0.45f to Color.Black.copy(alpha = castAlpha * 0.3f),
                                                        1f to Color.Transparent
                                                    )
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ReadingMode.REFLOW -> {
                        HorizontalPager(
                            state = pagerState,
                            pageSpacing = if (pageTurnAnim == PageTurnAnimation.SLIDE) 12.dp else 0.dp,
                            beyondViewportPageCount = 1,
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds()
                        ) { pageIndex ->
                            val pageOffset = ((pagerState.currentPage - pageIndex) +
                                pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                            val absOffset = abs(pageOffset)

                            ReflowPageView(
                                pageIndex = pageIndex,
                                viewModel = viewModel,
                                fontSizeSp = settings.reflowFontSizeSp,
                                textColor = reflowTextColor,
                                bgColor = readingBgColor,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        when (pageTurnAnim) {
                                            PageTurnAnimation.CURL, PageTurnAnimation.BOOK_3D -> {
                                                val eased = sin(absOffset * Math.PI * 0.5).toFloat()
                                                rotationY = (if (pageOffset >= 0f) -1f else 1f) * eased * 22f
                                                cameraDistance = 16f * density.density
                                                alpha = 1f - (eased * 0.32f)
                                            }
                                            PageTurnAnimation.FADE -> {
                                                translationX = size.width * pageOffset
                                                alpha = (1f - absOffset * 1.15f).coerceIn(0f, 1f)
                                            }
                                            PageTurnAnimation.SLIDE, PageTurnAnimation.NONE -> Unit
                                        }
                                    }
                            )
                        }
                    }

                    ReadingMode.SCROLL -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin.Center
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                },
                            contentPadding = PaddingValues(
                                top = if (chromeVisible) 64.dp else 10.dp,
                                bottom = if (settings.showStatusBar) 36.dp else 12.dp,
                                start = if (settings.autoCropMargins) 4.dp else 6.dp,
                                end = if (settings.autoCropMargins) 4.dp else 6.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            items(count = rowCount, key = { it }) { rowIndex ->
                                PageRowContent(
                                    rowIndex = rowIndex,
                                    isDual = isDual,
                                    uiState = uiState,
                                    viewModel = viewModel,
                                    renderWidthPx = renderWidthPx,
                                    colorFilter = recolorColorFilter,
                                    bestFitHeightDp = if (isBestFit) (containerHeightDp - 64.dp) else null
                                )
                            }
                        }
                    }
                }
            }
        }

        // In-app night brightness dimmer overlay
        if (settings.screenDimmer > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = settings.screenDimmer.coerceIn(0f, 0.8f)))
            )
        }

        // One-tap Reset Zoom pill when zoomed in
        AnimatedVisibility(
            visible = scale > 1.05f && !chromeVisible && !uiState.isSearchActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 10.dp, end = 12.dp)
        ) {
            Surface(
                color = SkullzColors.SurfaceElevated.copy(alpha = 0.9f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.clickable {
                    scope.launch {
                        launch { scaleAnim.animateTo(1f, spring(stiffness = 380f)) }
                        launch { offsetAnim.animateTo(Offset.Zero, spring(stiffness = 380f)) }
                    }
                    viewModel.updateZoom(1f)
                }
            ) {
                Text(
                    text = "${(scale * 100).toInt()}%  ✕",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = SkullzColors.TextBright,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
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
                    color = SkullzColors.Surface.copy(alpha = 0.95f),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(50.dp)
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
                            Icon(Icons.Rounded.Search, "Search", tint = SkullzColors.TextPrimary)
                        }
                        IconButton(onClick = { showInfoDialog = true }) {
                            Icon(Icons.Rounded.Info, "Document Info", tint = SkullzColors.TextPrimary)
                        }
                        IconButton(onClick = onPickFile) {
                            Icon(Icons.Rounded.FolderOpen, "Open PDF", tint = SkullzColors.TextPrimary)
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
                .padding(bottom = if (chromeVisible) 138.dp else if (settings.showStatusBar) 36.dp else 16.dp)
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

        // Customizable Thumb-Friendly Bottom HUD
        AnimatedVisibility(
            visible = chromeVisible && uiState.isDocumentOpen && !uiState.isSearchActive,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = SkullzColors.Surface.copy(alpha = 0.97f),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    val displayPage = if (isScrubbing) scrubPage.roundToInt() else uiState.currentPage
                    val pct = if (uiState.pageCount > 0) {
                        (((displayPage + 1).toFloat() / uiState.pageCount.toFloat()) * 100).roundToInt()
                    } else 0

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Page ${displayPage + 1} / ${uiState.pageCount}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = SkullzColors.TextBright
                        )
                        Text(
                            text = "$pct%  ·  ${readingMode.label}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = SkullzColors.TextMuted
                        )
                    }

                    if (uiState.pageCount > 1) {
                        Slider(
                            value = if (isScrubbing) scrubPage else uiState.currentPage.toFloat(),
                            onValueChange = {
                                isScrubbing = true
                                scrubPage = it
                            },
                            onValueChangeFinished = {
                                isScrubbing = false
                                viewModel.jumpToPage(scrubPage.roundToInt())
                            },
                            valueRange = 0f..(uiState.pageCount - 1).coerceAtLeast(1).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = SkullzColors.TextBright,
                                activeTrackColor = SkullzColors.TextBright,
                                inactiveTrackColor = SkullzColors.Highlight
                            ),
                            modifier = Modifier.height(30.dp)
                        )
                    }

                    val actions = settings.quickActions
                    val useScroll = actions.size > 5
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (useScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                        horizontalArrangement = if (useScroll) Arrangement.spacedBy(12.dp) else Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        actions.forEach { action ->
                            when (action) {
                                QuickAction.TOC -> BottomHudAction(
                                    icon = Icons.AutoMirrored.Rounded.List,
                                    label = "TOC",
                                    onClick = { showTocSheet = true }
                                )
                                QuickAction.MARKS -> BottomHudAction(
                                    icon = Icons.Rounded.BookmarkBorder,
                                    label = "Marks",
                                    onClick = { showBookmarksSheet = true }
                                )
                                QuickAction.THEME -> BottomHudAction(
                                    icon = Icons.Rounded.Contrast,
                                    label = "Theme",
                                    highlighted = settings.recolor,
                                    onClick = { viewModel.toggleRecolor() }
                                )
                                QuickAction.MODE -> BottomHudAction(
                                    icon = when (readingMode) {
                                        ReadingMode.SCROLL -> Icons.Rounded.ViewAgenda
                                        ReadingMode.PAGED -> Icons.AutoMirrored.Rounded.MenuBook
                                        ReadingMode.REFLOW -> Icons.AutoMirrored.Rounded.Subject
                                    },
                                    label = readingMode.label,
                                    onClick = {
                                        val next = when (readingMode) {
                                            ReadingMode.SCROLL -> ReadingMode.PAGED
                                            ReadingMode.PAGED -> ReadingMode.REFLOW
                                            ReadingMode.REFLOW -> ReadingMode.SCROLL
                                        }
                                        viewModel.setReadingMode(next)
                                    }
                                )
                                QuickAction.COMFORT -> BottomHudAction(
                                    icon = Icons.Rounded.Tune,
                                    label = "Comfort",
                                    onClick = { showReadingSettings = true }
                                )
                                QuickAction.SEARCH -> BottomHudAction(
                                    icon = Icons.Rounded.Search,
                                    label = "Search",
                                    onClick = { viewModel.openSearch() }
                                )
                                QuickAction.ORIENTATION -> BottomHudAction(
                                    icon = Icons.Rounded.ScreenRotation,
                                    label = if (settings.landscapeMode) "Port" else "Land",
                                    highlighted = settings.landscapeMode,
                                    onClick = { viewModel.toggleLandscapeMode() }
                                )
                                QuickAction.CROP -> BottomHudAction(
                                    icon = Icons.Rounded.Crop,
                                    label = "Crop",
                                    highlighted = settings.autoCropMargins,
                                    onClick = { viewModel.toggleAutoCropMargins() }
                                )
                                QuickAction.DUAL_PAGE -> BottomHudAction(
                                    icon = Icons.Rounded.ViewColumn,
                                    label = "2-Up",
                                    highlighted = settings.dualPage,
                                    onClick = { viewModel.toggleDualPage() }
                                )
                                QuickAction.INFO -> BottomHudAction(
                                    icon = Icons.Rounded.Info,
                                    label = "Info",
                                    onClick = { showInfoDialog = true }
                                )
                                QuickAction.OPEN -> BottomHudAction(
                                    icon = Icons.Rounded.FolderOpen,
                                    label = "Open",
                                    onClick = onPickFile
                                )
                            }
                        }
                    }
                }
            }
        }

        // Minimalist always-on bottom reading line when HUD is hidden
        AnimatedVisibility(
            visible = !chromeVisible && settings.showStatusBar && uiState.isDocumentOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = readingBgColor.copy(alpha = 0.90f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(22.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildString {
                            append(uiState.metadata?.fileName ?: "")
                            if (settings.autoCropMargins && readingMode != ReadingMode.REFLOW) append(" · crop")
                            when (readingMode) {
                                ReadingMode.PAGED -> append(" · book")
                                ReadingMode.REFLOW -> append(" · reflow")
                                ReadingMode.SCROLL -> Unit
                            }
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = SkullzColors.TextSubtle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val pct = if (uiState.pageCount > 0) {
                        (((uiState.currentPage + 1).toFloat() / uiState.pageCount.toFloat()) * 100).roundToInt()
                    } else 0
                    Text(
                        text = "${uiState.currentPage + 1}/${uiState.pageCount} ($pct%)",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = SkullzColors.TextMuted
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
                chromeVisible = false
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
                chromeVisible = false
                viewModel.jumpToPage(page)
            },
            onDismiss = { showBookmarksSheet = false }
        )
    }

    if (showReadingSettings) {
        ReadingSettingsSheet(
            settings = settings,
            onSetReadingMode = { viewModel.setReadingMode(it) },
            onSetPageTurnAnim = { viewModel.setPageTurnAnimation(it) },
            onToggleQuickAction = { viewModel.toggleQuickAction(it) },
            onResetQuickActions = { viewModel.resetQuickActions() },
            onSetFitMode = { viewModel.setFitMode(it) },
            onToggleDualPage = { viewModel.toggleDualPage() },
            onToggleAutoCrop = { viewModel.toggleAutoCropMargins() },
            onToggleKeepScreenOn = { viewModel.toggleKeepScreenOn() },
            onToggleTapZones = { viewModel.toggleTapZones() },
            onToggleVolumeKeys = { viewModel.toggleVolumeKeyPageTurn() },
            onToggleStatusBar = { viewModel.toggleStatusBar() },
            onToggleLandscape = { viewModel.toggleLandscapeMode() },
            onReflowFontSizeChange = { viewModel.setReflowFontSize(it) },
            onDimmerChange = { viewModel.setScreenDimmer(it) },
            onApplyPreset = { viewModel.applyRecolorPreset(it) },
            onToggleRecolor = { viewModel.toggleRecolor() },
            onOpenCustomRecolor = { showRecolorSheet = true },
            onDismiss = { showReadingSettings = false }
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
private fun BottomHudAction(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 4.dp)
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) SkullzColors.TextBright else SkullzColors.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = if (highlighted) SkullzColors.TextBright else SkullzColors.TextMuted
        )
    }
}

@Composable
private fun BookSinglePageContent(
    rowIndex: Int,
    isDual: Boolean,
    uiState: ReaderUiState,
    viewModel: ReaderViewModel,
    renderWidthPx: Int,
    colorFilter: ColorFilter?
) {
    if (isDual) {
        val leftPage = rowIndex * 2
        val rightPage = leftPage + 1
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BoundedPdfPageImage(
                pageIndex = leftPage,
                uiState = uiState,
                viewModel = viewModel,
                targetWidthPx = renderWidthPx,
                colorFilter = colorFilter,
                modifier = Modifier.weight(1f).fillMaxSize()
            )
            if (rightPage < uiState.pageCount) {
                BoundedPdfPageImage(
                    pageIndex = rightPage,
                    uiState = uiState,
                    viewModel = viewModel,
                    targetWidthPx = renderWidthPx,
                    colorFilter = colorFilter,
                    modifier = Modifier.weight(1f).fillMaxSize()
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    } else {
        BoundedPdfPageImage(
            pageIndex = rowIndex,
            uiState = uiState,
            viewModel = viewModel,
            targetWidthPx = renderWidthPx,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun BoundedPdfPageImage(
    pageIndex: Int,
    uiState: ReaderUiState,
    viewModel: ReaderViewModel,
    targetWidthPx: Int,
    colorFilter: ColorFilter?,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    var bitmap by remember(pageIndex, uiState.rotationDegrees) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(
        pageIndex,
        targetWidthPx,
        uiState.rotationDegrees,
        settings.recolor,
        settings.recolorKeepHue,
        settings.recolorLightHex,
        settings.recolorDarkHex,
        settings.recolorReverseVideo,
        settings.autoCropMargins
    ) {
        val rendered = viewModel.renderPage(pageIndex, targetWidthPx)
        if (rendered != null) bitmap = rendered
    }

    Box(
        modifier = modifier.clipToBounds(),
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
                fontSize = 13.sp,
                color = SkullzColors.TextSubtle
            )
        }
    }
}

@Composable
private fun ReflowPageView(
    pageIndex: Int,
    viewModel: ReaderViewModel,
    fontSizeSp: Float,
    textColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    var text by remember(pageIndex) { mutableStateOf<String?>(null) }

    LaunchedEffect(pageIndex) {
        text = viewModel.extractPageText(pageIndex)
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(pageIndex) {
        scrollState.scrollTo(0)
    }

    Box(
        modifier = modifier
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        when (val content = text) {
            null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = textColor.copy(alpha = 0.6f),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            "" -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No extractable text on page ${pageIndex + 1}.\n(May be a scanned image — switch to Book or Scroll mode.)",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                        color = textColor.copy(alpha = 0.6f)
                    )
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 22.dp, vertical = 28.dp)
                ) {
                    Text(
                        text = "PAGE ${pageIndex + 1}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 1.2.sp,
                        color = textColor.copy(alpha = 0.42f)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = content,
                        fontFamily = FontFamily.Serif,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * 1.62f).sp,
                        color = textColor
                    )
                    Spacer(modifier = Modifier.height(40.dp))
                }
            }
        }
    }
}

@Composable
private fun PageRowContent(
    rowIndex: Int,
    isDual: Boolean,
    uiState: ReaderUiState,
    viewModel: ReaderViewModel,
    renderWidthPx: Int,
    colorFilter: ColorFilter?,
    bestFitHeightDp: androidx.compose.ui.unit.Dp?
) {
    if (isDual) {
        val leftPage = rowIndex * 2
        val rightPage = leftPage + 1
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PdfPageTile(
                pageIndex = leftPage,
                uiState = uiState,
                viewModel = viewModel,
                targetWidthPx = renderWidthPx,
                colorFilter = colorFilter,
                bestFitHeightDp = bestFitHeightDp,
                modifier = Modifier.weight(1f)
            )
            if (rightPage < uiState.pageCount) {
                PdfPageTile(
                    pageIndex = rightPage,
                    uiState = uiState,
                    viewModel = viewModel,
                    targetWidthPx = renderWidthPx,
                    colorFilter = colorFilter,
                    bestFitHeightDp = bestFitHeightDp,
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
            colorFilter = colorFilter,
            bestFitHeightDp = bestFitHeightDp,
            modifier = Modifier.fillMaxWidth()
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
    val defaultRatio = if (sizeInfo != null && sizeInfo.height > 0 && sizeInfo.width > 0) {
        val w = if (isSwapped) sizeInfo.height.toFloat() else sizeInfo.width.toFloat()
        val h = if (isSwapped) sizeInfo.width.toFloat() else sizeInfo.height.toFloat()
        (w / h).coerceIn(0.3f, 3.0f)
    } else {
        0.707f
    }

    val settings = uiState.settings
    var bitmap by remember(pageIndex, rot) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(
        pageIndex,
        targetWidthPx,
        rot,
        settings.recolor,
        settings.recolorKeepHue,
        settings.recolorLightHex,
        settings.recolorDarkHex,
        settings.recolorReverseVideo,
        settings.autoCropMargins
    ) {
        val rendered = viewModel.renderPage(pageIndex, targetWidthPx)
        if (rendered != null) {
            bitmap = rendered
        }
    }

    val ratio = bitmap?.let { bmp ->
        if (bmp.height > 0) (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.3f, 3.0f)
        else defaultRatio
    } ?: defaultRatio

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
            .border(0.5.dp, SkullzColors.Border.copy(alpha = 0.35f)),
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
