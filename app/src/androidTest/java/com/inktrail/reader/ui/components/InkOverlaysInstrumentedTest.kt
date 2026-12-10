package com.inktrail.reader.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.ui.theme.EinkBg
import com.inktrail.reader.ui.theme.EinkOutline
import com.inktrail.reader.ui.theme.EinkPrimary
import com.inktrail.reader.ui.theme.EinkSurface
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
class InkOverlaysInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ScopedReaderPaletteHost(
        hostDarkTheme: Boolean = false,
        hostEinkMode: Boolean = false,
        readerTheme: ReaderTheme,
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
                    LocalRippleConfiguration provides resolvedRippleConfig,
                    content = content
                )
            }
        }
    }

    @Test
    fun overlaySurface_paperWhite_usesExpectedBackgroundAndBorder() {
        val palette = ReaderTheme.PAPER_WHITE.toPalette()

        composeRule.setContent {
            ScopedReaderPaletteHost(readerTheme = ReaderTheme.PAPER_WHITE) {
                Box(
                    modifier = Modifier
                        .size(200.dp)
                        .background(palette.background),
                    contentAlignment = Alignment.Center
                ) {
                    InkOverlaySurface(
                        modifier = Modifier
                            .size(140.dp)
                            .testTag("surface_paper"),
                        shape = RoundedCornerShape(0.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        val pixels = composeRule.onNodeWithTag("surface_paper").captureToImage().toPixelMap()
        val center = pixels[pixels.width / 2, pixels.height / 2]
        assertColorNear(palette.surface, center, tolerance = 0.04f)
        // Top-edge pixel should reflect the 0.8dp divider border blended onto surface
        val topEdge = pixels[pixels.width / 2, 0]
        assertTrue(
            "Expected visible border on top edge vs center (center=$center, edge=$topEdge)",
            colorDistance(center, topEdge) > 0.02f
        )
    }

    @Test
    fun overlaySurface_deepNightUnderLightHost_neverLeaksHostLightSurface() {
        val palette = ReaderTheme.DEEP_NIGHT.toPalette()

        composeRule.setContent {
            ScopedReaderPaletteHost(
                hostDarkTheme = false,
                hostEinkMode = false,
                readerTheme = ReaderTheme.DEEP_NIGHT
            ) {
                Box(
                    modifier = Modifier
                        .size(200.dp)
                        .background(palette.background),
                    contentAlignment = Alignment.Center
                ) {
                    InkOverlaySurface(
                        modifier = Modifier
                            .size(140.dp)
                            .testTag("surface_night"),
                        shape = RoundedCornerShape(0.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        val pixels = composeRule.onNodeWithTag("surface_night").captureToImage().toPixelMap()
        val center = pixels[pixels.width / 2, pixels.height / 2]
        assertColorNear(palette.surface, center, tolerance = 0.04f)
        assertTrue("DEEP_NIGHT surface must stay dark (luminance=${center.luminance()})", center.luminance() < 0.15f)
    }

    @Test
    fun overlaySurface_eink_hasOneDpBorderAndZeroShadow() {
        composeRule.setContent {
            ScopedReaderPaletteHost(readerTheme = ReaderTheme.E_INK) {
                Box(
                    modifier = Modifier
                        .size(220.dp)
                        .background(EinkBg)
                        .testTag("eink_container"),
                    contentAlignment = Alignment.Center
                ) {
                    InkOverlaySurface(
                        modifier = Modifier
                            .size(140.dp)
                            .testTag("surface_eink"),
                        shape = RoundedCornerShape(0.dp),
                        // Explicitly pass non-zero elevation to verify E-Ink enforces 0.dp shadow
                        shadowElevation = 12.dp
                    ) {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        val surfacePixels = composeRule.onNodeWithTag("surface_eink").captureToImage().toPixelMap()
        val center = surfacePixels[surfacePixels.width / 2, surfacePixels.height / 2]
        assertColorNear(EinkSurface, center, tolerance = 0.02f)

        val borderPixel = surfacePixels[surfacePixels.width / 2, 0]
        assertColorNear(EinkOutline, borderPixel, tolerance = 0.05f)

        // Check pixels immediately outside the surface inside the container: must be pure white (zero shadow)
        val containerPixels = composeRule.onNodeWithTag("eink_container").captureToImage().toPixelMap()
        val outerSample = containerPixels[containerPixels.width / 2, 12]
        assertColorNear(EinkBg, outerSample, tolerance = 0.02f)
    }

    @Test
    fun overlayHeader_closeButtonMeets48dpAndFiresOnceWithAccessibility() {
        var closeCount by mutableIntStateOf(0)

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, einkMode = false, manageSystemBars = false) {
                InkOverlaySurface {
                    InkOverlayHeader(
                        title = "全书关键词检索",
                        subtitle = "共 120 章",
                        closeContentDescription = "关闭搜索",
                        onClose = { closeCount++ }
                    )
                }
            }
        }

        val closeNode = composeRule.onNodeWithContentDescription("关闭搜索")
        closeNode.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        closeNode.assertWidthIsAtLeast(48.dp)
        closeNode.assertHeightIsAtLeast(48.dp)

        val bounds = closeNode.getUnclippedBoundsInRoot()
        assertTrue("Width must be >= 48dp", (bounds.right - bounds.left) >= 48.dp)
        assertTrue("Height must be >= 48dp", (bounds.bottom - bounds.top) >= 48.dp)

        closeNode.performClick()
        composeRule.waitForIdle()
        assertEquals(1, closeCount)
    }

    @Test
    fun overlayHeader_withoutCloseCallback_omitsCloseButtonAndKeepsNoClickSemantics() {
        composeRule.setContent {
            InkTrailTheme(darkTheme = false, einkMode = false, manageSystemBars = false) {
                InkOverlaySurface {
                    InkOverlayHeader(
                        title = "只读标题",
                        subtitle = "副标题",
                        closeContentDescription = "关闭测试",
                        onClose = null
                    )
                }
            }
        }

        composeRule.onNodeWithText("只读标题").assertExists()
        composeRule.onNodeWithText("副标题").assertExists()
        composeRule.onNodeWithContentDescription("关闭测试").assertDoesNotExist()
    }

    @Test
    fun sheetDragHandle_adaptsAcrossPaperDarkAndEink() {
        var activeTheme by mutableStateOf(ReaderTheme.PAPER_WHITE)

        composeRule.setContent {
            ScopedReaderPaletteHost(readerTheme = activeTheme) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .background(LocalInkDesignTokens.current.cardBg)
                ) {
                    InkSheetDragHandle(
                        modifier = Modifier.testTag("drag_handle")
                    )
                }
            }
        }

        // Paper White: handle is distinct from surface
        val paperPixels = composeRule.onNodeWithTag("drag_handle").captureToImage().toPixelMap()
        val paperHandle = paperPixels[paperPixels.width / 2, paperPixels.height / 2]
        val paperBg = paperPixels[4, paperPixels.height / 2]
        assertTrue("Paper handle must contrast with background", colorDistance(paperHandle, paperBg) > 0.08f)

        // Deep Night: handle stays lighter than dark background
        activeTheme = ReaderTheme.DEEP_NIGHT
        composeRule.waitForIdle()
        val darkPixels = composeRule.onNodeWithTag("drag_handle").captureToImage().toPixelMap()
        val darkHandle = darkPixels[darkPixels.width / 2, darkPixels.height / 2]
        val darkBg = darkPixels[4, darkPixels.height / 2]
        assertTrue("Dark handle must be brighter than dark surface", darkHandle.luminance() > darkBg.luminance())

        // E-Ink: handle is crisp black EinkPrimary
        activeTheme = ReaderTheme.E_INK
        composeRule.waitForIdle()
        val einkPixels = composeRule.onNodeWithTag("drag_handle").captureToImage().toPixelMap()
        val einkHandle = einkPixels[einkPixels.width / 2, einkPixels.height / 2]
        assertColorNear(EinkPrimary, einkHandle, tolerance = 0.04f)
    }

    @Test
    fun searchField_updatesClearsAndProvides48dpClearButton() {
        var query by mutableStateOf("")

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, einkMode = false, manageSystemBars = false) {
                InkSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "搜索书名…",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .testTag("search_field")
                )
            }
        }

        composeRule.onNodeWithText("搜索书名…").assertExists()
        composeRule.onNodeWithTag("search_field").performTextInput("墨辙")
        composeRule.waitForIdle()
        assertEquals("墨辙", query)

        val clearButton = composeRule.onNode(hasContentDescription("清空"))
        clearButton.assertWidthIsAtLeast(48.dp)
        clearButton.assertHeightIsAtLeast(48.dp)
        clearButton.performClick()
        composeRule.waitForIdle()
        assertEquals("", query)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun searchField_eink_usesEinkBorderAndNoRipple() {
        var query by mutableStateOf("测试")
        var observedIndication: Any? = null
        var observedRippleConfig: Any? = "UNSET"

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, einkMode = true, manageSystemBars = false) {
                observedIndication = LocalIndication.current
                observedRippleConfig = LocalRippleConfiguration.current
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EinkBg)
                        .padding(16.dp)
                ) {
                    InkSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "搜索…",
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("eink_search")
                    )
                }
            }
        }

        composeRule.waitForIdle()
        assertSame(InkNoOpIndication, observedIndication)
        assertNull(observedRippleConfig)

        val searchPixels = composeRule.onNodeWithTag("eink_search").captureToImage().toPixelMap()
        val topBorderSamples = (0 until 12).map { dy -> searchPixels[searchPixels.width / 2, dy] }
        assertTrue(
            "Expected crisp EinkOutline border pixel along top edge of InkSearchField",
            topBorderSamples.any { pixel -> colorDistance(pixel, EinkOutline) < 0.08f }
        )

        val clearBtn = composeRule.onNodeWithContentDescription("清空")
        val beforePress = clearBtn.captureToImage().toPixelMap()
        clearBtn.performTouchInput {
            down(Offset(width / 2f, height / 2f))
        }
        composeRule.mainClock.advanceTimeBy(150L)
        composeRule.waitForIdle()
        val duringPress = clearBtn.captureToImage().toPixelMap()
        assertTrue(
            "E-Ink clear button must not draw ripple during press",
            maxPixelDelta(beforePress, duringPress) < 0.02f
        )
        clearBtn.performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals("", query)
    }

    @Test
    fun searchField_disabled_blocksInputClearAndExposesDisabledSemantics() {
        var query by mutableStateOf("初始")

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, einkMode = false, manageSystemBars = false) {
                InkSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "搜索…",
                    enabled = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .testTag("disabled_search")
                )
            }
        }

        composeRule.onNodeWithTag("disabled_search").assertIsNotEnabled()
        val clearBtn = composeRule.onNodeWithContentDescription("清空")
        clearBtn.assertIsNotEnabled()
        clearBtn.performClick()
        composeRule.waitForIdle()
        assertEquals("初始", query)
    }

    @Test
    fun overlayScrim_matchesPaperDarkAndEinkColors() {
        var eink by mutableStateOf(false)
        var dark by mutableStateOf(false)

        composeRule.setContent {
            InkTrailTheme(darkTheme = dark, einkMode = eink, manageSystemBars = false) {
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .background(Color.White)
                ) {
                    InkOverlayScrim(
                        modifier = Modifier.testTag("scrim")
                    )
                }
            }
        }

        // Light: 38% black over white -> ~0.62 RGB
        val lightPixels = composeRule.onNodeWithTag("scrim").captureToImage().toPixelMap()
        val lightSample = lightPixels[lightPixels.width / 2, lightPixels.height / 2]
        assertColorNear(Color(0.62f, 0.62f, 0.62f, 1f), lightSample, tolerance = 0.04f)

        // Dark: 48% black over white -> ~0.52 RGB
        dark = true
        composeRule.waitForIdle()
        val darkPixels = composeRule.onNodeWithTag("scrim").captureToImage().toPixelMap()
        val darkSample = darkPixels[darkPixels.width / 2, darkPixels.height / 2]
        assertColorNear(Color(0.52f, 0.52f, 0.52f, 1f), darkSample, tolerance = 0.04f)

        // E-Ink: Transparent over white -> pure white
        eink = true
        dark = false
        composeRule.waitForIdle()
        val einkPixels = composeRule.onNodeWithTag("scrim").captureToImage().toPixelMap()
        val einkSample = einkPixels[einkPixels.width / 2, einkPixels.height / 2]
        assertColorNear(Color.White, einkSample, tolerance = 0.02f)
    }

    private fun assertColorNear(expected: Color, actual: Color, tolerance: Float) {
        assertTrue(
            "Expected $expected within $tolerance, got $actual",
            abs(expected.red - actual.red) <= tolerance &&
                abs(expected.green - actual.green) <= tolerance &&
                abs(expected.blue - actual.blue) <= tolerance
        )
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
