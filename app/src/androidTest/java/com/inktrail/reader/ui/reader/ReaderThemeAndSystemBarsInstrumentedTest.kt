package com.inktrail.reader.ui.reader

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.WindowCompat
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.inktrail.reader.data.local.prefs.ReaderPreferencesDataStore
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.model.PageSlice
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.ui.components.InkActionRow
import com.inktrail.reader.ui.components.InkBoxedGroup
import com.inktrail.reader.ui.components.InkButtonTier
import com.inktrail.reader.ui.components.InkTieredButton
import com.inktrail.reader.ui.theme.EinkBg
import com.inktrail.reader.ui.theme.EinkOutline
import com.inktrail.reader.ui.theme.InkDesignTokens
import com.inktrail.reader.ui.theme.InkNightBg
import com.inktrail.reader.ui.theme.InkNightOutline
import com.inktrail.reader.ui.theme.InkNightSurface
import com.inktrail.reader.ui.theme.InkNoOpIndication
import com.inktrail.reader.ui.theme.InkOutline
import com.inktrail.reader.ui.theme.InkPaperSurface
import com.inktrail.reader.ui.theme.InkTrailTheme
import com.inktrail.reader.ui.theme.LocalInkDesignTokens
import com.inktrail.reader.ui.theme.toPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

@RunWith(AndroidJUnit4::class)
class ReaderThemeAndSystemBarsInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun readerSystemBarsTrackThemePolarityAndRestoreOnExitWithoutHostClobbering() {
        var inReader by mutableStateOf(false)
        var uiState by mutableStateOf(sampleReaderUiState(ReaderPreferences(theme = ReaderTheme.DEEP_NIGHT)))
        var hostDynamicColor by mutableStateOf(false)

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = false,
                useDynamicColor = hostDynamicColor,
                einkMode = uiState.preferences.einkMode,
                manageSystemBars = !inReader
            ) {
                if (inReader) {
                    SampleReaderScreen(uiState = uiState)
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Text("Bookshelf Host")
                    }
                }
            }
        }

        composeRule.waitForIdle()
        assertSystemBars(expectLightStatus = true, expectLightNav = true)

        // Enter dark reader (DEEP_NIGHT) -> status and navigation bars must switch to dark-canvas icons
        composeRule.runOnUiThread { inReader = true }
        composeRule.waitForIdle()
        assertSystemBars(
            expectLightStatus = false,
            expectLightNav = false,
            expectContrastEnforced = false
        )

        // Trigger parent InkTrailTheme recomposition -> reader bars must NOT be overwritten by Light host
        composeRule.runOnUiThread { hostDynamicColor = true }
        composeRule.waitForIdle()
        assertSystemBars(
            expectLightStatus = false,
            expectLightNav = false,
            expectContrastEnforced = false
        )

        // Switch reader paper theme to light PAPER_WHITE -> bars immediately flip back to dark icons
        composeRule.runOnUiThread {
            uiState = uiState.copy(preferences = uiState.preferences.copy(theme = ReaderTheme.PAPER_WHITE))
        }
        composeRule.waitForIdle()
        assertSystemBars(
            expectLightStatus = true,
            expectLightNav = true,
            expectContrastEnforced = false
        )

        // Switch to OLED_BLACK, then turn on global E-Ink mode (preserving OLED_BLACK preference)
        composeRule.runOnUiThread {
            uiState = uiState.copy(preferences = uiState.preferences.copy(theme = ReaderTheme.OLED_BLACK))
        }
        composeRule.waitForIdle()
        assertSystemBars(
            expectLightStatus = false,
            expectLightNav = false,
            expectContrastEnforced = false
        )

        composeRule.runOnUiThread {
            uiState = uiState.copy(
                preferences = uiState.preferences.copy(einkMode = true),
                activePanel = ReaderPanel.TYPOGRAPHY_SETTINGS
            )
        }
        composeRule.waitForIdle()
        assertSystemBars(
            expectLightStatus = true,
            expectLightNav = true,
            expectContrastEnforced = false
        )
        assertEquals(ReaderTheme.OLED_BLACK, uiState.preferences.preferredPaperTheme)
        composeRule.onNodeWithText("阅读纸色（墨水屏全局模式已启用，关闭后恢复「纯黑省电」）")
            .assertExists()

        // Exit reader back to bookshelf host -> global bar polarity must restore cleanly
        composeRule.runOnUiThread {
            uiState = uiState.copy(
                preferences = uiState.preferences.copy(einkMode = false),
                activePanel = ReaderPanel.NONE
            )
            inReader = false
        }
        composeRule.waitForIdle()
        assertSystemBars(expectLightStatus = true, expectLightNav = true)
    }

    @Test
    fun darkReaderSearchButtonTracksEnabledAndDisabledSemanticState() {
        var uiState by mutableStateOf(
            sampleReaderUiState(ReaderPreferences(theme = ReaderTheme.DEEP_NIGHT)).copy(
                activePanel = ReaderPanel.SEARCH_SHEET,
                searchQuery = ""
            )
        )

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, manageSystemBars = false) {
                SampleReaderScreen(uiState = uiState)
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("全书关键词检索").assertExists()
        composeRule.onNode(hasText("搜索") and hasClickAction()).assertIsNotEnabled()

        composeRule.runOnUiThread {
            uiState = uiState.copy(searchQuery = "墨辙")
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasText("搜索") and hasClickAction()).assertIsEnabled()
    }

    @Test
    fun fileBackedDataStorePreservesLegacyMaterialYouAndPaperThemeAcrossEinkToggle() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storeFile = File(context.cacheDir, "datastore_phase1_${UUID.randomUUID()}.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { storeFile }
            )
            dataStore.edit { prefs ->
                prefs[booleanPreferencesKey("use_dynamic_color")] = true
                prefs[stringPreferencesKey("theme_name")] = ReaderTheme.PARCHMENT.name
            }

            val repository = ReaderPreferencesDataStore(dataStore)
            val initial = repository.preferences.first()
            assertTrue(initial.useDynamicColor)
            assertEquals(ReaderTheme.PARCHMENT, initial.preferredPaperTheme)

            repository.updateEinkMode(true)
            val withEink = repository.preferences.first()
            assertTrue(withEink.einkMode)
            assertEquals(ReaderTheme.E_INK, withEink.resolvedReaderTheme)
            assertEquals(ReaderTheme.PARCHMENT, withEink.preferredPaperTheme)

            repository.updateEinkMode(false)
            val restored = repository.preferences.first()
            assertFalse(restored.einkMode)
            assertEquals(ReaderTheme.PARCHMENT, restored.resolvedReaderTheme)
            assertTrue(restored.useDynamicColor)
        } finally {
            scope.cancel()
            storeFile.delete()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun readerScopeBridgesDesignTokensAcrossHostPolarityAndGlobalEinkWithoutLeaks() {
        var hostDarkTheme by mutableStateOf(false)
        var inReader by mutableStateOf(true)
        var uiState by mutableStateOf(
            sampleReaderUiState(ReaderPreferences(theme = ReaderTheme.DEEP_NIGHT)).copy(
                activePanel = ReaderPanel.TYPOGRAPHY_SETTINGS
            )
        )
        var hostTokens: InkDesignTokens? = null
        var insideHostIndication: Indication? = null

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = hostDarkTheme,
                useDynamicColor = false,
                einkMode = uiState.preferences.einkMode,
                manageSystemBars = false
            ) {
                hostTokens = LocalInkDesignTokens.current
                insideHostIndication = LocalIndication.current
                if (inReader) {
                    SampleReaderScreen(uiState = uiState)
                } else {
                    InkBoxedGroup(sectionTitle = "Host Group") {
                        Text("Host Body")
                    }
                }
            }
        }

        // Light Host + DEEP_NIGHT Reader -> Sheet / Reader tokens stay dark, never leak host Light
        composeRule.waitForIdle()
        assertEquals(InkPaperSurface, hostTokens?.cardBg)
        assertEquals(InkOutline, hostTokens?.borderColor)
        assertDarkCanvasPixels("Light host + DEEP_NIGHT reader")

        // Light Host + OLED_BLACK Reader
        composeRule.runOnUiThread {
            uiState = uiState.copy(preferences = uiState.preferences.copy(theme = ReaderTheme.OLED_BLACK))
        }
        composeRule.waitForIdle()
        assertDarkCanvasPixels("Light host + OLED_BLACK reader")

        // Dark Host + PAPER_WHITE Reader -> Canvas & Sheet remain bright paper, never leak host Night
        composeRule.runOnUiThread {
            hostDarkTheme = true
            uiState = uiState.copy(preferences = uiState.preferences.copy(theme = ReaderTheme.PAPER_WHITE))
        }
        composeRule.waitForIdle()
        assertEquals(InkNightBg, hostTokens?.windowBg)
        assertEquals(InkNightSurface, hostTokens?.cardBg)
        assertEquals(InkNightOutline, hostTokens?.borderColor)
        assertLightCanvasPixels("Dark host + PAPER_WHITE reader")

        // Dark Host + PARCHMENT Reader
        composeRule.runOnUiThread {
            uiState = uiState.copy(preferences = uiState.preferences.copy(theme = ReaderTheme.PARCHMENT))
        }
        composeRule.waitForIdle()
        assertLightCanvasPixels("Dark host + PARCHMENT reader")

        // E-Ink Reader -> Pure white background and zero leaks
        composeRule.runOnUiThread {
            uiState = uiState.copy(
                preferences = uiState.preferences.copy(einkMode = true),
                activePanel = ReaderPanel.NONE
            )
        }
        composeRule.waitForIdle()
        assertSame(InkNoOpIndication, insideHostIndication)
        assertTrue(hostTokens?.isEink == true)
        assertEquals(EinkOutline, hostTokens?.borderColor)
        assertEquals(EinkBg, hostTokens?.windowBg)

        // Exit Reader back to Host -> Host tokens & Dark theme remain intact when E-Ink turns off
        composeRule.runOnUiThread {
            inReader = false
            uiState = uiState.copy(preferences = uiState.preferences.copy(einkMode = false))
        }
        composeRule.waitForIdle()
        assertFalse(hostTokens?.isEink == true)
        assertEquals(InkNightSurface, hostTokens?.cardBg)
        assertNotEquals(InkNoOpIndication, insideHostIndication)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun einkIndicationSuppressesRippleGloballyAndInLocalReaderModeWhilePreservingNormalClicks() {
        var hostEink by mutableStateOf(false)
        var inReader by mutableStateOf(false)
        var readerTheme by mutableStateOf(ReaderTheme.OLED_BLACK)
        var readerEink by mutableStateOf(false)

        var observedHostIndication: Indication? = null
        var observedHostRippleConfig: RippleConfiguration? = RippleConfiguration()
        var observedTokens: InkDesignTokens? = null
        var hostClickCount by mutableIntStateOf(0)
        var readerBackClickCount by mutableIntStateOf(0)
        var readerRemoveClickCount by mutableIntStateOf(0)

        composeRule.setContent {
            InkTrailTheme(
                darkTheme = false,
                useDynamicColor = false,
                einkMode = hostEink,
                manageSystemBars = false
            ) {
                observedHostIndication = LocalIndication.current
                observedHostRippleConfig = LocalRippleConfiguration.current
                if (inReader) {
                    SampleReaderScreen(
                        uiState = sampleReaderUiState(
                            ReaderPreferences(
                                theme = readerTheme,
                                einkMode = readerEink
                            )
                        ).copy(isFileMissing = true, errorMessage = "测试本地 E-Ink 触发"),
                        onBack = { readerBackClickCount++ },
                        onRemoveMissingBook = { readerRemoveClickCount++ }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        observedTokens = LocalInkDesignTokens.current
                        InkActionRow(
                            title = "测试点击行",
                            onClick = { hostClickCount++ }
                        )
                        InkTieredButton(
                            label = "测试按钮",
                            tier = InkButtonTier.SECONDARY,
                            onClick = { hostClickCount++ }
                        )
                    }
                }
            }
        }

        // 1. Non-E-Ink Host: real Ripple pixels are drawn while pressed & click fires on release
        composeRule.waitForIdle()
        assertNotEquals(InkNoOpIndication, observedHostIndication)
        assertNotNull(observedHostRippleConfig)
        assertFalse(observedTokens?.isEink == true)

        assertPressDrawsVisualRipple(
            node = composeRule.onNodeWithText("测试按钮"),
            contextLabel = "Non-E-Ink host button"
        )
        assertEquals(1, hostClickCount)

        // 2. Global E-Ink: LocalIndication == InkNoOpIndication, RippleConfig == null, ZERO press pixel delta
        composeRule.runOnUiThread { hostEink = true }
        composeRule.waitForIdle()
        assertSame(InkNoOpIndication, observedHostIndication)
        assertNull(observedHostRippleConfig)
        assertTrue(observedTokens?.isEink == true)

        assertPressDrawsNoRipple(
            node = composeRule.onNodeWithText("测试按钮"),
            contextLabel = "Global E-Ink host button"
        )
        assertEquals(2, hostClickCount)

        // 3. Non-E-Ink Host + Local E-Ink ReaderScreen: inspect CompositionLocalMap & pixels INSIDE ReaderScreen
        // Note: Host keeps non-E-Ink (hostEink = false), while ReaderScreen locally receives einkMode = true
        // (resolvedReaderTheme -> E_INK even when preferred paper is OLED_BLACK).
        composeRule.runOnUiThread {
            hostEink = false
            readerTheme = ReaderTheme.OLED_BLACK
            readerEink = true
            inReader = true
        }
        composeRule.waitForIdle()
        assertNotEquals(InkNoOpIndication, observedHostIndication)
        assertNotNull(observedHostRippleConfig)

        val readerButtonNode = composeRule.onNodeWithText("返回书架")
        val readerSecondaryNode = composeRule.onNodeWithText("移除失效记录")
        val readerLocals = readCompositionLocals(readerButtonNode)
        assertSame(InkNoOpIndication, readerLocals[LocalIndication])
        assertNull(readerLocals[LocalRippleConfiguration])
        assertTrue(readerLocals[LocalInkDesignTokens].isEink)

        assertPressDrawsNoRipple(
            node = readerButtonNode,
            contextLabel = "Local E-Ink ReaderScreen primary button"
        )
        assertEquals(1, readerBackClickCount)
        assertPressDrawsNoRipple(
            node = readerSecondaryNode,
            contextLabel = "Local E-Ink ReaderScreen secondary button"
        )
        assertEquals(1, readerRemoveClickCount)
        assertLightCanvasPixels("Non-E-Ink host + local E-Ink reader", includeSheetBand = false)

        // Contrast inside same ReaderScreen: disabling Reader einkMode (PAPER_WHITE) re-enables Ripple internally
        composeRule.runOnUiThread {
            readerTheme = ReaderTheme.PAPER_WHITE
            readerEink = false
        }
        composeRule.waitForIdle()
        val paperLocals = readCompositionLocals(composeRule.onNodeWithText("移除失效记录"))
        assertNotEquals(InkNoOpIndication, paperLocals[LocalIndication])
        assertNotNull(paperLocals[LocalRippleConfiguration])
        assertFalse(paperLocals[LocalInkDesignTokens].isEink)
        assertPressDrawsVisualRipple(
            node = composeRule.onNodeWithText("移除失效记录"),
            contextLabel = "Local PAPER_WHITE ReaderScreen secondary button"
        )
        assertEquals(2, readerRemoveClickCount)

        // Restore local E-Ink inside ReaderScreen right before exiting back to Non-E-Ink Host
        composeRule.runOnUiThread {
            readerTheme = ReaderTheme.OLED_BLACK
            readerEink = true
        }
        composeRule.waitForIdle()
        assertSame(InkNoOpIndication, readCompositionLocals(composeRule.onNodeWithText("返回书架"))[LocalIndication])

        // 4. Exit Local E-Ink ReaderScreen -> Host restores normal visual Ripple on press
        composeRule.runOnUiThread { inReader = false }
        composeRule.waitForIdle()
        assertNotEquals(InkNoOpIndication, observedHostIndication)
        assertNotNull(observedHostRippleConfig)
        assertPressDrawsVisualRipple(
            node = composeRule.onNodeWithText("测试按钮"),
            contextLabel = "Host button after exiting local E-Ink ReaderScreen"
        )
        assertEquals(3, hostClickCount)
    }

    private fun readCompositionLocals(node: SemanticsNodeInteraction): CompositionLocalMap {
        val layoutInfo = node.fetchSemanticsNode().layoutInfo
        val getter = layoutInfo.javaClass.getMethod("getCompositionLocalMap")
        return getter.invoke(layoutInfo) as CompositionLocalMap
    }

    private fun assertPressDrawsVisualRipple(
        node: SemanticsNodeInteraction,
        contextLabel: String
    ) {
        composeRule.waitForIdle()
        Thread.sleep(60L)
        val before = node.captureToImage().toPixelMap()
        var stats = PixelDiffStats(0, 0f)
        try {
            node.performTouchInput { down(center) }
            val deadlineNanos = System.nanoTime() + 650_000_000L
            while (System.nanoTime() < deadlineNanos) {
                composeRule.mainClock.advanceTimeBy(45L)
                composeRule.waitForIdle()
                Thread.sleep(35L)
                val pressed = node.captureToImage().toPixelMap()
                stats = comparePixelMaps(before, pressed)
                if (stats.changedPixels >= 20 && stats.maxChannelDelta >= 0.03f) {
                    break
                }
            }
            assertTrue(
                "$contextLabel expected visible ripple while pressed, but diff was changedPixels=${stats.changedPixels}, maxDelta=${stats.maxChannelDelta}",
                stats.changedPixels >= 20 && stats.maxChannelDelta >= 0.03f
            )
        } finally {
            node.performTouchInput { up() }
            composeRule.waitForIdle()
        }
    }

    private fun assertPressDrawsNoRipple(
        node: SemanticsNodeInteraction,
        contextLabel: String
    ) {
        composeRule.waitForIdle()
        Thread.sleep(60L)
        val before = node.captureToImage().toPixelMap()
        try {
            node.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(160L)
            composeRule.waitForIdle()
            Thread.sleep(200L)
            composeRule.waitForIdle()
            val pressed = node.captureToImage().toPixelMap()
            val stats = comparePixelMaps(before, pressed)
            assertEquals(
                "$contextLabel expected zero visual ripple pixels while pressed, but diff was changedPixels=${stats.changedPixels}, maxDelta=${stats.maxChannelDelta}",
                0,
                stats.changedPixels
            )
        } finally {
            node.performTouchInput { up() }
            composeRule.waitForIdle()
        }
    }

    private data class PixelDiffStats(
        val changedPixels: Int,
        val maxChannelDelta: Float
    )

    private fun comparePixelMaps(before: PixelMap, after: PixelMap): PixelDiffStats {
        assertEquals(before.width, after.width)
        assertEquals(before.height, after.height)
        var changed = 0
        var maxDelta = 0f
        for (y in 0 until before.height) {
            for (x in 0 until before.width) {
                val c1 = before[x, y]
                val c2 = after[x, y]
                val delta = max(
                    abs(c1.red - c2.red),
                    max(abs(c1.green - c2.green), abs(c1.blue - c2.blue))
                )
                if (delta > maxDelta) {
                    maxDelta = delta
                }
                if (delta > 0.015f) {
                    changed++
                }
            }
        }
        return PixelDiffStats(changedPixels = changed, maxChannelDelta = maxDelta)
    }

    private fun assertDarkCanvasPixels(contextLabel: String, includeSheetBand: Boolean = true) {
        val canvasLum = sampleBandLuminance(0.22f)
        assertTrue(
            "$contextLabel expected dark canvas luminance < 0.20 but was $canvasLum",
            canvasLum < 0.20
        )
        if (includeSheetBand) {
            val sheetLum = sampleBandLuminance(0.75f)
            assertTrue(
                "$contextLabel expected dark sheet luminance < 0.25 but was $sheetLum",
                sheetLum < 0.25
            )
        }
    }

    private fun assertLightCanvasPixels(contextLabel: String, includeSheetBand: Boolean = true) {
        val canvasLum = sampleBandLuminance(0.22f)
        // With TypographySettingsSheet unified to palette.scrim (38% black in light themes),
        // linear luminance of PAPER_WHITE/PARCHMENT under scrim is ~0.27–0.32 (vs <0.02 if dark host leaks).
        val minCanvasLum = if (includeSheetBand) 0.25 else 0.70
        assertTrue(
            "$contextLabel expected light canvas luminance > $minCanvasLum but was $canvasLum",
            canvasLum > minCanvasLum
        )
        if (includeSheetBand) {
            val sheetLum = sampleBandLuminance(0.75f)
            assertTrue(
                "$contextLabel expected light sheet luminance > 0.60 but was $sheetLum",
                sheetLum > 0.60
            )
        }
    }

    private fun sampleBandLuminance(yFraction: Float): Double {
        val pixelMap = composeRule.onRoot().captureToImage().toPixelMap()
        val y = (pixelMap.height * yFraction).toInt().coerceIn(0, pixelMap.height - 1)
        val xStart = (pixelMap.width * 0.3f).toInt()
        val xEnd = (pixelMap.width * 0.7f).toInt()
        var total = 0.0
        var count = 0
        for (x in xStart..xEnd step 16) {
            val c = pixelMap[x, y]
            fun linear(ch: Float): Double {
                val d = ch.toDouble()
                return if (d <= 0.04045) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
            }
            total += 0.2126 * linear(c.red) + 0.7152 * linear(c.green) + 0.0722 * linear(c.blue)
            count++
        }
        return if (count > 0) total / count else 0.0
    }

    private fun assertSystemBars(
        expectLightStatus: Boolean,
        expectLightNav: Boolean,
        expectContrastEnforced: Boolean? = null
    ) {
        composeRule.runOnIdle {
            val activity = composeRule.activity
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            assertEquals(
                "Unexpected light status bars state",
                expectLightStatus,
                controller.isAppearanceLightStatusBars
            )
            assertEquals(
                "Unexpected light navigation bars state",
                expectLightNav,
                controller.isAppearanceLightNavigationBars
            )
            if (expectContrastEnforced != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                assertEquals(
                    "Unexpected isNavigationBarContrastEnforced state",
                    expectContrastEnforced,
                    window.isNavigationBarContrastEnforced
                )
            }
        }
    }

    private fun sampleReaderUiState(preferences: ReaderPreferences): ReaderUiState {
        val sampleText = "墨辙测试正文内容，用于验证主题切换与系统栏同步。"
        val chapter = Chapter(1L, "b-theme-ui", 0, "第一章 纸墨缘起", 0L, 120L)
        return ReaderUiState(
            book = Book(
                id = "b-theme-ui",
                title = "纸墨测试集",
                filePath = "/tmp/b-theme-ui.txt",
                fileSizeBytes = 120L,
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
            preferences = preferences,
            isLoading = false
        )
    }

    @Composable
    private fun SampleReaderScreen(
        uiState: ReaderUiState,
        onBack: () -> Unit = {},
        onRemoveMissingBook: () -> Unit = {}
    ) {
        ReaderScreen(
            uiState = uiState,
            onBack = onBack,
            onRemoveMissingBook = onRemoveMissingBook,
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
}
