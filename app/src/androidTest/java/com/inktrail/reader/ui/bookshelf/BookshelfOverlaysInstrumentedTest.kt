package com.inktrail.reader.ui.bookshelf

import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.ui.components.InkDropdownMenu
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
class BookshelfOverlaysInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleBooks(): List<Book> = listOf(
        Book(
            id = "b1",
            title = "墨辙记",
            filePath = "/tmp/b1.txt",
            fileSizeBytes = 1024L,
            charsetName = "UTF-8",
            totalChapters = 10,
            currentChapterIndex = 2,
            currentCharOffset = 10,
            lastReadAt = 200L,
            createdAt = 100L
        ),
        Book(
            id = "b2",
            title = "青石诗选",
            filePath = "/tmp/b2.txt",
            fileSizeBytes = 2048L,
            charsetName = "UTF-8",
            totalChapters = 8,
            currentChapterIndex = 0,
            currentCharOffset = 0,
            lastReadAt = 100L,
            createdAt = 200L
        )
    )

    @Test
    fun bookshelfSearch_filtersRealTimeClearsWith48dpAndRespectsEmptyStateCondition() {
        var uiState by mutableStateOf(
            BookshelfUiState(
                books = sampleBooks(),
                isLoading = false
            )
        )

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, useDynamicColor = false, einkMode = false, manageSystemBars = false) {
                BookshelfScreen(
                    uiState = uiState,
                    onImportClick = {},
                    onOpenBook = {},
                    onSelectHomeTab = {},
                    onToggleLayoutMode = {},
                    onSearchQueryChange = { uiState = uiState.copy(searchQuery = it) },
                    onUpdateSortOrder = { uiState = uiState.copy(sortOrder = it) },
                    onUpdateFilter = { uiState = uiState.copy(filter = it) },
                    onUpdateUseDynamicColor = {},
                    onUpdateEinkMode = {},
                    onUpdateTheme = {},
                    onUpdatePageTurnMode = {},
                    onUpdateVolumeKeyPageTurn = {},
                    onUpdateSpoilerFreeMode = {},
                    onUpdateShowPaperTexture = {},
                    onUpdateShowBottomProgressLine = {},
                    onUpdateCleanerEnabled = {},
                    onUpdateMergeBlankLines = {},
                    onUpdateFixHardLineBreaks = {},
                    onUpdateAddCjkSpacing = {},
                    onOpenBookInfo = {},
                    onDismissBookInfo = {},
                    onPickCustomCoverImage = {},
                    onSelectCoverPalette = { _, _ -> },
                    onRequestDeleteBook = {},
                    onConfirmDeleteBook = {},
                    onDismissDeleteDialog = {},
                    onClearError = {}
                )
            }
        }

        // Real-time filtering
        composeRule.onNodeWithText("搜索书库 (最近阅读)…").performTextInput("青石")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("青石诗选").assertIsDisplayed()
        composeRule.onNodeWithText("墨辙记").assertDoesNotExist()

        // 48dp clear button restores full bookshelf list
        val clearBtn = composeRule.onNodeWithContentDescription("清空")
        clearBtn.assertWidthIsAtLeast(48.dp)
        clearBtn.assertHeightIsAtLeast(48.dp)
        clearBtn.performClick()
        composeRule.waitForIdle()
        assertEquals("", uiState.searchQuery)
        composeRule.onNodeWithText("墨辙记").assertIsDisplayed()
        composeRule.onNodeWithText("青石诗选").assertIsDisplayed()

        // Display condition bookCount > 0 preserved
        uiState = uiState.copy(books = emptyList())
        composeRule.waitForIdle()
        composeRule.onNodeWithText("搜索书库 (最近阅读)…").assertDoesNotExist()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun bookshelfSearchAndSortMenu_renderLightDarkEinkWithNoRippleAndCrispBorder() {
        var darkTheme by mutableStateOf(false)
        var einkMode by mutableStateOf(false)
        var uiState by mutableStateOf(
            BookshelfUiState(
                books = sampleBooks(),
                isLoading = false,
                searchQuery = "墨"
            )
        )
        var observedIndication: Any? = null
        var observedRippleConfig: Any? = "UNSET"

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = darkTheme,
                useDynamicColor = false,
                einkMode = einkMode,
                manageSystemBars = false
            ) {
                observedIndication = LocalIndication.current
                observedRippleConfig = LocalRippleConfiguration.current
                BookshelfScreen(
                    uiState = uiState,
                    onImportClick = {},
                    onOpenBook = {},
                    onSelectHomeTab = {},
                    onToggleLayoutMode = {},
                    onSearchQueryChange = { uiState = uiState.copy(searchQuery = it) },
                    onUpdateSortOrder = { uiState = uiState.copy(sortOrder = it) },
                    onUpdateFilter = {},
                    onUpdateUseDynamicColor = {},
                    onUpdateEinkMode = {},
                    onUpdateTheme = {},
                    onUpdatePageTurnMode = {},
                    onUpdateVolumeKeyPageTurn = {},
                    onUpdateSpoilerFreeMode = {},
                    onUpdateShowPaperTexture = {},
                    onUpdateShowBottomProgressLine = {},
                    onUpdateCleanerEnabled = {},
                    onUpdateMergeBlankLines = {},
                    onUpdateFixHardLineBreaks = {},
                    onUpdateAddCjkSpacing = {},
                    onOpenBookInfo = {},
                    onDismissBookInfo = {},
                    onPickCustomCoverImage = {},
                    onSelectCoverPalette = { _, _ -> },
                    onRequestDeleteBook = {},
                    onConfirmDeleteBook = {},
                    onDismissDeleteDialog = {},
                    onClearError = {}
                )
            }
        }

        // Light theme renders bright paper background
        val lightPixels = composeRule.onRoot().captureToImage().toPixelMap()
        assertTrue(lightPixels[20, lightPixels.height / 2].luminance() > 0.7f)

        // Dark theme renders dark background
        darkTheme = true
        composeRule.waitForIdle()
        val darkPixels = composeRule.onRoot().captureToImage().toPixelMap()
        assertTrue(darkPixels[20, darkPixels.height / 2].luminance() < 0.1f)

        // Open sort menu -> verifies item order, selection callback, and auto-dismiss
        composeRule.onNodeWithContentDescription("排序方式").performClick()
        composeRule.waitForIdle()

        val boundsList = BookshelfSortOrder.entries.map { order ->
            val node = composeRule.onNodeWithText(order.label)
            node.assertIsDisplayed()
            node.getUnclippedBoundsInRoot()
        }
        for (i in 0 until boundsList.lastIndex) {
            assertTrue("Sort menu items must appear in enum order", boundsList[i].top < boundsList[i + 1].top)
        }

        composeRule.onNodeWithText("书名排序").performClick()
        composeRule.waitForIdle()
        assertEquals(BookshelfSortOrder.TITLE, uiState.sortOrder)
        composeRule.onNodeWithText("最近导入").assertDoesNotExist()

        // E-Ink mode: no ripple on clear button + no ripple & 1dp border on DropdownMenu Popup
        darkTheme = false
        einkMode = true
        composeRule.waitForIdle()
        assertSame(InkNoOpIndication, observedIndication)
        assertNull(observedRippleConfig)

        val clearBtn = composeRule.onNodeWithContentDescription("清空")
        val clearBefore = clearBtn.captureToImage().toPixelMap()
        clearBtn.performTouchInput { down(Offset(width / 2f, height / 2f)) }
        composeRule.mainClock.advanceTimeBy(150L)
        composeRule.waitForIdle()
        val clearDuring = clearBtn.captureToImage().toPixelMap()
        assertTrue(
            "E-Ink search clear button must not draw ripple",
            maxPixelDelta(clearBefore, clearDuring) < 0.02f
        )
        clearBtn.performTouchInput { up() }

        composeRule.onNodeWithContentDescription("排序方式").performClick()
        composeRule.waitForIdle()

        val popupPixels = composeRule.onNode(isPopup()).captureToImage().toPixelMap()
        val hasTopBlackBorder = (0 until 12).any { dy ->
            colorDistance(popupPixels[popupPixels.width / 2, dy], EinkOutline) < 0.08f
        }
        assertTrue("Expected crisp EinkOutline border on E-Ink DropdownMenu Popup", hasTopBlackBorder)

        val itemNode = composeRule.onNodeWithText("阅读进度")
        val itemBefore = itemNode.captureToImage().toPixelMap()
        itemNode.performTouchInput { down(Offset(width / 2f, height / 2f)) }
        composeRule.mainClock.advanceTimeBy(150L)
        composeRule.waitForIdle()
        val itemDuring = itemNode.captureToImage().toPixelMap()
        assertTrue(
            "E-Ink DropdownMenuItem must not draw ripple",
            maxPixelDelta(itemBefore, itemDuring) < 0.02f
        )
        itemNode.performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(BookshelfSortOrder.PROGRESS, uiState.sortOrder)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun dropdownMenu_popupIsolatesDeepNightUnderLightHostAndDistinguishesInsideVsOutsideClicks() {
        var expanded by mutableStateOf(true)
        var dismissCount by mutableIntStateOf(0)

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, useDynamicColor = false, einkMode = false, manageSystemBars = false) {
                val palette = ReaderTheme.DEEP_NIGHT.toPalette()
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
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                            Text("锚点")
                            InkDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = {
                                    dismissCount++
                                    expanded = false
                                }
                            ) {
                                Text("静态菜单标题", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                DropdownMenuItem(
                                    text = { Text("选项一") },
                                    onClick = { expanded = false }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Verify DEEP_NIGHT Popup surface stays dark under Light host
        val popupPixels = composeRule.onNode(isPopup()).captureToImage().toPixelMap()
        val popupSample = popupPixels[popupPixels.width / 2, 16]
        assertTrue(
            "DEEP_NIGHT Popup must stay dark under Light host (luminance=${popupSample.luminance()})",
            popupSample.luminance() < 0.15f
        )

        // Clicking inside Popup non-closing area must NOT dismiss
        composeRule.onNodeWithText("静态菜单标题").performClick()
        composeRule.waitForIdle()
        assertEquals(0, dismissCount)
        assertTrue(expanded)

        // Clicking outside Popup via system pointer event triggers Popup outside-touch dismissal
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dm = instrumentation.targetContext.resources.displayMetrics
        // Target center of Activity window (owned by app uid, well outside top-left Popup)
        val outX = dm.widthPixels / 2f
        val outY = dm.heightPixels / 2f
        val downTime = SystemClock.uptimeMillis()
        instrumentation.sendPointerSync(
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, outX, outY, 0)
        )
        instrumentation.sendPointerSync(
            MotionEvent.obtain(downTime, downTime + 20L, MotionEvent.ACTION_UP, outX, outY, 0)
        )
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
    }

    private fun colorDistance(a: Color, b: Color): Float =
        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))

    private fun maxPixelDelta(
        a: androidx.compose.ui.graphics.PixelMap,
        b: androidx.compose.ui.graphics.PixelMap
    ): Float {
        var maxDelta = 0f
        val stepX = (a.width / 8).coerceAtLeast(1)
        val stepY = (a.height / 8).coerceAtLeast(1)
        for (y in 0 until minOf(a.height, b.height) step stepY) {
            for (x in 0 until minOf(a.width, b.width) step stepX) {
                val delta = colorDistance(a[x, y], b[x, y])
                if (delta > maxDelta) maxDelta = delta
            }
        }
        return maxDelta
    }
}
