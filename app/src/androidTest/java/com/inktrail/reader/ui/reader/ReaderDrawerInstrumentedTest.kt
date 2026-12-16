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
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.ui.reader.components.ChapterDrawerSheet
import com.inktrail.reader.ui.theme.EinkOutline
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
class ReaderDrawerInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleChapters(count: Int = 30): List<Chapter> = (0 until count).map { idx ->
        Chapter(
            chapterIndex = idx,
            bookId = "drawer-b1",
            title = "第 ${idx + 1} 章 墨辙章节",
            startByteOffset = idx * 100L,
            endByteOffset = (idx + 1) * 100L
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun DrawerScopedHost(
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
                            .testTag("drawer_host_root")
                    ) {
                        content()
                    }
                }
            }
        }
    }

    @Test
    fun chapterDrawer_openCloseScrimBlankTapFilterSortLocateAndSemantics() {
        val chapters = sampleChapters(30)
        var visible by mutableStateOf(true)
        var selectedChapter by mutableStateOf<Int?>(null)
        var dismissCount by mutableIntStateOf(0)

        composeRule.setContent {
            DrawerScopedHost(
                hostDarkTheme = false,
                readerTheme = ReaderTheme.PAPER_WHITE
            ) {
                ChapterDrawerSheet(
                    visible = visible,
                    bookTitle = "墨辙测试长卷",
                    chapters = chapters,
                    currentChapterIndex = 15,
                    palette = ReaderTheme.PAPER_WHITE.toPalette(),
                    onSelectChapter = { selectedChapter = it },
                    onDismiss = {
                        dismissCount++
                        visible = false
                    }
                )
            }
        }

        // Open state: title, subtitle, current chapter selected semantics
        composeRule.onNodeWithText("墨辙测试长卷").assertExists()
        composeRule.onNodeWithText("共 30 章 · 当前第 16 章").assertExists()
        composeRule.onNodeWithText("第 16 章 墨辙章节").assertIsSelected()
        composeRule.onNodeWithText("第 15 章 墨辙章节").assertIsNotSelected()

        // Close button >= 48dp, and Locate/Sort buttons do not overlap
        val closeBtn = composeRule.onNodeWithContentDescription("关闭目录")
        closeBtn.assertWidthIsAtLeast(48.dp)
        closeBtn.assertHeightIsAtLeast(48.dp)
        val locateBounds = composeRule.onNodeWithText("定位当前章").getUnclippedBoundsInRoot()
        val sortBounds = composeRule.onNodeWithText("倒序").getUnclippedBoundsInRoot()
        assertTrue("Locate and Sort buttons must not overlap", locateBounds.right < sortBounds.left)

        // Blank area inside drawer must NOT dismiss
        composeRule.onNodeWithText("共 30 章 · 当前第 16 章").performClick()
        composeRule.waitForIdle()
        assertEquals(0, dismissCount)

        // Filter chapters and verify 48dp clear button
        composeRule.onNodeWithText("过滤章节标题…").performTextInput("第 25 章")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("第 25 章 墨辙章节").assertExists()
        composeRule.onNodeWithText("第 16 章 墨辙章节").assertDoesNotExist()

        val clearBtn = composeRule.onNodeWithContentDescription("清空")
        clearBtn.assertWidthIsAtLeast(48.dp)
        clearBtn.assertHeightIsAtLeast(48.dp)
        clearBtn.performClick()
        composeRule.waitForIdle()
        // Clearing filter restores full 30-chapter list
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("第 1 章 墨辙章节").assertExists()

        // Reverse order toggle & locate current chapter
        composeRule.onNodeWithText("倒序").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("正序").assertExists()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("第 30 章 墨辙章节").assertExists()

        composeRule.onNodeWithText("定位当前章").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("第 16 章 墨辙章节").assertIsSelected()

        // Select chapter callback
        composeRule.onNodeWithText("第 16 章 墨辙章节").performClick()
        composeRule.waitForIdle()
        assertEquals(15, selectedChapter)

        // Scrim click on right edge outside drawer (84% / max 360dp) dismisses
        composeRule.onNodeWithTag("drawer_host_root").performTouchInput {
            click(Offset(width * 0.96f, height * 0.5f))
        }
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
    }

    @Test
    fun chapterDrawer_deepNightUnderLightHost_isolatesTheme() {
        val chapters = sampleChapters(2)

        composeRule.setContent {
            DrawerScopedHost(
                hostDarkTheme = false,
                readerTheme = ReaderTheme.DEEP_NIGHT
            ) {
                ChapterDrawerSheet(
                    visible = true,
                    bookTitle = "暗夜书卷",
                    chapters = chapters,
                    currentChapterIndex = 0,
                    palette = ReaderTheme.DEEP_NIGHT.toPalette(),
                    onSelectChapter = {},
                    onDismiss = {}
                )
            }
        }

        val rootPixels = composeRule.onNodeWithTag("drawer_host_root").captureToImage().toPixelMap()
        // Sample lower empty surface area (only 2 chapters above) to avoid hitting light chapter text
        val drawerSample = rootPixels[(rootPixels.width * 0.35f).toInt(), (rootPixels.height * 0.75f).toInt()]
        assertTrue(
            "DEEP_NIGHT drawer must remain dark under light host (luminance=${drawerSample.luminance()})",
            drawerSample.luminance() < 0.15f
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun chapterDrawer_eink_hasNoSlideAnimationNoRippleCrispBorderAndTransparentScrim() {
        val chapters = sampleChapters(10)
        var visible by mutableStateOf(false)
        var dismissCount by mutableIntStateOf(0)
        var observedIndication: Any? = null
        var observedRippleConfig: Any? = "UNSET"

        composeRule.setContent {
            DrawerScopedHost(
                hostDarkTheme = false,
                hostEinkMode = true,
                readerTheme = ReaderTheme.E_INK,
                backdropColor = Color.White
            ) {
                observedIndication = LocalIndication.current
                observedRippleConfig = LocalRippleConfiguration.current
                ChapterDrawerSheet(
                    visible = visible,
                    bookTitle = "水墨书卷",
                    chapters = chapters,
                    currentChapterIndex = 0,
                    palette = ReaderTheme.E_INK.toPalette(forceEink = true),
                    onSelectChapter = {},
                    onDismiss = { dismissCount++ }
                )
            }
        }

        composeRule.mainClock.autoAdvance = false
        visible = true
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()

        // Without slide-in animation, drawer title immediately sits at left edge (x == 0dp / small margin)
        val titleBounds = composeRule.onNodeWithText("水墨书卷").getUnclippedBoundsInRoot()
        assertTrue("E-Ink drawer must appear immediately without slide-in delay (left=${titleBounds.left})", titleBounds.left < 40.dp)

        assertSame(InkNoOpIndication, observedIndication)
        assertNull(observedRippleConfig)

        // Transparent scrim on right side
        val rootPixels = composeRule.onNodeWithTag("drawer_host_root").captureToImage().toPixelMap()
        val scrimPixel = rootPixels[(rootPixels.width * 0.96f).toInt(), (rootPixels.height * 0.5f).toInt()]
        assertTrue(
            "E-Ink scrim must stay transparent white (got $scrimPixel)",
            abs(scrimPixel.red - 1f) < 0.02f && abs(scrimPixel.green - 1f) < 0.02f && abs(scrimPixel.blue - 1f) < 0.02f
        )

        // Crisp 1dp border along drawer right edge (scan horizontally across 84%/360dp boundary)
        val scanY = rootPixels.height / 2
        val hasBlackBorderOnRight = ((rootPixels.width * 0.65f).toInt() until (rootPixels.width * 0.92f).toInt())
            .any { x ->
                val p = rootPixels[x, scanY]
                abs(p.red - EinkOutline.red) < 0.08f &&
                    abs(p.green - EinkOutline.green) < 0.08f &&
                    abs(p.blue - EinkOutline.blue) < 0.08f
            }
        assertTrue("Expected crisp EinkOutline border along drawer right edge", hasBlackBorderOnRight)

        // Close button press shows zero ripple
        val closeBtn = composeRule.onNodeWithContentDescription("关闭目录")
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
