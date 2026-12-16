package com.inktrail.reader.ui.navigation

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.model.PageSlice
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.ui.reader.ReaderPageItem
import com.inktrail.reader.ui.reader.ReaderScreen
import com.inktrail.reader.ui.reader.ReaderUiState
import com.inktrail.reader.ui.theme.InkTrailTheme

object NavHostSystemBarTestHarness {
    var darkTheme by mutableStateOf(false)
    var einkMode by mutableStateOf(false)
    var useDynamicColor by mutableStateOf(false)
    val themeByBookId = mutableStateMapOf<String, ReaderTheme>()
    val menuVisibleByBookId = mutableStateMapOf<String, Boolean>()
    val brightnessByBookId = mutableStateMapOf<String, Float>()
    var recordPreDrawFrames by mutableStateOf(false)
    val recordedPreDrawPolarity = mutableStateListOf<Pair<Boolean, Boolean>>()

    @Volatile
    var currentNavController: NavHostController? = null

    private var hookEnabled = false
    private val listenersByActivity = HashMap<Int, ViewTreeObserver.OnPreDrawListener>()
    private var registeredApp: Application? = null

    private val lifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (!hookEnabled || activity::class.java != ComponentActivity::class.java) return
            val componentActivity = activity as ComponentActivity
            componentActivity.enableEdgeToEdge()
            componentActivity.setContent {
                val controller = rememberNavController()
                currentNavController = controller
                val eink = einkMode
                InkTrailTheme(
                    darkTheme = darkTheme,
                    useDynamicColor = useDynamicColor,
                    einkMode = eink
                ) {
                    InkTrailNavHost(
                        einkMode = eink,
                        navController = controller,
                        bookshelfContent = {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Text("Test Bookshelf")
                            }
                        },
                        readerContent = { bookId, ownerId, isForegroundOwner, onBack ->
                            val paperTheme = themeByBookId[bookId] ?: ReaderTheme.PAPER_WHITE
                            val menuVisible = menuVisibleByBookId[bookId] ?: false
                            val brightness = brightnessByBookId[bookId]
                                ?: ReaderPreferences.FOLLOW_SYSTEM_BRIGHTNESS
                            val prefs = ReaderPreferences(
                                theme = paperTheme,
                                einkMode = eink,
                                readerBrightness = brightness
                            )
                            val sampleText = "导航宿主系统栏生命周期测试正文。"
                            val chapter = Chapter(1L, bookId, 0, "第一章", 0L, 64L)
                            ReaderScreen(
                                uiState = ReaderUiState(
                                    book = Book(
                                        id = bookId,
                                        title = bookId,
                                        filePath = "/tmp/$bookId.txt",
                                        fileSizeBytes = 64L,
                                        charsetName = "UTF-8",
                                        totalChapters = 1,
                                        currentChapterIndex = 0,
                                        currentCharOffset = 0,
                                        lastReadAt = 0L,
                                        createdAt = 0L
                                    ),
                                    chapters = listOf(chapter),
                                    pages = listOf(
                                        ReaderPageItem(
                                            chapterIndex = 0,
                                            chapterTitle = chapter.title,
                                            pageInChapter = 0,
                                            totalPagesInChapter = 1,
                                            slice = PageSlice(0, 0, sampleText.length, sampleText)
                                        )
                                    ),
                                    preferences = prefs,
                                    isLoading = false,
                                    isMenuVisible = menuVisible
                                ),
                                ownerId = ownerId,
                                isForegroundOwner = isForegroundOwner,
                                onBack = onBack,
                                onRemoveMissingBook = {},
                                onUpdatePaginationEnv = { _, _ -> },
                                onUserScrollStateChanged = {},
                                onPageSettled = {},
                                onToggleMenu = {},
                                onPreviousChapter = {},
                                onNextChapter = {},
                                onScrubToChapter = {},
                                onReturnToPreviousPosition = {},
                                onDismissJumpReturnAnchor = {},
                                onOpenChapterDrawer = {},
                                onOpenTypographySettings = {},
                                onOpenSearchSheet = {},
                                onOpenAnnotationsSheet = {},
                                onClosePanel = {},
                                onSelectChapter = {},
                                onToggleBookmark = {},
                                onTextRangeSelected = { _, _, _ -> },
                                onExpandSelectionToSentence = {},
                                onSaveSelectionHighlight = { _, _ -> },
                                onEraseSelectionHighlight = {},
                                onDismissPendingSelection = {},
                                onTapHighlight = {},
                                onSaveEditedNote = { _, _ -> },
                                onDeleteAnnotation = {},
                                onDismissAnnotationEditor = {},
                                onJumpToAnnotation = {},
                                onSearchQueryChange = {},
                                onExecuteSearch = {},
                                onSelectSearchHit = {},
                                onToggleSpoilerFreeMode = {},
                                onUpdateFontSize = {},
                                onUpdateLineHeight = {},
                                onUpdateHorizontalMargin = {},
                                onUpdateParagraphSpacing = {},
                                onUpdateTheme = {},
                                onCycleQuickTheme = {},
                                onUpdateFontFamily = {},
                                onUpdatePageTurnMode = {},
                                onUpdateVolumeKeyPageTurn = {},
                                onUpdateJustifiedAlignment = {},
                                onUpdateShowPaperTexture = {},
                                onUpdateShowBottomProgressLine = {},
                                onUpdateReaderBrightness = {},
                                onUpdateCleanerEnabled = {},
                                onUpdateMergeBlankLines = {},
                                onUpdateFixHardLineBreaks = {},
                                onUpdateAddCjkSpacing = {},
                                onUpdateNormalizeParagraphIndent = {},
                                onUpdateFocusLineMode = {},
                                onUpdateEinkMode = {},
                                onUpdateUseDynamicColor = {},
                                onDismissOversizedLineWarning = {},
                                onShowStatusMessage = {},
                                onClearStatusMessage = {}
                            )
                        }
                    )
                }
            }
            val listener = ViewTreeObserver.OnPreDrawListener {
                if (recordPreDrawFrames) {
                    val controller = WindowCompat.getInsetsController(
                        componentActivity.window,
                        componentActivity.window.decorView
                    )
                    recordedPreDrawPolarity.add(
                        controller.isAppearanceLightStatusBars to controller.isAppearanceLightNavigationBars
                    )
                }
                true
            }
            listenersByActivity[System.identityHashCode(componentActivity)] = listener
            componentActivity.window.decorView.viewTreeObserver.addOnPreDrawListener(listener)
        }

        override fun onActivityStarted(activity: Activity) {}
        override fun onActivityResumed(activity: Activity) {}
        override fun onActivityPaused(activity: Activity) {}
        override fun onActivityStopped(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

        override fun onActivityDestroyed(activity: Activity) {
            val listener = listenersByActivity.remove(System.identityHashCode(activity)) ?: return
            val observer = activity.window.decorView.viewTreeObserver
            if (observer.isAlive) {
                observer.removeOnPreDrawListener(listener)
            }
        }
    }

    fun install(application: Application) {
        reset()
        hookEnabled = true
        if (registeredApp !== application) {
            registeredApp?.unregisterActivityLifecycleCallbacks(lifecycleCallbacks)
            application.registerActivityLifecycleCallbacks(lifecycleCallbacks)
            registeredApp = application
        }
    }

    fun uninstall() {
        hookEnabled = false
        registeredApp?.unregisterActivityLifecycleCallbacks(lifecycleCallbacks)
        registeredApp = null
        reset()
    }

    fun reset() {
        darkTheme = false
        einkMode = false
        useDynamicColor = false
        themeByBookId.clear()
        menuVisibleByBookId.clear()
        brightnessByBookId.clear()
        recordPreDrawFrames = false
        recordedPreDrawPolarity.clear()
        currentNavController = null
        listenersByActivity.clear()
    }
}
