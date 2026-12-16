package com.inktrail.reader.ui.bookshelf

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.ui.components.InkSnackbar
import com.inktrail.reader.ui.theme.InkNoOpIndication
import com.inktrail.reader.ui.theme.InkTrailTheme
import com.inktrail.reader.ui.theme.LocalInkDesignTokens
import com.inktrail.reader.ui.theme.rememberInkIndication
import com.inktrail.reader.ui.theme.toInkDesignTokens
import com.inktrail.reader.ui.theme.toMaterialColorScheme
import com.inktrail.reader.ui.theme.toPalette
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookshelfSnackbarInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleBook(): Book = Book(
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
    )

    @Composable
    private fun TestBookshelfScreen(
        uiState: BookshelfUiState,
        onClearError: () -> Unit
    ) {
        BookshelfScreen(
            uiState = uiState,
            onImportClick = {},
            onOpenBook = {},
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
            onDismissBookInfo = {},
            onPickCustomCoverImage = {},
            onSelectCoverPalette = { _, _ -> },
            onRequestDeleteBook = {},
            onConfirmDeleteBook = {},
            onDismissDeleteDialog = {},
            onClearError = onClearError
        )
    }

    @Test
    fun bookshelfScreen_errorMessageLifecycle_displaysSurvivesRecompositionAndClearsAfterDismiss() {
        var uiState by mutableStateOf(
            BookshelfUiState(
                books = listOf(sampleBook()),
                isLoading = false,
                errorMessage = null
            )
        )
        var clearCount by mutableIntStateOf(0)

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = false,
                useDynamicColor = false,
                einkMode = false,
                manageSystemBars = false
            ) {
                TestBookshelfScreen(
                    uiState = uiState,
                    onClearError = {
                        clearCount += 1
                        uiState = uiState.copy(errorMessage = null)
                    }
                )
            }
        }

        uiState = uiState.copy(errorMessage = "导入失败：文件格式不支持")
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("导入失败：文件格式不支持"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("导入失败：文件格式不支持").assertIsDisplayed()
        assertEquals(0, clearCount)

        // Trigger unrelated state recomposition while Snackbar is visible
        uiState = uiState.copy(searchQuery = "墨")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("导入失败：文件格式不支持").assertIsDisplayed()

        // Wait for SnackbarDuration.Short auto-dismiss and verify onClearError runs after dismiss
        composeRule.waitUntil(timeoutMillis = 8_000) { clearCount == 1 }
        assertNull(uiState.errorMessage)
        composeRule.onNodeWithText("导入失败：文件格式不支持").assertDoesNotExist()
    }

    @Test
    fun bookshelfScreen_scaffoldLayout_snackbarDoesNotOverlapBottomBarOrFab() {
        val uiState = BookshelfUiState(
            books = listOf(sampleBook()),
            isLoading = false,
            errorMessage = "书架错误提示"
        )

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = false,
                useDynamicColor = false,
                einkMode = false,
                manageSystemBars = false
            ) {
                TestBookshelfScreen(
                    uiState = uiState,
                    onClearError = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("书架错误提示"))
                .fetchSemanticsNodes().isNotEmpty()
        }

        val snackbarBounds = composeRule.onNodeWithText("书架错误提示").getUnclippedBoundsInRoot()
        val fabBounds = composeRule.onNodeWithContentDescription("导入书籍").getUnclippedBoundsInRoot()
        val bottomTabBounds = composeRule.onNodeWithText("设置").getUnclippedBoundsInRoot()

        assertTrue(
            "Expected snackbar bottom (${snackbarBounds.bottom}) above FAB top (${fabBounds.top})",
            snackbarBounds.bottom <= fabBounds.top
        )
        assertTrue(
            "Expected snackbar bottom (${snackbarBounds.bottom}) above BottomBar top (${bottomTabBounds.top})",
            snackbarBounds.bottom <= bottomTabBounds.top
        )
    }

    @Test
    fun inkSnackbar_preservesQueueActionAndDismissSemantics() {
        val snackbarHostState = SnackbarHostState()
        val results = mutableListOf<SnackbarResult>()

        composeRule.setContent {
            val scope = rememberCoroutineScope()
            InkTrailTheme(
                darkTheme = false,
                useDynamicColor = false,
                einkMode = false,
                manageSystemBars = false
            ) {
                LaunchedEffect(Unit) {
                    scope.launch {
                        results += snackbarHostState.showSnackbar(
                            message = "第一条消息",
                            actionLabel = "重试",
                            duration = SnackbarDuration.Indefinite
                        )
                    }
                    scope.launch {
                        results += snackbarHostState.showSnackbar(
                            message = "第二条消息",
                            withDismissAction = true,
                            duration = SnackbarDuration.Indefinite
                        )
                    }
                }
                Scaffold(
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            InkSnackbar(snackbarData = data)
                        }
                    }
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding))
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("第一条消息"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("第二条消息").assertDoesNotExist()
        composeRule.onNodeWithText("重试").performClick()

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("第二条消息"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(listOf(SnackbarResult.ActionPerformed), results)

        composeRule.onNodeWithContentDescription("Dismiss").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) { results.size == 2 }
        assertEquals(
            listOf(SnackbarResult.ActionPerformed, SnackbarResult.Dismissed),
            results
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun inkSnackbar_lightDarkEink_rendersBorderZeroShadowAndNoRipple() {
        var darkTheme by mutableStateOf(false)
        var einkMode by mutableStateOf(false)
        var observedIndication: Any? = null
        var observedRippleConfig: Any? = Unit
        val snackbarHostState = SnackbarHostState()

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = darkTheme,
                useDynamicColor = false,
                einkMode = einkMode,
                manageSystemBars = false
            ) {
                val tokens = LocalInkDesignTokens.current
                LaunchedEffect(Unit) {
                    snackbarHostState.showSnackbar(
                        message = "这是一条用于验证纸墨主题与长文本换行表现的提示消息",
                        actionLabel = "确定",
                        duration = SnackbarDuration.Indefinite
                    )
                }
                Scaffold(
                    containerColor = tokens.windowBg,
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            observedIndication = LocalIndication.current
                            observedRippleConfig = LocalRippleConfiguration.current
                            InkSnackbar(
                                snackbarData = data,
                                modifier = Modifier.testTag("ink_snackbar")
                            )
                        }
                    }
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding))
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("确定"))
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Light mode capture
        val lightBitmap = composeRule.onNodeWithTag("ink_snackbar").captureToImage()
        val lightMap = lightBitmap.toPixelMap()
        val lightCenterLum = lightMap[lightMap.width / 2, lightMap.height / 2].luminance()
        assertTrue("Expected bright cardBg in light mode, got $lightCenterLum", lightCenterLum > 0.7f)

        // Dark mode capture
        darkTheme = true
        composeRule.waitForIdle()
        val darkBitmap = composeRule.onNodeWithTag("ink_snackbar").captureToImage()
        val darkMap = darkBitmap.toPixelMap()
        val darkCenterLum = darkMap[darkMap.width / 2, darkMap.height / 2].luminance()
        assertTrue("Expected dark cardBg in dark mode, got $darkCenterLum", darkCenterLum < 0.25f)

        // E-Ink mode: 1dp border, 0dp shadow (white outside border), NoRipple
        darkTheme = false
        einkMode = true
        composeRule.waitForIdle()
        assertSame(InkNoOpIndication, observedIndication)
        assertNull(observedRippleConfig)

        val rootBitmap = composeRule.onRoot().captureToImage()
        val rootMap = rootBitmap.toPixelMap()
        val snackbarNode = composeRule.onNodeWithTag("ink_snackbar")
        val bounds = snackbarNode.getUnclippedBoundsInRoot()
        val density = composeRule.density.density

        val leftPx = (bounds.left.value * density).toInt()
        val topPx = (bounds.top.value * density).toInt()
        val rightPx = (bounds.right.value * density).toInt()
        val bottomPx = (bounds.bottom.value * density).toInt()
        val padPx = (12f * density).toInt()
        val boxTopPx = topPx + padPx
        val boxBottomPx = bottomPx - padPx
        val midX = (leftPx + rightPx) / 2

        // 1dp border at top/bottom edge of inner Snackbar box (after 12dp outer padding)
        val borderSamples = (boxTopPx - 1..boxTopPx + 2).map { y ->
            rootMap[midX, y.coerceIn(0, rootMap.height - 1)].luminance()
        }
        assertTrue(
            "Expected dark E-Ink 1dp border near y=$boxTopPx, samples=$borderSamples",
            borderSamples.minOrNull()!! < 0.35f
        )

        // 0dp shadow: pixels 4px..10px below inner Snackbar bottom must stay pure white windowBg
        val belowSamples = (boxBottomPx + 4..boxBottomPx + 10).map { y ->
            rootMap[midX, y.coerceIn(0, rootMap.height - 1)].luminance()
        }
        assertTrue(
            "Expected 0dp shadow (pure white windowBg) below E-Ink snackbar, samples=$belowSamples",
            belowSamples.minOrNull()!! > 0.95f
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun inkSnackbar_deepNightUnderLightHost_isIsolatedFromHostTheme() {
        val snackbarHostState = SnackbarHostState()
        val deepNightPalette = ReaderTheme.DEEP_NIGHT.toPalette()

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = false,
                useDynamicColor = false,
                einkMode = false,
                manageSystemBars = false
            ) {
                LaunchedEffect(Unit) {
                    snackbarHostState.showSnackbar(
                        message = "深宵阅读主题下的独立配色提示",
                        duration = SnackbarDuration.Indefinite
                    )
                }
                CompositionLocalProvider(
                    LocalInkDesignTokens provides deepNightPalette.toInkDesignTokens(),
                    LocalIndication provides rememberInkIndication(isEink = false)
                ) {
                    MaterialTheme(colorScheme = deepNightPalette.toMaterialColorScheme()) {
                        CompositionLocalProvider(
                            LocalContentColor provides deepNightPalette.primaryText
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(deepNightPalette.background)
                            ) {
                                SnackbarHost(snackbarHostState) { data ->
                                    InkSnackbar(
                                        snackbarData = data,
                                        modifier = Modifier.testTag("isolated_snackbar")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("深宵阅读主题下的独立配色提示"))
                .fetchSemanticsNodes().isNotEmpty()
        }

        val bitmap = composeRule.onNodeWithTag("isolated_snackbar").captureToImage()
        val map = bitmap.toPixelMap()
        val centerLum = map[map.width / 2, map.height / 2].luminance()
        assertTrue(
            "Expected dark DEEP_NIGHT surface under light host, got luminance=$centerLum",
            centerLum < 0.15f
        )
    }
}
