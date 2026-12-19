package com.inktrail.reader.ui.reader

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inktrail.reader.LocalVolumeKeyInterceptor
import com.inktrail.reader.domain.model.HighlightRange
import com.inktrail.reader.domain.model.PageTurnMode
import com.inktrail.reader.domain.model.formatReadingDuration
import com.inktrail.reader.engine.ai.TermReference
import com.inktrail.reader.engine.converter.ChineseConversionMode
import com.inktrail.reader.domain.model.ReaderFontFamily
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.engine.importer.InlineStyleMarker
import com.inktrail.reader.engine.search.SearchHit
import com.inktrail.reader.ui.components.InkButtonTier
import com.inktrail.reader.ui.components.InkSlider
import com.inktrail.reader.ui.components.InkTieredButton
import com.inktrail.reader.ui.reader.components.AddNoteForSelectionDialog
import com.inktrail.reader.ui.reader.components.AiAssistantSheet
import com.inktrail.reader.ui.reader.components.AnnotationsListSheet
import com.inktrail.reader.ui.reader.components.ReaderOnboardingOverlay
import com.inktrail.reader.ui.reader.components.TermExplanationSheet
import com.inktrail.reader.ui.reader.components.BookSearchSheet
import com.inktrail.reader.ui.reader.components.ChapterDrawerSheet
import com.inktrail.reader.ui.reader.components.EditAnnotationDialog
import com.inktrail.reader.ui.reader.components.HighlightColorChoices
import com.inktrail.reader.ui.reader.components.TypographySettingsSheet
import com.inktrail.reader.ui.theme.LocalInkDesignTokens
import com.inktrail.reader.ui.theme.LocalSystemBarCoordinator
import com.inktrail.reader.ui.theme.LxgwWenKaiFontFamily
import com.inktrail.reader.ui.theme.ReaderPalette
import com.inktrail.reader.ui.theme.SystemBarSpec
import com.inktrail.reader.ui.theme.applySystemBarSpec
import com.inktrail.reader.ui.theme.rememberInkIndication
import com.inktrail.reader.ui.theme.toComposeFontFamily
import com.inktrail.reader.ui.theme.toInkDesignTokens
import com.inktrail.reader.ui.theme.toMaterialColorScheme
import com.inktrail.reader.ui.theme.toPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun ReaderRoute(
    ownerId: String = "reader-route",
    isForegroundOwner: Boolean = true,
    onBack: () -> Unit,
    viewModel: ReaderViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    BackHandler(
        enabled = uiState.pendingSelection != null ||
            uiState.editingAnnotation != null ||
            uiState.activePanel != ReaderPanel.NONE ||
            uiState.isMenuVisible
    ) {
        when {
            uiState.pendingSelection != null -> viewModel.dismissPendingSelection()
            uiState.editingAnnotation != null -> viewModel.dismissAnnotationEditor()
            uiState.activePanel != ReaderPanel.NONE -> viewModel.closeActivePanel()
            else -> viewModel.toggleMenu()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_PAUSE) {
                viewModel.persistProgressImmediate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.persistProgressImmediate()
        }
    }

    ReaderScreen(
        uiState = uiState,
        ownerId = ownerId,
        isForegroundOwner = isForegroundOwner,
        onBack = {
            viewModel.persistProgressImmediate()
            onBack()
        },
        onRemoveMissingBook = {
            coroutineScope.launch {
                viewModel.removeMissingBookRecord()
                onBack()
            }
        },
        onUpdatePaginationEnv = viewModel::updatePaginationEnv,
        onUserScrollStateChanged = viewModel::onUserScrollStateChanged,
        onPageSettled = viewModel::onPageSettled,
        onToggleMenu = viewModel::toggleMenu,
        onPreviousChapter = viewModel::jumpToPreviousChapter,
        onNextChapter = viewModel::jumpToNextChapter,
        onScrubToChapter = { idx ->
            viewModel.jumpToChapter(idx, 0, recordReturnAnchor = true, keepMenuOpen = true)
        },
        onReturnToPreviousPosition = viewModel::returnToPreviousPosition,
        onDismissJumpReturnAnchor = viewModel::dismissJumpReturnAnchor,
        onOpenChapterDrawer = viewModel::openChapterDrawer,
        onOpenTypographySettings = viewModel::openTypographySettings,
        onOpenSearchSheet = viewModel::openSearchSheet,
        onOpenAnnotationsSheet = viewModel::openAnnotationsSheet,
        onOpenAiSheet = viewModel::openAiSheet,
        onGeneratePlotSummary = viewModel::generatePlotSummary,
        onGenerateCharacterGraph = viewModel::generateCharacterGraph,
        onExplainSelectedTerm = viewModel::explainSelectedTerm,
        onRetryExplainTerm = viewModel::retryExplainTerm,
        onSaveTermExplanation = viewModel::saveTermExplanationToNotes,
        onJumpToTermReference = viewModel::jumpToTermReference,
        onReadingForegroundChanged = viewModel::onReadingForegroundChanged,
        onClosePanel = viewModel::closeActivePanel,
        onSelectChapter = { idx ->
            viewModel.jumpToChapter(idx, 0, recordReturnAnchor = true)
        },
        onToggleBookmark = viewModel::toggleCurrentChapterBookmark,
        onTextRangeSelected = viewModel::onTextRangeSelected,
        onExpandSelectionToSentence = viewModel::expandPendingSelectionToSentence,
        onSaveSelectionHighlight = viewModel::savePendingSelectionHighlight,
        onEraseSelectionHighlight = viewModel::erasePendingSelectionHighlight,
        onDismissPendingSelection = viewModel::dismissPendingSelection,
        onTapHighlight = viewModel::openAnnotationEditor,
        onSaveEditedNote = viewModel::saveEditedNote,
        onDeleteAnnotation = viewModel::deleteAnnotation,
        onDismissAnnotationEditor = viewModel::dismissAnnotationEditor,
        onJumpToAnnotation = viewModel::jumpToAnnotation,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onExecuteSearch = viewModel::executeSearch,
        onSelectSearchHit = viewModel::jumpToSearchResult,
        onToggleSpoilerFreeMode = viewModel::updateSpoilerFreeMode,
        onUpdateFontSize = viewModel::updateFontSize,
        onUpdateLineHeight = viewModel::updateLineHeight,
        onUpdateHorizontalMargin = viewModel::updateHorizontalMargin,
        onUpdateParagraphSpacing = viewModel::updateParagraphSpacing,
        onUpdateTheme = viewModel::updateTheme,
        onCycleQuickTheme = viewModel::cycleQuickTheme,
        onUpdateFontFamily = viewModel::updateFontFamily,
        onUpdatePageTurnMode = viewModel::updatePageTurnMode,
        onUpdateVolumeKeyPageTurn = viewModel::updateVolumeKeyPageTurn,
        onUpdateJustifiedAlignment = viewModel::updateJustifiedAlignment,
        onUpdateShowPaperTexture = viewModel::updateShowPaperTexture,
        onUpdateShowBottomProgressLine = viewModel::updateShowBottomProgressLine,
        onUpdateReaderBrightness = viewModel::updateReaderBrightness,
        onUpdateCleanerEnabled = viewModel::updateCleanerEnabled,
        onUpdateMergeBlankLines = viewModel::updateMergeBlankLines,
        onUpdateFixHardLineBreaks = viewModel::updateFixHardLineBreaks,
        onUpdateAddCjkSpacing = viewModel::updateAddCjkSpacing,
        onUpdateNormalizeParagraphIndent = viewModel::updateNormalizeParagraphIndent,
        onUpdateChineseConversionMode = viewModel::updateChineseConversionMode,
        onUpdateFocusLineMode = viewModel::updateFocusLineMode,
        onUpdateFocusLineSensitivity = viewModel::updateFocusLineSensitivity,
        onMarkReaderGuideSeen = viewModel::markReaderGuideSeen,
        onUpdateEinkMode = viewModel::updateEinkMode,
        onUpdateUseDynamicColor = viewModel::updateUseDynamicColor,
        onDismissOversizedLineWarning = viewModel::dismissOversizedLineWarning,
        onShowStatusMessage = viewModel::showStatusMessage,
        onClearStatusMessage = viewModel::clearStatusMessage
    )
}

@Composable
fun ReaderScreen(
    uiState: ReaderUiState,
    ownerId: String = rememberSaveable { UUID.randomUUID().toString() },
    isForegroundOwner: Boolean = true,
    onBack: () -> Unit,
    onRemoveMissingBook: () -> Unit,
    onUpdatePaginationEnv: (PaginationSpec, ComposeTextMeasureCallback) -> Unit,
    onUserScrollStateChanged: (Boolean) -> Unit,
    onPageSettled: (ReaderPageItem) -> Unit,
    onToggleMenu: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onScrubToChapter: (Int) -> Unit,
    onReturnToPreviousPosition: () -> Unit,
    onDismissJumpReturnAnchor: () -> Unit,
    onOpenChapterDrawer: () -> Unit,
    onOpenTypographySettings: () -> Unit,
    onOpenSearchSheet: () -> Unit,
    onOpenAnnotationsSheet: () -> Unit,
    onOpenAiSheet: () -> Unit,
    onGeneratePlotSummary: () -> Unit,
    onGenerateCharacterGraph: () -> Unit,
    onExplainSelectedTerm: () -> Unit,
    onRetryExplainTerm: () -> Unit,
    onSaveTermExplanation: () -> Unit,
    onJumpToTermReference: (TermReference) -> Unit,
    onReadingForegroundChanged: (Boolean) -> Unit,
    onClosePanel: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    onToggleBookmark: () -> Unit,
    onTextRangeSelected: (chapterIndex: Int, startOffset: Int, endOffset: Int) -> Unit,
    onExpandSelectionToSentence: () -> Unit,
    onSaveSelectionHighlight: (colorHex: Long, noteContent: String?) -> Unit,
    onEraseSelectionHighlight: () -> Unit,
    onDismissPendingSelection: () -> Unit,
    onTapHighlight: (HighlightRange) -> Unit,
    onSaveEditedNote: (annotationId: Long, noteContent: String?) -> Unit,
    onDeleteAnnotation: (Long) -> Unit,
    onDismissAnnotationEditor: () -> Unit,
    onJumpToAnnotation: (HighlightRange) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onExecuteSearch: () -> Unit,
    onSelectSearchHit: (SearchHit) -> Unit,
    onToggleSpoilerFreeMode: (Boolean) -> Unit,
    onUpdateFontSize: (Float) -> Unit,
    onUpdateLineHeight: (Float) -> Unit,
    onUpdateHorizontalMargin: (Int) -> Unit,
    onUpdateParagraphSpacing: (Int) -> Unit,
    onUpdateTheme: (ReaderTheme) -> Unit,
    onCycleQuickTheme: () -> Unit,
    onUpdateFontFamily: (ReaderFontFamily) -> Unit,
    onUpdatePageTurnMode: (PageTurnMode) -> Unit,
    onUpdateVolumeKeyPageTurn: (Boolean) -> Unit,
    onUpdateJustifiedAlignment: (Boolean) -> Unit,
    onUpdateShowPaperTexture: (Boolean) -> Unit,
    onUpdateShowBottomProgressLine: (Boolean) -> Unit,
    onUpdateReaderBrightness: (Float) -> Unit,
    onUpdateCleanerEnabled: (Boolean) -> Unit,
    onUpdateMergeBlankLines: (Boolean) -> Unit,
    onUpdateFixHardLineBreaks: (Boolean) -> Unit,
    onUpdateAddCjkSpacing: (Boolean) -> Unit,
    onUpdateNormalizeParagraphIndent: (Boolean) -> Unit,
    onUpdateChineseConversionMode: (ChineseConversionMode) -> Unit,
    onUpdateFocusLineMode: (Boolean) -> Unit,
    onUpdateFocusLineSensitivity: (Float) -> Unit,
    onMarkReaderGuideSeen: () -> Unit,
    onUpdateEinkMode: (Boolean) -> Unit,
    onUpdateUseDynamicColor: (Boolean) -> Unit,
    onDismissOversizedLineWarning: () -> Unit,
    onShowStatusMessage: (String) -> Unit,
    onClearStatusMessage: () -> Unit
) {
    val prefs = uiState.preferences
    val palette = remember(prefs.resolvedReaderTheme, prefs.einkMode) {
        prefs.resolvedReaderTheme.toPalette(forceEink = prefs.einkMode)
    }
    val animatedBackground by animateColorAsState(palette.background, label = "readerBg")
    val resolvedBackground = if (palette.isEink) palette.background else animatedBackground
    val view = LocalView.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            onReadingForegroundChanged(true)
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> onReadingForegroundChanged(true)
                Lifecycle.Event.ON_PAUSE -> onReadingForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onReadingForegroundChanged(false)
        }
    }

    val showSystemBars = uiState.isMenuVisible || uiState.activePanel != ReaderPanel.NONE
    val isDarkTheme = palette.theme.isDark && !palette.isEink
    val coordinator = LocalSystemBarCoordinator.current

    // Local brightness preview during edge-drag or settings-slider drag so DataStore is only written on drag end.
    var previewBrightness by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(prefs.readerBrightness) {
        previewBrightness = null
    }
    val effectiveBrightness = previewBrightness ?: prefs.readerBrightness
    val targetScreenBrightness = if (effectiveBrightness < 0f) {
        -1f
    } else {
        effectiveBrightness.coerceIn(ReaderPreferences.MIN_BRIGHTNESS, ReaderPreferences.MAX_BRIGHTNESS)
    }

    val desiredSystemBarSpec = SystemBarSpec(
        lightStatusBars = !isDarkTheme,
        lightNavigationBars = !isDarkTheme,
        statusBarVisible = showSystemBars,
        navBarContrastEnforced = false,
        legacyStatusBarColor = android.graphics.Color.TRANSPARENT,
        legacyNavBarColor = android.graphics.Color.TRANSPARENT,
        immersiveBehavior = true,
        screenBrightness = targetScreenBrightness
    )

    if (!view.isInEditMode) {
        if (coordinator != null) {
            if (isForegroundOwner) {
                SideEffect {
                    coordinator.updateReaderSpec(ownerId = ownerId, spec = desiredSystemBarSpec)
                }
            }
            DisposableEffect(coordinator, ownerId) {
                onDispose {
                    coordinator.clearReaderSpec(ownerId = ownerId)
                }
            }
        } else {
            // Standalone fallback only when ReaderScreen is hosted outside InkTrailTheme
            SideEffect {
                val window = (view.context as? Activity)?.window ?: return@SideEffect
                applySystemBarSpec(window = window, view = view, spec = desiredSystemBarSpec, previous = null)
            }
            DisposableEffect(view) {
                val window = (view.context as? Activity)?.window
                val originalBrightness = window?.attributes?.screenBrightness ?: -1f
                onDispose {
                    if (window != null) {
                        val lp = window.attributes
                        lp.screenBrightness = originalBrightness
                        window.attributes = lp
                        val controller = WindowCompat.getInsetsController(window, view)
                        controller.show(WindowInsetsCompat.Type.statusBars())
                    }
                }
            }
        }
    }

    // Edge brightness gesture indicator state
    var isAdjustingBrightness by remember { mutableStateOf(false) }
    var brightnessOverlayValue by remember { mutableFloatStateOf(0.5f) }
    LaunchedEffect(isAdjustingBrightness) {
        if (!isAdjustingBrightness) {
            delay(1100L)
        }
    }
    var showBrightnessHud by remember { mutableStateOf(false) }
    LaunchedEffect(isAdjustingBrightness, brightnessOverlayValue) {
        if (isAdjustingBrightness) {
            showBrightnessHud = true
        } else if (showBrightnessHud) {
            delay(1000L)
            showBrightnessHud = false
        }
    }

    // Note dialog triggered from floating selection toolbar
    var showNoteDialogForSelection by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.pendingSelection) {
        if (uiState.pendingSelection == null) {
            showNoteDialogForSelection = false
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onClearStatusMessage()
        }
    }

    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 64)

    val composeFontFamily = remember(prefs.fontFamily) { prefs.fontFamily.toComposeFontFamily() }
    val bodyTextStyle = remember(
        prefs.fontSizeSp,
        prefs.lineHeightMultiplier,
        palette.primaryText,
        composeFontFamily,
        prefs.justifiedAlignment
    ) {
        TextStyle(
            fontFamily = composeFontFamily,
            fontSize = prefs.fontSizeSp.sp,
            lineHeight = (prefs.fontSizeSp * prefs.lineHeightMultiplier).sp,
            color = palette.primaryText,
            textAlign = if (prefs.justifiedAlignment) TextAlign.Justify else TextAlign.Start,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None
            )
        )
    }

    val paragraphSpacingPx = with(density) { prefs.paragraphSpacingDp.dp.toPx() }
    val fontSizePx = with(density) { prefs.fontSizeSp.sp.toPx() }
    val blankLineHeightPx = remember(fontSizePx, prefs.lineHeightMultiplier, paragraphSpacingPx) {
        ComposeTextMeasureCallback.computeBlankLineHeightPx(
            fontSizePx = fontSizePx,
            lineHeightMultiplier = prefs.lineHeightMultiplier,
            paragraphSpacingPx = paragraphSpacingPx
        )
    }
    val blankLineHeightDp = with(density) { blankLineHeightPx.toDp() }

    val readerColorScheme = remember(palette) { palette.toMaterialColorScheme() }
    val readerDesignTokens = remember(palette) { palette.toInkDesignTokens() }

    MaterialTheme(
        colorScheme = readerColorScheme,
        typography = MaterialTheme.typography
    ) {
        @OptIn(ExperimentalMaterial3Api::class)
        val resolvedRippleConfig = if (palette.isEink) null else LocalRippleConfiguration.current
        @OptIn(ExperimentalMaterial3Api::class)
        CompositionLocalProvider(
            LocalInkDesignTokens provides readerDesignTokens,
            LocalContentColor provides palette.primaryText,
            LocalIndication provides rememberInkIndication(isEink = palette.isEink),
            LocalRippleConfiguration provides resolvedRippleConfig
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(resolvedBackground)
            ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .navigationBarsPadding()
        ) {
            val marginPx = with(density) { prefs.horizontalMarginDp.dp.roundToPx() }
            val verticalPadPx = with(density) { 4.dp.roundToPx() }
            val paginationSafetyPx = with(density) { 16.dp.roundToPx() }
            val headerHeightPx = with(density) { READER_HEADER_STRIP_HEIGHT_DP.roundToPx() }
            val footerHeightPx = with(density) { READER_FOOTER_STRIP_HEIGHT_DP.roundToPx() }
            val widthPx = (constraints.maxWidth - marginPx * 2).coerceAtLeast(1)
            val heightPx = (constraints.maxHeight - headerHeightPx - footerHeightPx - verticalPadPx * 2 - paginationSafetyPx)
                .coerceAtLeast(1)

            val spec = remember(
                widthPx,
                heightPx,
                prefs.fontSizeSp,
                prefs.lineHeightMultiplier,
                prefs.horizontalMarginDp,
                prefs.paragraphSpacingDp,
                prefs.fontFamily,
                prefs.justifiedAlignment,
                prefs.chineseConversionMode
            ) {
                PaginationSpec(
                    contentWidthPx = widthPx,
                    contentHeightPx = heightPx,
                    fontSizeSp = prefs.fontSizeSp,
                    lineHeightMultiplier = prefs.lineHeightMultiplier,
                    horizontalMarginDp = prefs.horizontalMarginDp,
                    paragraphSpacingDp = prefs.paragraphSpacingDp,
                    fontFamily = prefs.fontFamily,
                    justifiedAlignment = prefs.justifiedAlignment,
                    chineseConversionMode = prefs.chineseConversionMode
                )
            }

            val callback = remember(textMeasurer, bodyTextStyle, spec, paragraphSpacingPx, blankLineHeightPx) {
                ComposeTextMeasureCallback(
                    textMeasurer = textMeasurer,
                    bodyTextStyle = bodyTextStyle,
                    contentWidthPx = spec.contentWidthPx,
                    contentHeightPx = spec.contentHeightPx,
                    paragraphSpacingPx = paragraphSpacingPx,
                    blankLineHeightPx = blankLineHeightPx,
                    defaultImageAspectRatio = ComposeTextMeasureCallback.DEFAULT_IMAGE_ASPECT_RATIO
                )
            }

            LaunchedEffect(spec, callback) {
                onUpdatePaginationEnv(spec, callback)
            }
        }

        when {
            uiState.isFileMissing || (!uiState.isLoading && uiState.errorMessage != null && uiState.pages.isEmpty()) -> {
                ReaderErrorView(
                    message = uiState.errorMessage ?: "无法读取书籍内容",
                    isFileMissing = uiState.isFileMissing,
                    palette = palette,
                    onBack = onBack,
                    onRemoveMissingBook = onRemoveMissingBook,
                    modifier = Modifier
                        .fillMaxSize()
                        .displayCutoutPadding()
                        .navigationBarsPadding()
                )
            }
            uiState.isLoading && uiState.pages.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.accent)
                }
            }
            else -> {
                ReaderPageTurner(
                    uiState = uiState,
                    palette = palette,
                    bodyTextStyle = bodyTextStyle,
                    showPaperTexture = prefs.showPaperTexture && !palette.isEink && prefs.resolvedReaderTheme != ReaderTheme.OLED_BLACK,
                    showBottomProgressLine = prefs.showBottomProgressLine,
                    horizontalMarginDp = prefs.horizontalMarginDp.dp,
                    paragraphSpacingDp = prefs.paragraphSpacingDp.dp,
                    blankLineHeightDp = blankLineHeightDp,
                    focusLineMode = prefs.focusLineMode,
                    focusLineSensitivity = prefs.focusLineSensitivity,
                    pageTurnMode = if (palette.isEink) PageTurnMode.NONE else prefs.pageTurnMode,
                    volumeKeyPageTurn = prefs.volumeKeyPageTurn,
                    onUserScrollStateChanged = onUserScrollStateChanged,
                    onPageSettled = onPageSettled,
                    onToggleMenu = onToggleMenu,
                    onTextRangeSelected = onTextRangeSelected,
                    onExpandSelectionToSentence = onExpandSelectionToSentence,
                    onQuickHighlight = { colorHex -> onSaveSelectionHighlight(colorHex, null) },
                    onOpenNoteDialog = { showNoteDialogForSelection = true },
                    onExplainSelection = onExplainSelectedTerm,
                    onCopySelection = { text ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("InkTrail", text))
                        onShowStatusMessage("已复制选中文本")
                        onDismissPendingSelection()
                    },
                    onEraseSelectionHighlight = onEraseSelectionHighlight,
                    onDismissPendingSelection = onDismissPendingSelection,
                    onTapHighlight = onTapHighlight
                )
            }
        }

        AnimatedVisibility(
            visible = uiState.oversizedLineWarningVisible,
            enter = if (palette.isEink) EnterTransition.None else fadeIn(),
            exit = if (palette.isEink) ExitTransition.None else fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .displayCutoutPadding()
                .padding(top = 40.dp)
        ) {
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = prefs.horizontalMarginDp.dp, vertical = 4.dp)
                    .border(1.dp, palette.divider, RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "检测到超长无换行单行段落，已自动流式分片以保证流畅阅读。",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryText,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismissOversizedLineWarning,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "关闭提示",
                            tint = palette.secondaryText,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Left-edge vertical brightness gesture strip
        if (uiState.activePanel == ReaderPanel.NONE &&
            uiState.pendingSelection == null &&
            uiState.editingAnnotation == null
        ) {
            val latestPersistedBrightness by rememberUpdatedState(prefs.readerBrightness)
            val latestBrightness by rememberUpdatedState(
                if (effectiveBrightness < 0f) 0.5f else effectiveBrightness
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight(0.75f)
                    .width(28.dp)
                    .pointerInput(Unit) {
                        var currentVal = latestBrightness
                        var didDrag = false
                        detectVerticalDragGestures(
                            onDragStart = {
                                currentVal = latestBrightness
                                didDrag = false
                                brightnessOverlayValue = currentVal
                                previewBrightness = currentVal
                                isAdjustingBrightness = true
                            },
                            onDragEnd = {
                                isAdjustingBrightness = false
                                if (didDrag && currentVal != latestPersistedBrightness) {
                                    onUpdateReaderBrightness(currentVal)
                                } else {
                                    previewBrightness = null
                                }
                            },
                            onDragCancel = {
                                isAdjustingBrightness = false
                                if (didDrag && currentVal != latestPersistedBrightness) {
                                    onUpdateReaderBrightness(currentVal)
                                } else {
                                    previewBrightness = null
                                }
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                didDrag = true
                                val delta = -dragAmount / size.height.toFloat().coerceAtLeast(1f)
                                currentVal = (currentVal + delta * 1.15f).coerceIn(
                                    ReaderPreferences.MIN_BRIGHTNESS,
                                    ReaderPreferences.MAX_BRIGHTNESS
                                )
                                brightnessOverlayValue = currentVal
                                previewBrightness = currentVal
                            }
                        )
                    }
            )
        }

        // Brightness feedback HUD
        AnimatedVisibility(
            visible = showBrightnessHud,
            enter = if (palette.isEink) EnterTransition.None else fadeIn(),
            exit = if (palette.isEink) ExitTransition.None else fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 84.dp)
        ) {
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(22.dp),
                shadowElevation = if (palette.isEink) 0.dp else 4.dp,
                modifier = Modifier.border(1.dp, palette.divider, RoundedCornerShape(22.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BrightnessMedium,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(
                        modifier = Modifier
                            .width(100.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(palette.inactiveTrack)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(brightnessOverlayValue.coerceIn(0.05f, 1f))
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accent)
                        )
                    }
                    Text(
                        text = "${(brightnessOverlayValue * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.primaryText,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        ReaderOverlayBars(
            visible = uiState.isMenuVisible && uiState.activePanel == ReaderPanel.NONE,
            bookTitle = uiState.book?.title.orEmpty(),
            chapterTitle = uiState.currentChapterTitle,
            chapters = uiState.chapters,
            currentChapterIndex = uiState.currentChapterIndex,
            chapterProgressLabel = buildString {
                append("第 ${uiState.currentChapterIndex + 1}/${uiState.chapters.size.coerceAtLeast(1)} 章 · 本章 ${uiState.currentPageInChapter + 1}/${uiState.currentChapterTotalPages} 页")
                val totalBookSeconds = (uiState.book?.readingTimeSeconds ?: 0L) + uiState.sessionReadingSeconds
                if (totalBookSeconds > 0L) {
                    append(" · 已读 ${formatReadingDuration(totalBookSeconds)}")
                }
            },
            hasPrevChapter = uiState.currentChapterIndex > 0,
            hasNextChapter = uiState.currentChapterIndex + 1 < uiState.chapters.size,
            isBookmarked = uiState.isCurrentChapterBookmarked,
            focusLineEnabled = prefs.focusLineMode,
            activeTheme = prefs.resolvedReaderTheme,
            jumpReturnAnchor = uiState.jumpReturnAnchor,
            palette = palette,
            onBack = onBack,
            onPreviousChapter = onPreviousChapter,
            onNextChapter = onNextChapter,
            onScrubToChapter = onScrubToChapter,
            onReturnToPreviousPosition = onReturnToPreviousPosition,
            onDismissJumpReturnAnchor = onDismissJumpReturnAnchor,
            onOpenSearchSheet = onOpenSearchSheet,
            onToggleBookmark = onToggleBookmark,
            onOpenAnnotationsSheet = onOpenAnnotationsSheet,
            onOpenAiSheet = onOpenAiSheet,
            onOpenChapterDrawer = onOpenChapterDrawer,
            onOpenTypographySettings = onOpenTypographySettings,
            onCycleQuickTheme = onCycleQuickTheme,
            onToggleFocusLine = { onUpdateFocusLineMode(!prefs.focusLineMode) }
        )

        ChapterDrawerSheet(
            visible = uiState.activePanel == ReaderPanel.CHAPTER_DRAWER,
            bookTitle = uiState.book?.title.orEmpty(),
            chapters = uiState.chapters,
            currentChapterIndex = uiState.currentChapterIndex,
            palette = palette,
            onSelectChapter = onSelectChapter,
            onDismiss = onClosePanel
        )

        TypographySettingsSheet(
            visible = uiState.activePanel == ReaderPanel.TYPOGRAPHY_SETTINGS,
            preferences = prefs,
            palette = palette,
            onUpdateFontSize = onUpdateFontSize,
            onUpdateLineHeight = onUpdateLineHeight,
            onUpdateHorizontalMargin = onUpdateHorizontalMargin,
            onUpdateParagraphSpacing = onUpdateParagraphSpacing,
            onUpdateTheme = onUpdateTheme,
            onUpdateFontFamily = onUpdateFontFamily,
            onUpdatePageTurnMode = onUpdatePageTurnMode,
            onPreviewReaderBrightness = { previewBrightness = it },
            onUpdateReaderBrightness = onUpdateReaderBrightness,
            onUpdateVolumeKeyPageTurn = onUpdateVolumeKeyPageTurn,
            onUpdateJustifiedAlignment = onUpdateJustifiedAlignment,
            onUpdateShowPaperTexture = onUpdateShowPaperTexture,
            onUpdateShowBottomProgressLine = onUpdateShowBottomProgressLine,
            onUpdateCleanerEnabled = onUpdateCleanerEnabled,
            onUpdateMergeBlankLines = onUpdateMergeBlankLines,
            onUpdateFixHardLineBreaks = onUpdateFixHardLineBreaks,
            onUpdateAddCjkSpacing = onUpdateAddCjkSpacing,
            onUpdateNormalizeParagraphIndent = onUpdateNormalizeParagraphIndent,
            onUpdateChineseConversionMode = onUpdateChineseConversionMode,
            onUpdateFocusLineMode = onUpdateFocusLineMode,
            onUpdateFocusLineSensitivity = onUpdateFocusLineSensitivity,
            onUpdateEinkMode = onUpdateEinkMode,
            onUpdateUseDynamicColor = onUpdateUseDynamicColor,
            onDismiss = onClosePanel
        )

        BookSearchSheet(
            visible = uiState.activePanel == ReaderPanel.SEARCH_SHEET,
            query = uiState.searchQuery,
            spoilerFreeMode = prefs.spoilerFreeMode,
            currentChapterNumber = uiState.currentChapterIndex + 1,
            isSearching = uiState.isSearching,
            hasExecutedSearch = uiState.hasExecutedSearch,
            results = uiState.searchResults,
            palette = palette,
            onQueryChange = onSearchQueryChange,
            onExecuteSearch = onExecuteSearch,
            onToggleSpoilerFree = onToggleSpoilerFreeMode,
            onSelectHit = onSelectSearchHit,
            onDismiss = onClosePanel
        )

        AnnotationsListSheet(
            visible = uiState.activePanel == ReaderPanel.ANNOTATIONS_SHEET,
            annotations = uiState.visibleAnnotations,
            chapters = uiState.chapters,
            spoilerFreeMode = prefs.spoilerFreeMode,
            palette = palette,
            onToggleSpoilerFree = onToggleSpoilerFreeMode,
            onJumpToAnnotation = onJumpToAnnotation,
            onEditAnnotation = onTapHighlight,
            onDeleteAnnotation = onDeleteAnnotation,
            onDismiss = onClosePanel
        )

        if (uiState.activePanel == ReaderPanel.AI_SHEET) {
            AiAssistantSheet(
                palette = palette,
                currentChapterIndex = uiState.currentChapterIndex,
                currentChapterTitle = uiState.currentChapterTitle,
                isLlmConfigured = prefs.isLlmConfigured,
                isGeneratingPlotSummary = uiState.isGeneratingPlotSummary,
                plotSummaryResult = uiState.plotSummaryResult,
                plotSummaryError = uiState.plotSummaryError,
                isGeneratingCharacterGraph = uiState.isGeneratingCharacterGraph,
                characterGraphResult = uiState.characterGraphResult,
                characterGraphError = uiState.characterGraphError,
                onGeneratePlotSummary = onGeneratePlotSummary,
                onGenerateCharacterGraph = onGenerateCharacterGraph,
                onDismiss = onClosePanel
            )
        }

        if (uiState.activePanel == ReaderPanel.TERM_EXPLANATION_SHEET) {
            TermExplanationSheet(
                palette = palette,
                termQuery = uiState.termQuery,
                isLlmConfigured = prefs.isLlmConfigured,
                isLoading = uiState.isExplainingTerm,
                result = uiState.termExplanationResult,
                error = uiState.termExplanationError,
                isSaved = uiState.isTermExplanationSaved,
                onSaveToNotes = onSaveTermExplanation,
                onRetry = onRetryExplainTerm,
                onJumpToReference = onJumpToTermReference,
                onDismiss = onClosePanel
            )
        }

        if (!prefs.hasSeenReaderGuide &&
            !uiState.isLoading &&
            !uiState.isFileMissing &&
            uiState.pages.isNotEmpty()
        ) {
            ReaderOnboardingOverlay(
                palette = palette,
                onDismiss = onMarkReaderGuideSeen
            )
        }

        if (showNoteDialogForSelection) {
            uiState.pendingSelection?.let { selection ->
                AddNoteForSelectionDialog(
                    selection = selection,
                    palette = palette,
                    onSaveHighlightWithNote = { colorHex, note ->
                        showNoteDialogForSelection = false
                        onSaveSelectionHighlight(colorHex, note)
                    },
                    onDismiss = { showNoteDialogForSelection = false }
                )
            }
        }

        uiState.editingAnnotation?.let { annotation ->
            EditAnnotationDialog(
                annotation = annotation,
                palette = palette,
                onSaveNote = { newNote -> onSaveEditedNote(annotation.id, newNote) },
                onDeleteAnnotation = { onDeleteAnnotation(annotation.id) },
                onDismiss = onDismissAnnotationEditor
            )
        }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 28.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = palette.surface,
                        contentColor = palette.primaryText,
                        actionColor = palette.accent,
                        shape = RoundedCornerShape(14.dp),
                        modifier = if (palette.isEink) {
                            Modifier.border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PaperGrainOverlay(isDark: Boolean) {
    val specks = remember {
        val list = ArrayList<Triple<Float, Float, Float>>(180)
        var seed = 1337L
        repeat(180) {
            seed = (seed * 1103515245L + 12345L) and 0x7fffffffL
            val fx = (seed % 1000L) / 1000f
            seed = (seed * 1103515245L + 12345L) and 0x7fffffffL
            val fy = (seed % 1000L) / 1000f
            seed = (seed * 1103515245L + 12345L) and 0x7fffffffL
            val r = 0.8f + (seed % 14L) / 10f
            list.add(Triple(fx, fy, r))
        }
        list
    }
    val grainColor = if (isDark) Color.White.copy(alpha = 0.024f) else Color(0xFF4A3D2C).copy(alpha = 0.028f)
    Canvas(modifier = Modifier.fillMaxSize()) {
        for ((fx, fy, radius) in specks) {
            drawCircle(
                color = grainColor,
                radius = radius,
                center = Offset(fx * size.width, fy * size.height)
            )
        }
    }
}

private data class PageLineLocation(
    val paragraphIndex: Int,
    val localLineIndex: Int,
    val startOffsetInPara: Int,
    val endOffsetInPara: Int,
    val lineTopInParent: Float,
    val lineBottomInParent: Float,
    val lineTopLocal: Float,
    val lineBottomLocal: Float
)

private val READER_HEADER_STRIP_HEIGHT_DP = 36.dp
private val READER_FOOTER_STRIP_HEIGHT_DP = 34.dp

@Composable
private fun ReaderPageTurner(
    uiState: ReaderUiState,
    palette: ReaderPalette,
    bodyTextStyle: TextStyle,
    showPaperTexture: Boolean,
    showBottomProgressLine: Boolean,
    horizontalMarginDp: Dp,
    paragraphSpacingDp: Dp,
    blankLineHeightDp: Dp,
    focusLineMode: Boolean,
    focusLineSensitivity: Float,
    pageTurnMode: PageTurnMode,
    volumeKeyPageTurn: Boolean,
    onUserScrollStateChanged: (Boolean) -> Unit,
    onPageSettled: (ReaderPageItem) -> Unit,
    onToggleMenu: () -> Unit,
    onTextRangeSelected: (chapterIndex: Int, startOffset: Int, endOffset: Int) -> Unit,
    onExpandSelectionToSentence: () -> Unit,
    onQuickHighlight: (Long) -> Unit,
    onOpenNoteDialog: () -> Unit,
    onExplainSelection: () -> Unit,
    onCopySelection: (String) -> Unit,
    onEraseSelectionHighlight: () -> Unit,
    onDismissPendingSelection: () -> Unit,
    onTapHighlight: (HighlightRange) -> Unit
) {
    val pages = uiState.pages
    if (pages.isEmpty()) return

    val coroutineScope = rememberCoroutineScope()
    val latestPages by rememberUpdatedState(pages)
    val latestMode by rememberUpdatedState(pageTurnMode)
    val latestOnPageSettled by rememberUpdatedState(onPageSettled)
    val latestOnScrollState by rememberUpdatedState(onUserScrollStateChanged)
    val bookTitle = uiState.book?.title.orEmpty()
    val imagesDir = remember(uiState.book?.id, uiState.book?.hasInlineImages) {
        val book = uiState.book
        if (book?.hasInlineImages == true) {
            java.io.File(book.filePath).parentFile?.let { java.io.File(it, "${book.id}.images") }
        } else null
    }
    val totalChapters = uiState.chapters.size.coerceAtLeast(1)
    val volumeInterceptor = LocalVolumeKeyInterceptor.current
    val canInterceptVolume = volumeKeyPageTurn &&
        uiState.activePanel == ReaderPanel.NONE &&
        uiState.pendingSelection == null &&
        uiState.editingAnnotation == null
    val canSwipePages = !focusLineMode &&
        uiState.activePanel == ReaderPanel.NONE &&
        uiState.pendingSelection == null &&
        uiState.editingAnnotation == null
    val canUseFocusDial = focusLineMode &&
        !uiState.isMenuVisible &&
        uiState.activePanel == ReaderPanel.NONE &&
        uiState.pendingSelection == null &&
        uiState.editingAnnotation == null

    var focusedLineIndex by remember { mutableIntStateOf(0) }
    var pendingFocusLastLine by remember { mutableStateOf(false) }
    var activePageLineCount by remember { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current
    val dialTracker = remember { FocusDialTracker(focusLineSensitivity) }
    dialTracker.setSensitivity(focusLineSensitivity)
    val latestActiveLineCount by rememberUpdatedState(activePageLineCount)
    val latestFocusedLine by rememberUpdatedState(focusedLineIndex)

    fun applyCircularSteps(
        steps: Int,
        currentPage: Int,
        totalPages: Int,
        goToPage: (Int) -> Unit
    ) {
        val lineCount = latestActiveLineCount
        if (lineCount <= 0) {
            // Pure image or blank page: turn page directly on any circular step.
            if (steps > 0 && currentPage + 1 < totalPages) {
                pendingFocusLastLine = false
                focusedLineIndex = 0
                goToPage(currentPage + 1)
            } else if (steps < 0 && currentPage > 0) {
                pendingFocusLastLine = true
                goToPage(currentPage - 1)
            }
            return
        }

        val current = latestFocusedLine.coerceIn(0, lineCount - 1)
        val target = current + steps
        when {
            target < 0 -> {
                if (currentPage > 0) {
                    pendingFocusLastLine = true
                    goToPage(currentPage - 1)
                } else {
                    focusedLineIndex = 0
                }
            }
            target >= lineCount -> {
                if (currentPage + 1 < totalPages) {
                    pendingFocusLastLine = false
                    focusedLineIndex = 0
                    goToPage(currentPage + 1)
                } else {
                    focusedLineIndex = lineCount - 1
                }
            }
            else -> {
                focusedLineIndex = target
            }
        }
    }

    val minDragSegmentPx = with(LocalDensity.current) { 10.dp.toPx() }

    @Composable
    fun Modifier.focusCircularGesture(
        getCurrentPage: () -> Int,
        goToPage: (Int) -> Unit
    ): Modifier {
        val latestGetCurrentPage by rememberUpdatedState(getCurrentPage)
        val latestGoToPage by rememberUpdatedState(goToPage)
        return this.pointerInput(canUseFocusDial, focusLineSensitivity, minDragSegmentPx) {
            if (!canUseFocusDial) return@pointerInput
            var accDx = 0f
            var accDy = 0f
            detectDragGestures(
                onDragStart = {
                    dialTracker.reset()
                    accDx = 0f
                    accDy = 0f
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    accDx += dragAmount.x
                    accDy += dragAmount.y
                    if (accDx * accDx + accDy * accDy < minDragSegmentPx * minDragSegmentPx) {
                        return@detectDragGestures
                    }
                    val steps = dialTracker.onDragDelta(accDx, accDy, minSegmentPx = minDragSegmentPx)
                    accDx = 0f
                    accDy = 0f
                    if (steps != 0) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        applyCircularSteps(
                            steps = steps,
                            currentPage = latestGetCurrentPage(),
                            totalPages = latestPages.size,
                            goToPage = latestGoToPage
                        )
                    }
                },
                onDragEnd = { dialTracker.reset() },
                onDragCancel = { dialTracker.reset() }
            )
        }
    }

    if (pageTurnMode == PageTurnMode.SLIDE) {
        val pagerState = rememberPagerState(
            initialPage = uiState.targetPagerIndex.coerceIn(0, pages.lastIndex),
            pageCount = { latestPages.size }
        )
        var lastSyncedGen by remember { mutableLongStateOf(uiState.windowGeneration) }
        var pendingGenSync by remember { mutableStateOf(false) }

        if (lastSyncedGen != uiState.windowGeneration) {
            lastSyncedGen = uiState.windowGeneration
            pendingGenSync = true
        }

        val latestTargetPagerIndex by rememberUpdatedState(uiState.targetPagerIndex)
        LaunchedEffect(lastSyncedGen) {
            val target = latestTargetPagerIndex.coerceIn(0, (latestPages.size - 1).coerceAtLeast(0))
            if (pagerState.currentPage != target) {
                pagerState.scrollToPage(target)
            }
            pendingGenSync = false
        }

        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.isScrollInProgress }
                .distinctUntilChanged()
                .collect { scrolling ->
                    latestOnScrollState(scrolling)
                }
        }

        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage to pagerState.isScrollInProgress }
                .collect { (settled, scrolling) ->
                    if (!scrolling && !pendingGenSync) {
                        latestPages.getOrNull(settled)?.let { latestOnPageSettled(it) }
                    }
                }
        }

        DisposableEffect(volumeInterceptor, canInterceptVolume) {
            if (volumeInterceptor != null && canInterceptVolume) {
                volumeInterceptor.handler = { keyCode ->
                    when (keyCode) {
                        KeyEvent.KEYCODE_VOLUME_UP -> {
                            val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                            if (prev != pagerState.currentPage) {
                                coroutineScope.launch {
                                    if (palette.isEink || pageTurnMode == PageTurnMode.NONE) {
                                        pagerState.scrollToPage(prev)
                                    } else {
                                        pagerState.animateScrollToPage(prev)
                                    }
                                }
                            }
                            true
                        }
                        KeyEvent.KEYCODE_VOLUME_DOWN -> {
                            val next = (pagerState.currentPage + 1).coerceAtMost((latestPages.size - 1).coerceAtLeast(0))
                            if (next != pagerState.currentPage) {
                                coroutineScope.launch {
                                    if (palette.isEink || pageTurnMode == PageTurnMode.NONE) {
                                        pagerState.scrollToPage(next)
                                    } else {
                                        pagerState.animateScrollToPage(next)
                                    }
                                }
                            }
                            true
                        }
                        else -> false
                    }
                }
            } else if (volumeInterceptor != null) {
                volumeInterceptor.handler = null
            }
            onDispose {
                if (volumeInterceptor != null) {
                    volumeInterceptor.handler = null
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusCircularGesture(
                    getCurrentPage = { pagerState.currentPage },
                    goToPage = { target ->
                        val clamped = target.coerceIn(0, (latestPages.size - 1).coerceAtLeast(0))
                        if (clamped != pagerState.currentPage) {
                            coroutineScope.launch {
                                pagerState.scrollToPage(clamped)
                            }
                        }
                    }
                )
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                userScrollEnabled = canSwipePages,
                key = { idx -> pages.getOrNull(idx)?.stableKey ?: idx },
                modifier = Modifier.fillMaxSize()
            ) { idx ->
                val item = pages.getOrNull(idx) ?: return@HorizontalPager
                val isActive = idx == pagerState.currentPage
                ReaderPageCanvas(
                    pageItem = item,
                    bookTitle = bookTitle,
                    imagesDir = imagesDir,
                    totalChapters = totalChapters,
                    pageIndexInPager = idx,
                    totalPagerCount = pages.size,
                    palette = palette,
                    bodyTextStyle = bodyTextStyle,
                    showPaperTexture = showPaperTexture,
                    showBottomProgressLine = showBottomProgressLine,
                    horizontalMarginDp = horizontalMarginDp,
                    paragraphSpacingDp = paragraphSpacingDp,
                    blankLineHeightDp = blankLineHeightDp,
                    focusLineMode = focusLineMode,
                    isActivePage = isActive,
                    focusedLineIndex = if (isActive) focusedLineIndex else 0,
                    onActiveLineCountChanged = { count ->
                        activePageLineCount = count
                        if (pendingFocusLastLine) {
                            focusedLineIndex = (count - 1).coerceAtLeast(0)
                            pendingFocusLastLine = false
                        }
                    },
                    chapterHighlights = uiState.highlightsByChapter[item.chapterIndex].orEmpty(),
                    pendingSelection = if (isActive) {
                        uiState.pendingSelection?.takeIf { it.chapterIndex == item.chapterIndex }
                    } else null,
                    onToggleMenu = onToggleMenu,
                    onAnimateToPage = { target ->
                        val clamped = target.coerceIn(0, (latestPages.size - 1).coerceAtLeast(0))
                        if (clamped != pagerState.currentPage) {
                            if (clamped > pagerState.currentPage) {
                                pendingFocusLastLine = false
                                focusedLineIndex = 0
                            } else {
                                pendingFocusLastLine = true
                            }
                            coroutineScope.launch {
                                if (palette.isEink || pageTurnMode == PageTurnMode.NONE) {
                                    pagerState.scrollToPage(clamped)
                                } else {
                                    pagerState.animateScrollToPage(clamped)
                                }
                            }
                        }
                    },
                    onTextRangeSelected = onTextRangeSelected,
                    onExpandSelectionToSentence = onExpandSelectionToSentence,
                    onQuickHighlight = onQuickHighlight,
                    onOpenNoteDialog = onOpenNoteDialog,
                    onExplainSelection = onExplainSelection,
                    onCopySelection = onCopySelection,
                    onEraseSelectionHighlight = onEraseSelectionHighlight,
                    onDismissPendingSelection = onDismissPendingSelection,
                    onTapHighlight = onTapHighlight
                )
            }
        }
        return
    }

    var containerWidthPx by remember { mutableFloatStateOf(1f) }
    val animOffsetPx = remember { Animatable(0f) }
    var manualDragOffsetState by remember { mutableFloatStateOf(0f) }
    var controllerStateTick by remember { mutableLongStateOf(0L) }
    @Suppress("UNUSED_VARIABLE")
    val readTick = controllerStateTick

    val controller = remember {
        CoverPageTurnController(
            initialIndex = uiState.targetPagerIndex.coerceIn(0, pages.lastIndex),
            initialGeneration = uiState.windowGeneration,
            scope = coroutineScope,
            snapOffset = { target -> animOffsetPx.snapTo(target) },
            animateOffsetTo = { target, durationMillis ->
                animOffsetPx.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing)
                )
            },
            onScrollStateChanged = { scrolling -> latestOnScrollState(scrolling) },
            onSettlePage = { settledIndex ->
                latestPages.getOrNull(settledIndex)?.let { latestOnPageSettled(it) }
            },
            onStateChanged = { controllerStateTick++ },
            onDragOffsetChanged = { manualDragOffsetState = it }
        )
    }

    // Synchronous generation sync prevents 1-frame stale chapter flashes on window rebuilds.
    controller.syncWindowGeneration(
        generation = uiState.windowGeneration,
        targetPagerIndex = uiState.targetPagerIndex,
        pageCount = pages.size
    )

    LaunchedEffect(pageTurnMode) {
        controller.onModeChanged(pageTurnMode, latestPages.size)
    }

    LaunchedEffect(canSwipePages) {
        if (!canSwipePages && controller.isDragging) {
            controller.onDragCancel(latestMode, latestPages.size)
        }
    }

    val safeIndex = controller.safeIndex(pages.size)

    fun turnToPage(targetIdx: Int) {
        controller.turnToPage(
            targetIdx = targetIdx,
            mode = latestMode,
            widthPx = containerWidthPx,
            pageCount = latestPages.size
        )
    }

    DisposableEffect(volumeInterceptor, canInterceptVolume, safeIndex, pages.size, pageTurnMode) {
        if (volumeInterceptor != null && canInterceptVolume) {
            volumeInterceptor.handler = { keyCode ->
                when (keyCode) {
                    KeyEvent.KEYCODE_VOLUME_UP -> {
                        turnToPage(controller.safeIndex(latestPages.size) - 1)
                        true
                    }
                    KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        turnToPage(controller.safeIndex(latestPages.size) + 1)
                        true
                    }
                    else -> false
                }
            }
        } else if (volumeInterceptor != null) {
            volumeInterceptor.handler = null
        }
        onDispose {
            if (volumeInterceptor != null) {
                volumeInterceptor.handler = null
            }
        }
    }

    @Composable
    fun RenderFullPage(idx: Int, active: Boolean) {
        val item = pages[idx]
        key(item.stableKey) {
            ReaderPageCanvas(
                pageItem = item,
                bookTitle = bookTitle,
                imagesDir = imagesDir,
                totalChapters = totalChapters,
                pageIndexInPager = idx,
                totalPagerCount = pages.size,
                palette = palette,
                bodyTextStyle = bodyTextStyle,
                showPaperTexture = showPaperTexture,
                showBottomProgressLine = showBottomProgressLine,
                horizontalMarginDp = horizontalMarginDp,
                paragraphSpacingDp = paragraphSpacingDp,
                blankLineHeightDp = blankLineHeightDp,
                focusLineMode = focusLineMode,
                isActivePage = active,
                focusedLineIndex = if (active) focusedLineIndex else 0,
                onActiveLineCountChanged = { count ->
                    activePageLineCount = count
                    if (pendingFocusLastLine) {
                        focusedLineIndex = (count - 1).coerceAtLeast(0)
                        pendingFocusLastLine = false
                    }
                },
                chapterHighlights = uiState.highlightsByChapter[item.chapterIndex].orEmpty(),
                pendingSelection = if (active) {
                    uiState.pendingSelection?.takeIf { it.chapterIndex == item.chapterIndex }
                } else null,
                onToggleMenu = onToggleMenu,
                onAnimateToPage = { target ->
                    if (target > safeIndex) {
                        pendingFocusLastLine = false
                        focusedLineIndex = 0
                    } else if (target < safeIndex) {
                        pendingFocusLastLine = true
                    }
                    turnToPage(target)
                },
                onTextRangeSelected = onTextRangeSelected,
                onExpandSelectionToSentence = onExpandSelectionToSentence,
                onQuickHighlight = onQuickHighlight,
                onOpenNoteDialog = onOpenNoteDialog,
                onExplainSelection = onExplainSelection,
                onCopySelection = onCopySelection,
                onEraseSelectionHighlight = onEraseSelectionHighlight,
                onDismissPendingSelection = onDismissPendingSelection,
                onTapHighlight = onTapHighlight
            )
        }
    }

    // Continuous horizontal offset reader; only invoked inside derivedStateOf (for discrete
    // direction transitions) and inside graphicsLayer/drawWithContent (layer/draw phase),
    // keeping per-frame offset updates out of Composition.
    val readContinuousOffsetPx: () -> Float = {
        @Suppress("UNUSED_VARIABLE")
        val tick = controllerStateTick
        if (controller.isDragging) manualDragOffsetState else animOffsetPx.value
    }
    val coverDirection by remember {
        derivedStateOf { resolveCoverTurnDirection(readContinuousOffsetPx()) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .focusCircularGesture(
                getCurrentPage = { safeIndex },
                goToPage = { target -> turnToPage(target) }
            )
            .pointerInput(pageTurnMode, canSwipePages) {
                if (!canSwipePages) return@pointerInput
                val velocityTracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                        controller.onDragStart(
                            currentAnimOffsetPx = animOffsetPx.value,
                            widthPx = containerWidthPx,
                            pageCount = latestPages.size
                        )
                    },
                    onDragCancel = {
                        controller.onDragCancel(
                            mode = latestMode,
                            pageCount = latestPages.size
                        )
                    },
                    onDragEnd = {
                        val vx = velocityTracker.calculateVelocity().x
                        controller.onDragEnd(
                            mode = latestMode,
                            widthPx = containerWidthPx,
                            velocityX = vx,
                            pageCount = latestPages.size
                        )
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        controller.onHorizontalDrag(
                            dragAmount = dragAmount,
                            mode = latestMode,
                            widthPx = containerWidthPx,
                            pageCount = latestPages.size
                        )
                    }
                )
            }
    ) {
        when (pageTurnMode) {
            PageTurnMode.NONE -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    RenderFullPage(safeIndex, active = true)
                }
            }

            PageTurnMode.COVER -> {
                val slots = resolveCoverPageSlots(
                    direction = coverDirection,
                    safeIndex = safeIndex,
                    pageCount = pages.size
                )

                if (slots.underIndex != null) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        RenderFullPage(slots.underIndex, active = false)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = computeCoverOverTranslationX(
                                direction = slots.direction,
                                offsetPx = readContinuousOffsetPx(),
                                containerWidthPx = size.width
                            )
                        }
                        .drawWithContent {
                            drawContent()
                            val tx = computeCoverOverTranslationX(
                                direction = slots.direction,
                                offsetPx = readContinuousOffsetPx(),
                                containerWidthPx = size.width
                            )
                            if (slots.underIndex != null && tx > 0.5f && tx < size.width - 0.5f) {
                                if (palette.isEink) {
                                    drawLine(
                                        color = Color.Black,
                                        start = Offset(0f, 0f),
                                        end = Offset(0f, size.height),
                                        strokeWidth = 1.5.dp.toPx()
                                    )
                                } else {
                                    val shadowW = 16.dp.toPx()
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)),
                                            startX = -shadowW,
                                            endX = 0f
                                        ),
                                        topLeft = Offset(-shadowW, 0f),
                                        size = Size(shadowW, size.height)
                                    )
                                }
                            }
                        }
                ) {
                    RenderFullPage(slots.overIndex, active = slots.underIndex == null)
                }
            }

            PageTurnMode.SLIDE -> Unit
        }
    }
}

@Composable
private fun ReaderPageCanvas(
    pageItem: ReaderPageItem,
    bookTitle: String,
    imagesDir: java.io.File?,
    totalChapters: Int,
    pageIndexInPager: Int,
    totalPagerCount: Int,
    palette: ReaderPalette,
    bodyTextStyle: TextStyle,
    showPaperTexture: Boolean,
    showBottomProgressLine: Boolean,
    horizontalMarginDp: Dp,
    paragraphSpacingDp: Dp,
    blankLineHeightDp: Dp,
    focusLineMode: Boolean,
    isActivePage: Boolean,
    focusedLineIndex: Int,
    onActiveLineCountChanged: (Int) -> Unit,
    chapterHighlights: List<DisplayHighlight>,
    pendingSelection: TextSelectionState?,
    onToggleMenu: () -> Unit,
    onAnimateToPage: (Int) -> Unit,
    onTextRangeSelected: (chapterIndex: Int, startOffset: Int, endOffset: Int) -> Unit,
    onExpandSelectionToSentence: () -> Unit,
    onQuickHighlight: (Long) -> Unit,
    onOpenNoteDialog: () -> Unit,
    onExplainSelection: () -> Unit,
    onCopySelection: (String) -> Unit,
    onEraseSelectionHighlight: () -> Unit,
    onDismissPendingSelection: () -> Unit,
    onTapHighlight: (HighlightRange) -> Unit
) {
    val paragraphs = remember(pageItem.stableKey) {
        ComposeTextMeasureCallback.splitPageParagraphs(pageItem.slice.text)
    }

    // Image block height must come from the exact same formula the paginator used, evaluated
    // against the real laid-out column width. Using a runtime-measured body height here (0 on the
    // first pass) made painted content overflow the page.
    val canvasDensity = LocalDensity.current
    var columnWidthPx by remember { mutableIntStateOf(0) }
    var columnHeightPx by remember { mutableIntStateOf(0) }
    fun imageBlockHeight(imageAspectRatio: Float?): Dp = with(canvasDensity) {
        ComposeTextMeasureCallback.imageBlockHeightPx(
            ratio = imageAspectRatio,
            contentWidth = columnWidthPx,
            maxHeight = columnHeightPx.toFloat(),
            fallbackRatio = ComposeTextMeasureCallback.DEFAULT_IMAGE_ASPECT_RATIO
        ).toDp()
    }
    val paragraphLayouts = remember(pageItem.stableKey) { mutableStateMapOf<Int, TextLayoutResult>() }
    val paragraphTopOffsets = remember(pageItem.stableKey) { mutableStateMapOf<Int, Float>() }
    var liveDragSelection by remember(pageItem.stableKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var dragOriginChapterOffset by remember(pageItem.stableKey) { mutableIntStateOf(-1) }
    var bodyHeightPx by remember { mutableIntStateOf(0) }
    var rootWindowPos by remember { mutableStateOf(Offset.Zero) }
    var textWindowPos by remember { mutableStateOf(Offset.Zero) }

    // Lift the focus stepper up so it floats over the footer band only. The footer strip is
    // READER_FOOTER_STRIP_HEIGHT_DP tall and carries no body text, so nudging the pill up by that
    // amount (minus a small margin) keeps it visually attached to the page without ever covering
    // the last rendered line of the page.
    val stepperOverlapPx = with(LocalDensity.current) {
        (READER_FOOTER_STRIP_HEIGHT_DP / 2).toPx().roundToInt()
    }

    val latestPageIndex by rememberUpdatedState(pageIndexInPager)
    val latestTotalPagerCount by rememberUpdatedState(totalPagerCount)
    val latestHighlights by rememberUpdatedState(chapterHighlights)
    val latestOnTapHighlight by rememberUpdatedState(onTapHighlight)
    val latestOnTextRangeSelected by rememberUpdatedState(onTextRangeSelected)
    val latestPendingSelection by rememberUpdatedState(pendingSelection)
    val latestOnDismissSelection by rememberUpdatedState(onDismissPendingSelection)

    fun resolveChapterOffsetAt(canvasPos: Offset, strictHitBox: Boolean = false): Int? {
        val nonBlankIndices = paragraphs.indices.filter { !paragraphs[it].isBlankLine && paragraphLayouts[it] != null }
        if (nonBlankIndices.isEmpty()) return null

        val contentOrigin = textWindowPos - rootWindowPos
        val pos = Offset(
            x = canvasPos.x - contentOrigin.x,
            y = canvasPos.y - contentOrigin.y
        )

        var targetIdx = -1
        var bestDist = Float.MAX_VALUE
        for (idx in nonBlankIndices) {
            val layout = paragraphLayouts[idx] ?: continue
            val top = paragraphTopOffsets[idx] ?: 0f
            val bottom = top + layout.size.height
            if (pos.y in top..bottom) {
                targetIdx = idx
                break
            }
            if (!strictHitBox) {
                val dist = if (pos.y < top) top - pos.y else pos.y - bottom
                if (dist < bestDist) {
                    bestDist = dist
                    targetIdx = idx
                }
            }
        }
        if (targetIdx < 0) return null

        val para = paragraphs[targetIdx]
        val layout = paragraphLayouts[targetIdx] ?: return null
        val top = paragraphTopOffsets[targetIdx] ?: 0f
        val localY = (pos.y - top).coerceIn(0f, layout.size.height.toFloat().coerceAtLeast(1f))
        if (strictHitBox) {
            val line = layout.getLineForVerticalPosition(localY)
            if (pos.x < layout.getLineLeft(line) - 12f || pos.x > layout.getLineRight(line) + 12f) {
                return null
            }
        }
        val localPos = Offset(
            x = pos.x.coerceIn(0f, layout.size.width.toFloat().coerceAtLeast(1f)),
            y = localY
        )
        val localOffset = layout.getOffsetForPosition(localPos).coerceIn(0, para.visibleText.length)
        return pageItem.slice.startCharOffset + para.startOffsetInSlice + para.visibleToRawOffset(localOffset)
    }

    // Build focus-mode line metrics only when focusLineMode is enabled; derivedStateOf tracks
    // SnapshotStateMap reads directly without allocating toMap() copies or subscribing when disabled.
    val pageLines by remember(focusLineMode, pageItem.stableKey, paragraphs) {
        derivedStateOf {
            if (!focusLineMode) {
                emptyList()
            } else {
                val list = ArrayList<PageLineLocation>()
                paragraphs.forEachIndexed { paraIdx, para ->
                    if (!para.isBlankLine) {
                        val layout = paragraphLayouts[paraIdx]
                        val paraTop = paragraphTopOffsets[paraIdx] ?: 0f
                        if (layout != null) {
                            for (lineIdx in 0 until layout.lineCount) {
                                val localTop = layout.getLineTop(lineIdx)
                                val localBottom = layout.getLineBottom(lineIdx)
                                list += PageLineLocation(
                                    paragraphIndex = paraIdx,
                                    localLineIndex = lineIdx,
                                    startOffsetInPara = layout.getLineStart(lineIdx),
                                    endOffsetInPara = layout.getLineEnd(lineIdx, visibleEnd = true),
                                    lineTopInParent = paraTop + localTop,
                                    lineBottomInParent = paraTop + localBottom,
                                    lineTopLocal = localTop,
                                    lineBottomLocal = localBottom
                                )
                            }
                        }
                    }
                }
                list
            }
        }
    }

    val safeFocusedLineIdx = if (focusLineMode) {
        focusedLineIndex.coerceIn(0, (pageLines.size - 1).coerceAtLeast(0))
    } else {
        0
    }
    val activeFocusRef = if (focusLineMode) pageLines.getOrNull(safeFocusedLineIdx) else null
    val latestOnActiveLineCountChanged by rememberUpdatedState(onActiveLineCountChanged)
    LaunchedEffect(isActivePage, pageLines.size, pageItem.stableKey) {
        if (isActivePage) {
            latestOnActiveLineCountChanged(pageLines.size)
        }
    }

    val selectionHighlightSpan = liveDragSelection
        ?: pendingSelection?.let { it.startOffset to it.endOffset }

    // Compute selection toolbar Y bounds only when a pending selection exists; avoids reading
    // paragraphLayouts/paragraphTopOffsets or allocating toMap() during normal reading.
    val selectionBoundsY by remember(pendingSelection, pageItem.stableKey, paragraphs, pageItem.slice.startCharOffset) {
        derivedStateOf {
            val sel = pendingSelection ?: return@derivedStateOf null
            var minTop = Float.MAX_VALUE
            var maxBottom = 0f
            paragraphs.forEachIndexed { idx, para ->
                if (para.isBlankLine) return@forEachIndexed
                val paraStart = pageItem.slice.startCharOffset + para.startOffsetInSlice
                val paraEnd = paraStart + para.text.length
                if (sel.endOffset <= paraStart || sel.startOffset >= paraEnd) return@forEachIndexed
                val layout = paragraphLayouts[idx] ?: return@forEachIndexed
                val paraTop = paragraphTopOffsets[idx] ?: 0f
                val localStart = (sel.startOffset - paraStart).coerceIn(0, (para.text.length - 1).coerceAtLeast(0))
                val localEnd = (sel.endOffset - paraStart - 1).coerceIn(localStart, (para.text.length - 1).coerceAtLeast(0))
                val startLine = layout.getLineForOffset(localStart)
                val endLine = layout.getLineForOffset(localEnd)
                minTop = minOf(minTop, paraTop + layout.getLineTop(startLine))
                maxBottom = maxOf(maxBottom, paraTop + layout.getLineBottom(endLine))
            }
            if (minTop < Float.MAX_VALUE) minTop to maxBottom else null
        }
    }

    val hasOverlapWithExisting = remember(pendingSelection, chapterHighlights) {
        val sel = pendingSelection ?: return@remember false
        chapterHighlights.any {
            it.annotation.coordSpace == com.inktrail.reader.domain.model.TextCoordSpace.SOURCE_TEXT &&
                it.displayEndOffset > sel.startOffset &&
                sel.endOffset > it.displayStartOffset
        }
    }

    val pageChapterRatio = (pageItem.pageInChapter + 1).toFloat() /
        pageItem.totalPagesInChapter.coerceAtLeast(1).toFloat()
    val pageOverallFraction = ((pageItem.chapterIndex + pageChapterRatio) / totalChapters.toFloat())
        .coerceIn(0f, 1f)
    val pageOverallPercent = (pageOverallFraction * 100f).toInt()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .onGloballyPositioned { rootWindowPos = it.positionInWindow() }
            .pointerInput(pageItem.stableKey) {
                detectTapGestures { offset ->
                    if (latestPendingSelection != null) {
                        latestOnDismissSelection()
                        return@detectTapGestures
                    }

                    val tappedChapterOffset = resolveChapterOffsetAt(offset, strictHitBox = true)
                    val hitHighlight = if (tappedChapterOffset != null) {
                        latestHighlights.firstOrNull {
                            tappedChapterOffset in it.displayStartOffset until it.displayEndOffset
                        }
                    } else null

                    if (hitHighlight != null) {
                        latestOnTapHighlight(hitHighlight.annotation)
                        return@detectTapGestures
                    }

                    val width = size.width.toFloat().coerceAtLeast(1f)
                    when {
                        offset.x < width * 0.28f -> {
                            val prev = latestPageIndex - 1
                            if (prev >= 0) onAnimateToPage(prev)
                        }
                        offset.x > width * 0.72f -> {
                            val next = latestPageIndex + 1
                            if (next < latestTotalPagerCount) onAnimateToPage(next)
                        }
                        else -> onToggleMenu()
                    }
                }
            }
            .pointerInput(pageItem.stableKey) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { startPos ->
                        val chapterOffset = resolveChapterOffsetAt(startPos)
                        if (chapterOffset != null && pageItem.slice.text.isNotEmpty()) {
                            dragOriginChapterOffset = chapterOffset
                            val sliceOffset = (chapterOffset - pageItem.slice.startCharOffset)
                                .coerceIn(0, (pageItem.slice.text.length - 1).coerceAtLeast(0))
                            val (clauseStart, clauseEnd) = ReaderViewModel.findClauseBounds(
                                text = pageItem.slice.text,
                                anchorOffset = sliceOffset
                            )
                            liveDragSelection = (pageItem.slice.startCharOffset + clauseStart) to
                                (pageItem.slice.startCharOffset + clauseEnd)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val origin = dragOriginChapterOffset
                        if (origin >= 0) {
                            val currentOffset = resolveChapterOffsetAt(change.position)
                            if (currentOffset != null) {
                                val start = minOf(origin, currentOffset)
                                val end = maxOf(origin, currentOffset)
                                    .coerceAtLeast(start + 1)
                                    .coerceAtMost(pageItem.slice.endCharOffset)
                                liveDragSelection = start to end
                            }
                        }
                    },
                    onDragEnd = {
                        val finalized = liveDragSelection
                        liveDragSelection = null
                        dragOriginChapterOffset = -1
                        if (finalized != null && finalized.first < finalized.second) {
                            latestOnTextRangeSelected(
                                pageItem.chapterIndex,
                                finalized.first,
                                finalized.second
                            )
                        }
                    },
                    onDragCancel = {
                        liveDragSelection = null
                        dragOriginChapterOffset = -1
                    }
                )
            }
    ) {
        if (showPaperTexture) {
            PaperGrainOverlay(isDark = palette.theme.isDark)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .navigationBarsPadding()
        ) {
            ReaderHeaderStrip(
                chapterTitle = pageItem.chapterTitle,
                bookTitle = bookTitle,
                palette = palette,
                horizontalMarginDp = horizontalMarginDp
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = horizontalMarginDp, vertical = 4.dp)
                    .onGloballyPositioned { coords ->
                        bodyHeightPx = coords.size.height
                        textWindowPos = coords.positionInWindow()
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { size ->
                            columnWidthPx = size.width
                            columnHeightPx = size.height
                        }
                ) {
                    val isStandaloneImagePage = paragraphs.size == 1 && paragraphs[0].isImage
                    Column(
                        modifier = Modifier.fillMaxSize().clipToBounds(),
                        verticalArrangement = if (isStandaloneImagePage) Arrangement.Center else Arrangement.Top
                    ) {
                        paragraphs.forEachIndexed { idx, para ->
                        if (para.isBlankLine) {
                            Spacer(modifier = Modifier.height(blankLineHeightDp))
                        } else if (para.isImage) {
                            // Height must match ComposeTextMeasureCallback.planImageBlock exactly,
                            // otherwise pagination and painting disagree and the tail of the page
                            // is pushed off-screen. Both sides derive it from the column width,
                            // never from a runtime-measured body height (which is 0 on first pass).
                            InlineImageBlock(
                                fileName = para.imageFileName,
                                imagesDir = imagesDir,
                                palette = palette,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(imageBlockHeight(para.imageAspectRatio))
                                    .onGloballyPositioned { coords ->
                                        paragraphTopOffsets[idx] = coords.positionInParent().y
                                    }
                            )
                            if (idx < paragraphs.lastIndex) {
                                Spacer(modifier = Modifier.height(paragraphSpacingDp))
                            }
                        } else {
                            val focusRef = if (focusLineMode && activeFocusRef?.paragraphIndex == idx) {
                                activeFocusRef
                            } else null
                            val paraChapterStart = pageItem.slice.startCharOffset + para.startOffsetInSlice
                            val annotatedText = remember(
                                para.text,
                                paraChapterStart,
                                focusLineMode,
                                focusRef,
                                chapterHighlights,
                                selectionHighlightSpan,
                                palette
                            ) {
                                buildParagraphAnnotatedString(
                                    raw = para.text,
                                    paraChapterStart = paraChapterStart,
                                    chapterHighlights = chapterHighlights,
                                    selectionSpan = selectionHighlightSpan,
                                    focusLineMode = focusLineMode,
                                    activeRef = focusRef,
                                    palette = palette
                                )
                            }

                            Text(
                                text = annotatedText,
                                style = bodyTextStyle,
                                onTextLayout = { layout -> paragraphLayouts[idx] = layout },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { coords ->
                                        val topY = coords.positionInParent().y
                                        if (paragraphTopOffsets[idx] != topY) {
                                            paragraphTopOffsets[idx] = topY
                                        }
                                    }
                                    .drawBehind {
                                        if (focusRef != null) {
                                            val padX = 6.dp.toPx()
                                            val top = focusRef.lineTopLocal
                                            val height = (focusRef.lineBottomLocal - top).coerceAtLeast(1f)
                                            // Clip to the paragraph's own bounds so the highlight can never
                                            // bleed past the last line of the page or into neighbouring strips.
                                            clipRect(
                                                left = -padX,
                                                top = 0f,
                                                right = size.width + padX,
                                                bottom = size.height
                                            ) {
                                                drawRoundRect(
                                                    color = palette.focusLineBackground,
                                                    topLeft = Offset(-padX, top),
                                                    size = Size(size.width + padX * 2f, height),
                                                    cornerRadius = CornerRadius(6.dp.toPx())
                                                )
                                            }
                                        }
                                    }
                            )
                            if (idx < paragraphs.lastIndex) {
                                Spacer(modifier = Modifier.height(paragraphSpacingDp))
                            }
                        }
                    }
                    }
                }

                // Non-blocking floating selection action capsule
                val sel = pendingSelection
                val boundsY = selectionBoundsY
                if (sel != null && boundsY != null && bodyHeightPx > 0) {
                    val density = LocalDensity.current
                    val barHeightPx = with(density) { 86.dp.toPx() }
                    val gapPx = with(density) { 10.dp.toPx() }
                    val (selTop, selBottom) = boundsY
                    val targetY = if (selTop > barHeightPx + gapPx) {
                        (selTop - barHeightPx - gapPx).roundToInt()
                    } else {
                        (selBottom + gapPx).roundToInt().coerceAtMost((bodyHeightPx - barHeightPx.roundToInt()).coerceAtLeast(0))
                    }

                    FloatingSelectionToolbar(
                        hasOverlapWithExisting = hasOverlapWithExisting,
                        palette = palette,
                        onQuickHighlight = onQuickHighlight,
                        onExpandToSentence = onExpandSelectionToSentence,
                        onOpenNoteDialog = onOpenNoteDialog,
                        onExplainSelection = onExplainSelection,
                        onCopy = { onCopySelection(sel.selectedText) },
                        onErase = onEraseSelectionHighlight,
                        onDismiss = onDismissPendingSelection,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset { IntOffset(0, targetY) }
                    )
                }

            }

            // Footer band sits outside the paginated body Box so it can never cover the last line.
            Box(modifier = Modifier.fillMaxWidth()) {
                ReaderFooterStrip(
                    pageInChapter = pageItem.pageInChapter + 1,
                    totalPagesInChapter = pageItem.totalPagesInChapter,
                    chapterIndex = pageItem.chapterIndex + 1,
                    totalChapters = totalChapters,
                    overallProgressPercent = pageOverallPercent,
                    overallProgressFraction = pageOverallFraction,
                    showBottomProgressLine = showBottomProgressLine,
                    palette = palette,
                    horizontalMarginDp = horizontalMarginDp
                )
            }
        }
    }
}

// Avoid decoding a whole spread of large illustrations concurrently on fast page turns.
private val imageDecodeDispatcher = Dispatchers.IO.limitedParallelism(2)

@Composable
private fun InlineImageBlock(
    fileName: String?,
    imagesDir: java.io.File?,
    palette: ReaderPalette,
    modifier: Modifier = Modifier
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var bitmap by remember(fileName, imagesDir, size) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(fileName, imagesDir, size) {
        val target = size
        if (fileName == null || imagesDir == null || target.width <= 0 || target.height <= 0) return@LaunchedEffect
        bitmap = withContext(imageDecodeDispatcher) {
            val path = java.io.File(imagesDir, fileName).absolutePath
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, options)
            if (options.outWidth <= 0 || options.outHeight <= 0) return@withContext null
            options.inSampleSize = inlineImageSampleSize(
                options.outWidth, options.outHeight, target.width, target.height
            )
            options.inJustDecodeBounds = false
            BitmapFactory.decodeFile(path, options)
        }
    }

    Box(
        modifier = modifier.onSizeChanged { size = it },
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = "[插图]",
                style = MaterialTheme.typography.labelSmall,
                color = palette.secondaryText
            )
        }
    }
}

@Composable
private fun FloatingSelectionToolbar(
    hasOverlapWithExisting: Boolean,
    palette: ReaderPalette,
    onQuickHighlight: (Long) -> Unit,
    onExpandToSentence: () -> Unit,
    onOpenNoteDialog: () -> Unit,
    onExplainSelection: () -> Unit,
    onCopy: () -> Unit,
    onErase: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = palette.surface,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 0.dp,
        shadowElevation = if (palette.isEink) 0.dp else 8.dp,
        modifier = modifier
            .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top row: one-tap highlight color dots + close
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "划线",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.secondaryText
                )
                HighlightColorChoices.forEach { (hex, label) ->
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(1.dp, palette.divider, CircleShape)
                            .clickable { onQuickHighlight(hex) }
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "取消选择",
                    tint = palette.secondaryText,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onDismiss() }
                )
            }

            HorizontalDivider(
                color = palette.divider,
                modifier = Modifier.width(220.dp)
            )

            // Bottom row: expand, note, copy, erase
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SelectionActionText(
                    label = "扩句",
                    color = palette.accent,
                    onClick = onExpandToSentence
                )
                SelectionActionIconText(
                    icon = Icons.Outlined.EditNote,
                    label = "笔记",
                    color = palette.primaryText,
                    onClick = onOpenNoteDialog
                )
                SelectionActionIconText(
                    icon = Icons.Outlined.AutoAwesome,
                    label = "AI 释义",
                    color = palette.accent,
                    onClick = onExplainSelection
                )
                SelectionActionIconText(
                    icon = Icons.Outlined.ContentCopy,
                    label = "复制",
                    color = palette.primaryText,
                    onClick = onCopy
                )
                if (hasOverlapWithExisting) {
                    SelectionActionIconText(
                        icon = Icons.Outlined.DeleteOutline,
                        label = "擦除",
                        color = palette.error,
                        onClick = onErase
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionActionText(
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp)
    )
}

@Composable
private fun SelectionActionIconText(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
    }
}

private fun buildParagraphAnnotatedString(
    raw: String,
    paraChapterStart: Int,
    chapterHighlights: List<DisplayHighlight>,
    selectionSpan: Pair<Int, Int>?,
    focusLineMode: Boolean,
    activeRef: PageLineLocation?,
    palette: ReaderPalette
): AnnotatedString {
    // Emphasis sentinels shrink the string; every range below is expressed in raw coordinates and
    // must be remapped onto the visible (marker-free) text.
    val parsed = InlineStyleMarker.parse(raw)
    val visible = parsed.visible
    val rawToVisible = buildRawToVisibleMap(raw)
    fun map(offset: Int): Int {
        val clamped = offset.coerceIn(0, raw.length)
        return rawToVisible[clamped].coerceIn(0, visible.length)
    }

    val paraChapterEnd = paraChapterStart + raw.length
    val highlightAlpha = if (palette.theme.isDark) 0.36f else 0.52f

    return buildAnnotatedString {
        append(visible)

        for (span in parsed.spans) {
            if (span.end <= span.start) continue
            addStyle(
                SpanStyle(
                    fontWeight = if (span.bold) FontWeight.SemiBold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null
                ),
                span.start,
                span.end
            )
        }

        for (h in chapterHighlights) {
            if (h.displayEndOffset <= paraChapterStart || h.displayStartOffset >= paraChapterEnd) continue
            val localStart = (h.displayStartOffset - paraChapterStart).coerceIn(0, raw.length)
            val localEnd = (h.displayEndOffset - paraChapterStart).coerceIn(localStart, raw.length)
            if (localEnd > localStart) {
                addStyle(
                    SpanStyle(
                        background = Color(h.annotation.colorHex).copy(alpha = highlightAlpha),
                        textDecoration = if (!h.annotation.noteContent.isNullOrBlank()) TextDecoration.Underline else null
                    ),
                    localStart,
                    localEnd
                )
            }
        }

        if (selectionSpan != null) {
            val (selStart, selEnd) = selectionSpan
            if (selEnd > paraChapterStart && selStart < paraChapterEnd) {
                val localStart = map(selStart - paraChapterStart)
                val localEnd = map(selEnd - paraChapterStart)
                if (localEnd > localStart) {
                    addStyle(
                        SpanStyle(background = palette.accent.copy(alpha = 0.28f)),
                        localStart,
                        localEnd
                    )
                }
            }
        }

        if (focusLineMode) {
            val dimmedColor = palette.primaryText.copy(alpha = 0.35f)
            if (activeRef == null) {
                addStyle(SpanStyle(color = dimmedColor), 0, visible.length)
            } else {
                val start = map(activeRef.startOffsetInPara)
                val end = map(activeRef.endOffsetInPara)
                if (start > 0) {
                    addStyle(SpanStyle(color = dimmedColor), 0, start)
                }
                if (end > start) {
                    addStyle(SpanStyle(color = palette.primaryText), start, end)
                }
                if (end < visible.length) {
                    addStyle(SpanStyle(color = dimmedColor), end, visible.length)
                }
            }
        }
    }
}

/** Maps every raw index [0, raw.length] to the visible index after removing emphasis markers. */
private fun buildRawToVisibleMap(raw: String): IntArray {
    val map = IntArray(raw.length + 1)
    var visible = 0
    var i = 0
    while (i < raw.length) {
        map[i] = visible
        if (raw[i] == InlineStyleMarker.ESCAPE && i + 1 < raw.length) {
            map[i + 1] = visible
            i += 2
            continue
        }
        visible++
        i++
    }
    map[raw.length] = visible
    return map
}

@Composable
private fun ReaderHeaderStrip(
    chapterTitle: String,
    bookTitle: String,
    palette: ReaderPalette,
    horizontalMarginDp: Dp
) {
    val textAlpha = if (palette.isEink) 0.92f else 0.78f
    val secondaryAlpha = if (palette.isEink) 0.78f else 0.56f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(READER_HEADER_STRIP_HEIGHT_DP)
            .padding(horizontal = horizontalMarginDp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = chapterTitle.ifEmpty { bookTitle },
            fontSize = 11.sp,
            color = palette.secondaryText.copy(alpha = textAlpha),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (chapterTitle.isNotEmpty() && bookTitle.isNotEmpty()) {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = bookTitle,
                fontSize = 11.sp,
                color = palette.secondaryText.copy(alpha = secondaryAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReaderFooterStrip(
    pageInChapter: Int,
    totalPagesInChapter: Int,
    chapterIndex: Int,
    totalChapters: Int,
    overallProgressPercent: Int,
    overallProgressFraction: Float,
    showBottomProgressLine: Boolean,
    palette: ReaderPalette,
    horizontalMarginDp: Dp
) {
    val labelAlpha = if (palette.isEink) 0.9f else 0.72f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(READER_FOOTER_STRIP_HEIGHT_DP),
        verticalArrangement = Arrangement.Bottom
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = horizontalMarginDp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$pageInChapter / $totalPagesInChapter 页",
                fontSize = 11.sp,
                color = palette.secondaryText.copy(alpha = labelAlpha)
            )
            Text(
                text = "第 $chapterIndex/$totalChapters 章 · $overallProgressPercent%",
                fontSize = 11.sp,
                color = palette.secondaryText.copy(alpha = labelAlpha)
            )
        }
        if (showBottomProgressLine) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (palette.isEink) 1.dp else 1.5.dp)
                    .background(palette.divider.copy(alpha = if (palette.isEink) 0.28f else 0.45f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(overallProgressFraction.coerceIn(0f, 1f))
                        .height(if (palette.isEink) 1.dp else 1.5.dp)
                        .background(palette.accent.copy(alpha = if (palette.isEink) 1f else 0.68f))
                )
            }
        }
    }
}

@Composable
private fun ReaderOverlayBars(
    visible: Boolean,
    bookTitle: String,
    chapterTitle: String,
    chapters: List<com.inktrail.reader.domain.model.Chapter>,
    currentChapterIndex: Int,
    chapterProgressLabel: String,
    hasPrevChapter: Boolean,
    hasNextChapter: Boolean,
    isBookmarked: Boolean,
    focusLineEnabled: Boolean,
    activeTheme: ReaderTheme,
    jumpReturnAnchor: JumpReturnAnchor?,
    palette: ReaderPalette,
    onBack: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onScrubToChapter: (Int) -> Unit,
    onReturnToPreviousPosition: () -> Unit,
    onDismissJumpReturnAnchor: () -> Unit,
    onOpenSearchSheet: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenAnnotationsSheet: () -> Unit,
    onOpenAiSheet: () -> Unit,
    onOpenChapterDrawer: () -> Unit,
    onOpenTypographySettings: () -> Unit,
    onCycleQuickTheme: () -> Unit,
    onToggleFocusLine: () -> Unit
) {
    var scrubbingChapterIndex by remember(currentChapterIndex, visible) {
        mutableStateOf<Int?>(null)
    }
    val totalChapters = chapters.size.coerceAtLeast(1)
    val sliderChapterValue = (scrubbingChapterIndex ?: currentChapterIndex).toFloat()
    val chromeBg = palette.surface
    val chromeShadow = if (palette.isEink) 0.dp else 6.dp
    val pillRadius = if (palette.isEink) 16.dp else 24.dp

    val topBarContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Surface(
                color = chromeBg,
                shape = RoundedCornerShape(pillRadius),
                shadowElevation = chromeShadow,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.divider, RoundedCornerShape(pillRadius))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReaderPillIconButton(
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "返回书架",
                        tint = palette.primaryText,
                        onClick = onBack
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenChapterDrawer)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = bookTitle,
                            fontFamily = LxgwWenKaiFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (chapterTitle.isNotEmpty()) {
                            Text(
                                text = chapterTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReaderPillIconButton(
                            icon = Icons.Outlined.AutoAwesome,
                            contentDescription = "AI 阅读助手",
                            tint = palette.accent,
                            onClick = onOpenAiSheet
                        )
                        ReaderPillIconButton(
                            icon = Icons.Outlined.Search,
                            contentDescription = "全书搜索",
                            tint = palette.primaryText,
                            onClick = onOpenSearchSheet
                        )
                        ReaderPillIconButton(
                            icon = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (isBookmarked) "取消书签" else "添加书签",
                            tint = if (isBookmarked) palette.sealAccent else palette.primaryText,
                            onClick = onToggleBookmark
                        )
                        ReaderPillIconButton(
                            icon = Icons.Outlined.Bookmarks,
                            contentDescription = "书签与笔记",
                            tint = palette.primaryText,
                            onClick = onOpenAnnotationsSheet
                        )
                    }
                }
            }
        }
    }

    val bottomBarContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val previewIdx = scrubbingChapterIndex
            if (previewIdx != null && previewIdx in chapters.indices) {
                val previewChapter = chapters[previewIdx]
                val previewPercent = (((previewIdx + 1).toFloat() / totalChapters.toFloat()) * 100f).toInt()
                Surface(
                    color = chromeBg,
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = chromeShadow,
                    modifier = Modifier
                        .padding(bottom = 10.dp, start = 12.dp, end = 12.dp)
                        .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = previewChapter.title,
                            fontFamily = LxgwWenKaiFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "第 ${previewIdx + 1} / $totalChapters 章 · $previewPercent%",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent
                        )
                    }
                }
            } else if (jumpReturnAnchor != null) {
                Surface(
                    color = chromeBg,
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = chromeShadow,
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .border(1.dp, palette.divider, RoundedCornerShape(20.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onReturnToPreviousPosition() }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Undo,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "返回跳前位置",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "关闭提示",
                            tint = palette.secondaryText,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onDismissJumpReturnAnchor() }
                                .padding(2.dp)
                        )
                    }
                }
            }

            Surface(
                color = chromeBg,
                shape = RoundedCornerShape(pillRadius),
                shadowElevation = chromeShadow,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.divider, RoundedCornerShape(pillRadius))
            ) {
                Column(modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onPreviousChapter,
                                enabled = hasPrevChapter,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                    contentDescription = "上一章",
                                    tint = if (hasPrevChapter) palette.primaryText else palette.secondaryText.copy(alpha = 0.35f)
                                )
                            }

                            if (totalChapters > 1) {
                                InkSlider(
                                    value = sliderChapterValue,
                                    onValueChange = { raw ->
                                        scrubbingChapterIndex = raw.roundToInt().coerceIn(0, totalChapters - 1)
                                    },
                                    onValueChangeFinished = {
                                        val target = scrubbingChapterIndex
                                        scrubbingChapterIndex = null
                                        if (target != null && target != currentChapterIndex) {
                                            onScrubToChapter(target)
                                        }
                                    },
                                    onValueChangeCancelled = {
                                        scrubbingChapterIndex = null
                                    },
                                    valueRange = 0f..(totalChapters - 1).toFloat(),
                                    activeTrackColor = palette.accent,
                                    inactiveTrackColor = palette.inactiveTrack,
                                    thumbBorderColor = palette.surface,
                                    contentDescription = "章节进度",
                                    stateDescription = chapterProgressLabel,
                                    disabledActiveTrackColor = palette.disabledContent,
                                    disabledInactiveTrackColor = palette.disabledContainer,
                                    disabledThumbColor = palette.disabledContent,
                                    disabledThumbBorderColor = palette.surface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 4.dp)
                                )
                            } else {
                                Text(
                                    text = chapterProgressLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.secondaryText,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            IconButton(
                                onClick = onNextChapter,
                                enabled = hasNextChapter,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = "下一章",
                                    tint = if (hasNextChapter) palette.primaryText else palette.secondaryText.copy(alpha = 0.35f)
                                )
                            }
                        }

                        if (totalChapters > 1) {
                            Text(
                                text = chapterProgressLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryText,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = palette.divider)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BottomControlItem(
                            icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
                            label = "目录",
                            selected = false,
                            palette = palette,
                            onClick = onOpenChapterDrawer
                        )
                        BottomControlItem(
                            icon = Icons.Outlined.Tune,
                            label = "排版",
                            selected = false,
                            palette = palette,
                            onClick = onOpenTypographySettings
                        )
                        BottomControlItem(
                            icon = Icons.Outlined.CenterFocusStrong,
                            label = if (focusLineEnabled) "焦点·开" else "焦点行",
                            selected = focusLineEnabled,
                            palette = palette,
                            onClick = onToggleFocusLine
                        )
                        BottomControlItem(
                            icon = Icons.Outlined.Palette,
                            label = activeTheme.displayName,
                            selected = palette.isEink,
                            palette = palette,
                            onClick = onCycleQuickTheme
                        )
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (palette.isEink) {
            if (visible) {
                Box(modifier = Modifier.align(Alignment.TopCenter)) { topBarContent() }
                Box(modifier = Modifier.align(Alignment.BottomCenter)) { bottomBarContent() }
            }
        } else {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                topBarContent()
            }

            AnimatedVisibility(
                visible = visible,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                bottomBarContent()
            }
        }
    }
}

@Composable
private fun ReaderPillIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun BottomControlItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    palette: ReaderPalette,
    onClick: () -> Unit
) {
    val bg = when {
        selected && palette.isEink -> Color.Black
        selected -> palette.accent.copy(alpha = 0.14f)
        else -> Color.Transparent
    }
    val fg = when {
        selected && palette.isEink -> Color.White
        selected -> palette.accent
        else -> palette.primaryText
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ReaderErrorView(
    message: String,
    isFileMissing: Boolean,
    palette: ReaderPalette,
    onBack: () -> Unit,
    onRemoveMissingBook: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = palette.error,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = palette.primaryText
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InkTieredButton(
                label = "返回书架",
                tier = InkButtonTier.PRIMARY,
                primaryColor = palette.accent,
                onPrimaryColor = palette.onAccent,
                disabledContainerColor = palette.disabledContainer,
                disabledContentColor = palette.disabledContent,
                onClick = onBack
            )
            if (isFileMissing) {
                InkTieredButton(
                    label = "移除失效记录",
                    tier = InkButtonTier.SECONDARY,
                    secondaryContainerColor = palette.surface,
                    secondaryContentColor = palette.primaryText,
                    borderColor = palette.divider,
                    disabledContainerColor = palette.disabledContainer,
                    disabledContentColor = palette.disabledContent,
                    onClick = onRemoveMissingBook
                )
            }
        }
    }
}
