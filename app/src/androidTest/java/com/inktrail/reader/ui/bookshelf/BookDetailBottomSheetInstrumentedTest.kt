package com.inktrail.reader.ui.bookshelf

import androidx.activity.ComponentActivity
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Density
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.ui.theme.InkTrailTheme
import com.inktrail.reader.ui.theme.LocalInkDesignTokens
import com.inktrail.reader.ui.theme.rememberInkIndication
import com.inktrail.reader.ui.theme.toInkDesignTokens
import com.inktrail.reader.ui.theme.toMaterialColorScheme
import com.inktrail.reader.ui.theme.toPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookDetailBottomSheetInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleBook(coverPath: String? = null): Book = Book(
        id = "b1",
        title = "墨辙记",
        filePath = "/tmp/b1.txt",
        fileSizeBytes = 2048L,
        charsetName = "UTF-8",
        totalChapters = 10,
        currentChapterIndex = 2,
        currentCharOffset = 10,
        coverPath = coverPath,
        lastReadAt = 200L,
        createdAt = 100L
    )

    @Composable
    private fun TestBookshelfHost(
        uiState: BookshelfUiState,
        onOpenBook: (String) -> Unit = {},
        onSelectCoverPalette: (String, Int?) -> Unit = { _, _ -> },
        onRequestDeleteBook: (Book) -> Unit = {},
        onDismissBookInfo: () -> Unit = {}
    ) {
        BookshelfScreen(
            uiState = uiState,
            onImportClick = {},
            onOpenBook = onOpenBook,
            onSelectHomeTab = {},
            onToggleLayoutMode = {},
            onSearchQueryChange = {},
            onUpdateSortOrder = {},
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
            onDismissBookInfo = onDismissBookInfo,
            onPickCustomCoverImage = {},
            onSelectCoverPalette = onSelectCoverPalette,
            onRequestDeleteBook = onRequestDeleteBook,
            onConfirmDeleteBook = {},
            onDismissDeleteDialog = {},
            onClearError = {}
        )
    }

    @Test
    fun bookDetailBottomSheet_lifecycleAndBusinessCallbacks() {
        var uiState by mutableStateOf(
            BookshelfUiState(
                books = listOf(sampleBook()),
                isLoading = false,
                infoBook = null
            )
        )
        var openedBookId: String? = null
        var deleteBookId: String? = null
        var selectedPalette: Pair<String, Int?>? = null
        var dismissCount = 0

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = false,
                useDynamicColor = false,
                einkMode = false,
                manageSystemBars = false
            ) {
                TestBookshelfHost(
                    uiState = uiState,
                    onOpenBook = { openedBookId = it },
                    onSelectCoverPalette = { id, idx ->
                        selectedPalette = id to idx
                        val updated = sampleBook(coverPath = idx?.let { "palette:$it" })
                        uiState = uiState.copy(books = listOf(updated), infoBook = updated)
                    },
                    onRequestDeleteBook = {
                        deleteBookId = it.id
                        uiState = uiState.copy(infoBook = null)
                    },
                    onDismissBookInfo = {
                        dismissCount += 1
                        uiState = uiState.copy(infoBook = null)
                    }
                )
            }
        }

        // Hidden initially when infoBook = null
        composeRule.onNodeWithText("书目档案").assertDoesNotExist()
        composeRule.onNodeWithText("打开阅读").assertDoesNotExist()

        // Show sheet
        uiState = uiState.copy(infoBook = sampleBook())
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(hasText("打开阅读")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("第 3/10 章", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("书目档案").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("UTF-8").assertIsDisplayed()
        composeRule.onNodeWithText("10 章").assertIsDisplayed()
        composeRule.onNodeWithText("移出书架").assertIsDisplayed()
        composeRule.onNodeWithText("打开阅读").assertIsDisplayed()

        // Select a cover palette, then reset to default
        composeRule.onNodeWithText("宣纸米").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("b1" to 0, selectedPalette)

        composeRule.onNodeWithText("恢复默认").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("b1" to null, selectedPalette)

        // Delete action
        composeRule.onNodeWithText("移出书架").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("b1", deleteBookId)

        // Re-open and test Open Book action
        uiState = uiState.copy(infoBook = sampleBook())
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(hasText("打开阅读")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("打开阅读").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
        assertEquals("b1", openedBookId)
        assertNull(uiState.infoBook)
    }

    @Test
    fun bookDetailBottomSheet_dismissesViaScrimBackAndSwipeDown() {
        var uiState by mutableStateOf(
            BookshelfUiState(
                books = listOf(sampleBook()),
                isLoading = false,
                infoBook = sampleBook()
            )
        )
        var dismissCount by mutableIntStateOf(0)

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = false,
                useDynamicColor = false,
                einkMode = false,
                manageSystemBars = false
            ) {
                TestBookshelfHost(
                    uiState = uiState,
                    onDismissBookInfo = {
                        dismissCount += 1
                        uiState = uiState.copy(infoBook = null)
                    }
                )
            }
        }

        // 1. Scrim click dismiss
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(isDialog()).performTouchInput {
            click(Offset(centerX, 24f))
        }
        composeRule.waitUntil(timeoutMillis = 3_000) { dismissCount == 1 }
        assertNull(uiState.infoBook)
        composeRule.onNodeWithText("打开阅读").assertDoesNotExist()

        // 2. Back press dismiss
        uiState = uiState.copy(infoBook = sampleBook())
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(hasText("打开阅读")).fetchSemanticsNodes().isNotEmpty()
        }
        Espresso.pressBack()
        composeRule.waitUntil(timeoutMillis = 3_000) { dismissCount == 2 }
        assertNull(uiState.infoBook)
        composeRule.onNodeWithText("打开阅读").assertDoesNotExist()

        // 3. Drag down dismiss
        uiState = uiState.copy(infoBook = sampleBook())
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(hasText("书目档案")).fetchSemanticsNodes().isNotEmpty()
        }
        val titleBounds = composeRule.onNodeWithText("书目档案").getUnclippedBoundsInRoot()
        composeRule.onNode(isDialog()).performTouchInput {
            val startY = titleBounds.top.toPx()
            swipeDown(startY = startY, endY = bottom - 20f, durationMillis = 250)
        }
        composeRule.waitUntil(timeoutMillis = 3_000) { dismissCount == 3 }
        assertNull(uiState.infoBook)
        composeRule.onNodeWithText("打开阅读").assertDoesNotExist()
    }

    @Test
    fun bookDetailBottomSheet_lightDarkEink_rendersTokensBorderTransparentScrimAndZeroShadow() {
        var darkTheme by mutableStateOf(false)
        var einkMode by mutableStateOf(false)
        val uiState = BookshelfUiState(
            books = emptyList(),
            isLoading = false,
            infoBook = sampleBook()
        )

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = darkTheme,
                useDynamicColor = false,
                einkMode = einkMode,
                manageSystemBars = false
            ) {
                TestBookshelfHost(uiState = uiState)
            }
        }

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(hasText("打开阅读")).fetchSemanticsNodes().isNotEmpty()
        }

        // Light mode: bright sheet container + darkened scrim
        val lightBitmap = composeRule.onNode(isDialog()).captureToImage()
        val lightMap = lightBitmap.toPixelMap()
        val lightScrimSample = lightMap[lightMap.width / 2, 160]
        val lightSheetLum = lightMap[lightMap.width / 2, (lightMap.height * 0.75f).toInt()].luminance()
        assertTrue(
            "Expected darkened scrim in light mode, alpha=${lightScrimSample.alpha}, lum=${lightScrimSample.luminance()}",
            lightScrimSample.alpha > 0.25f && lightScrimSample.luminance() < 0.72f
        )
        assertTrue("Expected bright sheet background in light mode, lum=$lightSheetLum", lightSheetLum > 0.7f)

        // Dark mode: dark sheet container + darkened scrim
        darkTheme = true
        composeRule.waitForIdle()
        val darkBitmap = composeRule.onNode(isDialog()).captureToImage()
        val darkMap = darkBitmap.toPixelMap()
        val darkScrimSample = darkMap[darkMap.width / 2, 160]
        val darkSheetLum = darkMap[darkMap.width / 2, (darkMap.height * 0.75f).toInt()].luminance()
        assertTrue(
            "Expected darkened scrim in dark mode, alpha=${darkScrimSample.alpha}, lum=${darkScrimSample.luminance()}",
            darkScrimSample.alpha > 0.3f && darkScrimSample.luminance() < 0.2f
        )
        assertTrue("Expected dark sheet background in dark mode, lum=$darkSheetLum", darkSheetLum < 0.2f)

        // E-Ink mode: transparent scrim, pure white sheet, 1dp border, 0dp shadow, dark drag handle
        darkTheme = false
        einkMode = true
        composeRule.waitForIdle()
        val einkBitmap = composeRule.onNode(isDialog()).captureToImage()
        val einkMap = einkBitmap.toPixelMap()
        val midX = einkMap.width / 2
        val einkScrimSample = einkMap[midX, 160]
        assertTrue(
            "Expected transparent scrim in E-Ink mode (alpha < 0.02 or pure white host), alpha=${einkScrimSample.alpha}, lum=${einkScrimSample.luminance()}",
            einkScrimSample.alpha < 0.02f || einkScrimSample.luminance() > 0.95f
        )

        // Locate top 1dp border of the sheet above the book title row
        val density = composeRule.density.density
        val titleTopPx = (composeRule.onAllNodes(hasText("墨辙记"))[0].getUnclippedBoundsInRoot().top.value * density).toInt()
        val searchTop = (titleTopPx - (48f * density).toInt()).coerceAtLeast(40)
        var borderY = -1
        for (y in searchTop until titleTopPx) {
            val px = einkMap[midX, y]
            if (px.luminance() < 0.35f) {
                borderY = y
                break
            }
        }
        assertTrue("Expected dark 1dp top border in E-Ink sheet (searchTop=$searchTop..$titleTopPx)", borderY > 0)

        // 0dp shadow: pixels 5..12px above top border must remain transparent or pure white (no gray shadow wash)
        val aboveSamples = ((borderY - 12)..(borderY - 5)).map { y ->
            einkMap[midX, y.coerceAtLeast(0)]
        }
        assertTrue(
            "Expected 0dp shadow above E-Ink sheet border, samples=${aboveSamples.map { it.alpha to it.luminance() }}",
            aboveSamples.all { it.alpha < 0.02f || it.luminance() > 0.95f }
        )

        // Pure white sheet background below drag handle
        val einkSheetLum = einkMap[midX, (einkMap.height * 0.75f).toInt()].luminance()
        assertTrue("Expected pure white E-Ink sheet background, lum=$einkSheetLum", einkSheetLum > 0.95f)

        // Drag handle (dark EinkPrimary bar) within ~6..24dp below top border
        val handleStart = borderY + (6f * density).toInt()
        val handleEnd = borderY + (24f * density).toInt()
        val handleMinLum = (handleStart..handleEnd).minOf { y ->
            einkMap[midX, y.coerceIn(0, einkMap.height - 1)].luminance()
        }
        assertTrue("Expected dark E-Ink drag handle below top border, minLum=$handleMinLum", handleMinLum < 0.25f)
    }

    @Test
    fun bookDetailBottomSheet_deepNightUnderLightHost_isIsolatedFromHostTheme() {
        val deepNightPalette = ReaderTheme.DEEP_NIGHT.toPalette()
        val uiState = BookshelfUiState(
            books = listOf(sampleBook()),
            isLoading = false,
            infoBook = sampleBook()
        )

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = false,
                useDynamicColor = false,
                einkMode = false,
                manageSystemBars = false
            ) {
                CompositionLocalProvider(
                    LocalInkDesignTokens provides deepNightPalette.toInkDesignTokens(),
                    androidx.compose.foundation.LocalIndication provides rememberInkIndication(isEink = false)
                ) {
                    MaterialTheme(colorScheme = deepNightPalette.toMaterialColorScheme()) {
                        CompositionLocalProvider(
                            LocalContentColor provides deepNightPalette.primaryText
                        ) {
                            TestBookshelfHost(uiState = uiState)
                        }
                    }
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(hasText("打开阅读")).fetchSemanticsNodes().isNotEmpty()
        }

        val bitmap = composeRule.onNode(isDialog()).captureToImage()
        val map = bitmap.toPixelMap()
        val sheetLum = map[map.width / 2, (map.height * 0.75f).toInt()].luminance()
        assertTrue(
            "Expected dark DEEP_NIGHT sheet under light host, got luminance=$sheetLum",
            sheetLum < 0.15f
        )
    }

    @Test
    fun bookDetailBottomSheet_largeFontScaleScrollsAndKeepsActionsReachable() {
        val uiState = BookshelfUiState(
            books = listOf(sampleBook()),
            isLoading = false,
            infoBook = sampleBook()
        )
        var opened = false

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = false,
                useDynamicColor = false,
                einkMode = false,
                manageSystemBars = false
            ) {
                val currentDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(currentDensity.density, fontScale = 1.5f)
                ) {
                    TestBookshelfHost(
                        uiState = uiState,
                        onOpenBook = { opened = true }
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(hasText("移出书架")).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("移出书架").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("打开阅读").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(opened)
    }
}
