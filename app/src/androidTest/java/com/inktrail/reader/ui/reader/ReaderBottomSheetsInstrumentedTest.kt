package com.inktrail.reader.ui.reader

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.model.HighlightRange
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.engine.search.SearchHit
import com.inktrail.reader.ui.reader.components.AnnotationsListSheet
import com.inktrail.reader.ui.reader.components.BookSearchSheet
import com.inktrail.reader.ui.reader.components.TypographySettingsSheet
import com.inktrail.reader.ui.theme.HighlightAmber
import com.inktrail.reader.ui.theme.InkNoOpIndication
import com.inktrail.reader.ui.theme.InkTrailTheme
import com.inktrail.reader.ui.theme.LocalInkDesignTokens
import com.inktrail.reader.ui.theme.rememberInkIndication
import com.inktrail.reader.ui.theme.toInkDesignTokens
import com.inktrail.reader.ui.theme.toMaterialColorScheme
import com.inktrail.reader.ui.theme.toPalette
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderBottomSheetsInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ReaderScopedTestHost(
        hostDarkTheme: Boolean = false,
        hostEinkMode: Boolean = false,
        readerTheme: ReaderTheme,
        backdropColor: Color = readerTheme.toPalette(forceEink = hostEinkMode).background,
        content: @Composable () -> Unit
    ) {
        InkTrailTheme(
            darkTheme = hostDarkTheme,
            useDynamicColor = false,
            einkMode = hostEinkMode,
            manageSystemBars = false
        ) {
            val palette = readerTheme.toPalette(forceEink = hostEinkMode)
            val resolvedRippleConfig = if (palette.isEink) null else LocalRippleConfiguration.current
            MaterialTheme(
                colorScheme = palette.toMaterialColorScheme(),
                typography = MaterialTheme.typography
            ) {
                CompositionLocalProvider(
                    LocalInkDesignTokens provides palette.toInkDesignTokens(),
                    LocalContentColor provides palette.primaryText,
                    LocalIndication provides rememberInkIndication(isEink = palette.isEink),
                    LocalRippleConfiguration provides resolvedRippleConfig
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(backdropColor)
                            .testTag("sheet_host_root")
                    ) {
                        content()
                    }
                }
            }
        }
    }

    @Test
    fun bookSearchSheet_supportsInputClearScrimDismissAndDarkIsolation() {
        var query by mutableStateOf("")
        var searchCount by mutableIntStateOf(0)
        var dismissCount by mutableIntStateOf(0)
        var spoilerFree by mutableStateOf(true)
        val palette = ReaderTheme.DEEP_NIGHT.toPalette()

        composeRule.setContent {
            ReaderScopedTestHost(
                hostDarkTheme = false,
                readerTheme = ReaderTheme.DEEP_NIGHT
            ) {
                BookSearchSheet(
                    visible = true,
                    query = query,
                    spoilerFreeMode = spoilerFree,
                    currentChapterNumber = 3,
                    isSearching = false,
                    hasExecutedSearch = true,
                    results = listOf(
                        SearchHit(
                            chapterIndex = 0,
                            chapterTitle = "第一章 墨痕初现",
                            matchStartOffset = 10,
                            matchEndOffset = 12,
                            snippet = "青石巷口有一处墨辙印记。",
                            highlightStartInSnippet = 7,
                            highlightEndInSnippet = 9
                        )
                    ),
                    palette = palette,
                    onQueryChange = { query = it },
                    onExecuteSearch = { searchCount++ },
                    onToggleSpoilerFree = { spoilerFree = it },
                    onSelectHit = {},
                    onDismiss = { dismissCount++ }
                )
            }
        }

        composeRule.onNodeWithText("全书关键词检索").assertExists()
        val closeBtn = composeRule.onNodeWithContentDescription("关闭搜索")
        closeBtn.assertWidthIsAtLeast(48.dp)
        closeBtn.assertHeightIsAtLeast(48.dp)

        // Verify dark isolation under light host via pixel sample inside sheet body
        val rootPixels = composeRule.onNodeWithTag("sheet_host_root").captureToImage().toPixelMap()
        val sheetBodySample = rootPixels[rootPixels.width / 2, (rootPixels.height * 0.7f).toInt()]
        assertTrue(
            "DEEP_NIGHT search sheet must remain dark under light host (luminance=${sheetBodySample.luminance()})",
            sheetBodySample.luminance() < 0.15f
        )

        // Input and clear
        composeRule.onNodeWithText("输入关键词、人物或线索…").performTextInput("墨辙")
        composeRule.waitForIdle()
        assertEquals("墨辙", query)

        composeRule.onNodeWithText("搜索").performClick()
        composeRule.waitForIdle()
        assertEquals(1, searchCount)

        val clearBtn = composeRule.onNodeWithContentDescription("清空")
        clearBtn.assertWidthIsAtLeast(48.dp)
        clearBtn.assertHeightIsAtLeast(48.dp)
        clearBtn.performClick()
        composeRule.waitForIdle()
        assertEquals("", query)

        // Tap scrim near top (sheet occupies bottom 88%)
        composeRule.onNodeWithTag("sheet_host_root").performTouchInput {
            click(Offset(width / 2f, height * 0.05f))
        }
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
    }

    @Test
    fun annotationsListSheet_tabsExposeRoleTabAndScrollAndJump() {
        val chapters = (0 until 15).map { idx ->
            Chapter(chapterIndex = idx, bookId = "b1", title = "第 ${idx + 1} 章", startByteOffset = idx * 100L, endByteOffset = (idx + 1) * 100L)
        }
        val annotations = (0 until 12).map { idx ->
            HighlightRange(
                id = idx.toLong() + 1L,
                bookId = "b1",
                chapterIndex = idx,
                startOffset = 0,
                endOffset = 10,
                colorHex = HighlightAmber,
                selectedText = "摘录文本_$idx",
                noteContent = if (idx == 11) "末尾批注" else null,
                isBookmark = idx % 3 == 0
            )
        }
        var jumpedId by mutableStateOf<Long?>(null)
        var dismissCount by mutableIntStateOf(0)

        composeRule.setContent {
            ReaderScopedTestHost(
                hostDarkTheme = true,
                readerTheme = ReaderTheme.PAPER_WHITE
            ) {
                AnnotationsListSheet(
                    visible = true,
                    annotations = annotations,
                    chapters = chapters,
                    spoilerFreeMode = false,
                    palette = ReaderTheme.PAPER_WHITE.toPalette(),
                    onToggleSpoilerFree = {},
                    onJumpToAnnotation = { jumpedId = it.id },
                    onEditAnnotation = {},
                    onDeleteAnnotation = {},
                    onDismiss = { dismissCount++ }
                )
            }
        }

        val closeBtn = composeRule.onNodeWithContentDescription("关闭列表")
        closeBtn.assertWidthIsAtLeast(48.dp)
        closeBtn.assertHeightIsAtLeast(48.dp)

        val allTab = composeRule.onNodeWithText("全部")
        val highlightsTab = composeRule.onNodeWithText("划线笔记")
        val bookmarksTab = composeRule.onNodeWithText("书签")

        allTab.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        allTab.assertIsSelected()
        allTab.assertHeightIsAtLeast(48.dp)
        highlightsTab.assertIsNotSelected()
        bookmarksTab.assertIsNotSelected()

        // Scroll LazyColumn to last item and click
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(11)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("批注：末尾批注").performClick()
        composeRule.waitForIdle()
        assertEquals(12L, jumpedId)

        // Switch tab to Bookmarks
        bookmarksTab.performClick()
        composeRule.waitForIdle()
        bookmarksTab.assertIsSelected()
        allTab.assertIsNotSelected()

        closeBtn.performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun typographySettingsSheet_unifiesScrimExposesTabs48dpCloseAndEinkNoRipple() {
        var readerTheme by mutableStateOf(ReaderTheme.PAPER_WHITE)
        var hostDark by mutableStateOf(false)
        var dismissCount by mutableIntStateOf(0)
        var observedIndication: Any? = null
        var observedRippleConfig: Any? = "UNSET"

        composeRule.setContent {
            ReaderScopedTestHost(
                hostDarkTheme = hostDark,
                readerTheme = readerTheme,
                backdropColor = Color.White
            ) {
                observedIndication = LocalIndication.current
                observedRippleConfig = LocalRippleConfiguration.current
                TypographySettingsSheet(
                    visible = true,
                    preferences = ReaderPreferences(theme = readerTheme),
                    palette = readerTheme.toPalette(),
                    onUpdateFontSize = {},
                    onUpdateLineHeight = {},
                    onUpdateHorizontalMargin = {},
                    onUpdateParagraphSpacing = {},
                    onUpdateTheme = {},
                    onUpdateFontFamily = {},
                    onUpdatePageTurnMode = {},
                    onUpdateReaderBrightness = {},
                    onUpdateVolumeKeyPageTurn = {},
                    onUpdateJustifiedAlignment = {},
                    onUpdateShowPaperTexture = {},
                    onUpdateShowBottomProgressLine = {},
                    onUpdateCleanerEnabled = {},
                    onUpdateMergeBlankLines = {},
                    onUpdateFixHardLineBreaks = {},
                    onUpdateAddCjkSpacing = {},
                    onUpdateNormalizeParagraphIndent = {},
                    onUpdateFocusLineMode = {},
                    onUpdateEinkMode = {},
                    onUpdateUseDynamicColor = {},
                    onDismiss = { dismissCount++ }
                )
            }
        }

        // Verify unified PAPER_WHITE scrim (38% black over white -> ~0.62, no longer 0.16f ~0.84)
        val lightPixels = composeRule.onNodeWithTag("sheet_host_root").captureToImage().toPixelMap()
        val lightScrim = lightPixels[lightPixels.width / 2, (lightPixels.height * 0.1f).toInt()]
        assertColorNear(Color(0.62f, 0.62f, 0.62f, 1f), lightScrim, tolerance = 0.05f)

        // Verify tabs and close button accessibility
        val styleTab = composeRule.onNodeWithText("样式")
        val layoutTab = composeRule.onNodeWithText("版面")
        val cleanerTab = composeRule.onNodeWithText("辅助与净化")
        styleTab.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        styleTab.assertIsSelected()
        styleTab.assertHeightIsAtLeast(48.dp)
        layoutTab.assertIsNotSelected()
        cleanerTab.assertIsNotSelected()

        layoutTab.performClick()
        composeRule.waitForIdle()
        layoutTab.assertIsSelected()

        val closeBtn = composeRule.onNodeWithContentDescription("关闭设置")
        closeBtn.assertWidthIsAtLeast(48.dp)
        closeBtn.assertHeightIsAtLeast(48.dp)

        // Switch to DEEP_NIGHT under light host -> scrim is 48% black (~0.52)
        readerTheme = ReaderTheme.DEEP_NIGHT
        composeRule.waitForIdle()
        val nightPixels = composeRule.onNodeWithTag("sheet_host_root").captureToImage().toPixelMap()
        val nightScrim = nightPixels[nightPixels.width / 2, (nightPixels.height * 0.1f).toInt()]
        assertColorNear(Color(0.52f, 0.52f, 0.52f, 1f), nightScrim, tolerance = 0.05f)

        // Switch to E_INK -> transparent scrim + NoRipple on close button
        readerTheme = ReaderTheme.E_INK
        composeRule.waitForIdle()
        assertSame(InkNoOpIndication, observedIndication)
        assertNull(observedRippleConfig)

        val einkPixels = composeRule.onNodeWithTag("sheet_host_root").captureToImage().toPixelMap()
        val einkScrim = einkPixels[einkPixels.width / 2, (einkPixels.height * 0.1f).toInt()]
        assertColorNear(Color.White, einkScrim, tolerance = 0.02f)

        val beforePress = closeBtn.captureToImage().toPixelMap()
        closeBtn.performTouchInput { down(Offset(width / 2f, height / 2f)) }
        composeRule.mainClock.advanceTimeBy(150L)
        composeRule.waitForIdle()
        val duringPress = closeBtn.captureToImage().toPixelMap()
        assertTrue(
            "E-Ink close button must not draw ripple during press",
            maxPixelDelta(beforePress, duringPress) < 0.02f
        )
        closeBtn.performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
    }

    private fun assertColorNear(expected: Color, actual: Color, tolerance: Float) {
        assertTrue(
            "Expected $expected within $tolerance, got $actual",
            abs(expected.red - actual.red) <= tolerance &&
                abs(expected.green - actual.green) <= tolerance &&
                abs(expected.blue - actual.blue) <= tolerance
        )
    }

    private fun maxPixelDelta(
        a: androidx.compose.ui.graphics.PixelMap,
        b: androidx.compose.ui.graphics.PixelMap
    ): Float {
        var maxDelta = 0f
        val stepX = (a.width / 8).coerceAtLeast(1)
        val stepY = (a.height / 8).coerceAtLeast(1)
        for (y in 0 until minOf(a.height, b.height) step stepY) {
            for (x in 0 until minOf(a.width, b.width) step stepX) {
                val delta = maxOf(
                    abs(a[x, y].red - b[x, y].red),
                    abs(a[x, y].green - b[x, y].green),
                    abs(a[x, y].blue - b[x, y].blue)
                )
                if (delta > maxDelta) maxDelta = delta
            }
        }
        return maxDelta
    }
}
