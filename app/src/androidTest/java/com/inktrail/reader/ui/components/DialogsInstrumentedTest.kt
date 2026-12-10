package com.inktrail.reader.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.down
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inktrail.reader.domain.model.HighlightRange
import com.inktrail.reader.domain.model.ImportProgress
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.ui.bookshelf.DeleteBookConfirmDialog
import com.inktrail.reader.ui.bookshelf.ImportProgressDialog
import com.inktrail.reader.ui.reader.TextSelectionState
import com.inktrail.reader.ui.reader.components.AddNoteForSelectionDialog
import com.inktrail.reader.ui.reader.components.EditAnnotationDialog
import com.inktrail.reader.ui.theme.EinkOutline
import com.inktrail.reader.ui.theme.HighlightAmber
import com.inktrail.reader.ui.theme.HighlightSky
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
class DialogsInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ReaderDialogHost(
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
    fun addNoteDialog_displaysSwatchesExposeRadioSemantics48dpAndSavesOrDismisses() {
        var savedColor: Long? = null
        var savedNote: String? = null
        var dismissCount by mutableIntStateOf(0)

        composeRule.setContent {
            ReaderDialogHost(readerTheme = ReaderTheme.PAPER_WHITE) {
                AddNoteForSelectionDialog(
                    selection = TextSelectionState(0, 0, 12, "青石巷口墨迹未干。"),
                    palette = ReaderTheme.PAPER_WHITE.toPalette(),
                    onSaveHighlightWithNote = { color, note ->
                        savedColor = color
                        savedNote = note
                    },
                    onDismiss = { dismissCount++ }
                )
            }
        }

        composeRule.onNodeWithText("写想法与批注").assertIsDisplayed()
        composeRule.onNodeWithText("青石巷口墨迹未干。").assertIsDisplayed()

        listOf("暖黄", "浅绿", "晴蓝", "绯粉").forEach { label ->
            val swatch = composeRule.onNodeWithContentDescription(label)
            swatch.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            swatch.assertWidthIsAtLeast(48.dp)
            swatch.assertHeightIsAtLeast(48.dp)
        }

        composeRule.onNodeWithContentDescription("暖黄").assertIsSelected()
        composeRule.onNodeWithContentDescription("晴蓝").assertIsNotSelected()

        composeRule.onNodeWithContentDescription("晴蓝").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("晴蓝").assertIsSelected()
        composeRule.onNodeWithContentDescription("暖黄").assertIsNotSelected()

        composeRule.onNodeWithText("批注内容").performTextInput("  重要伏笔  ")
        composeRule.onNodeWithText("保存批注").performClick()
        composeRule.waitForIdle()

        assertEquals(HighlightSky, savedColor)
        assertEquals("重要伏笔", savedNote)

        composeRule.onNodeWithText("取消").performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
    }

    @Test
    fun editAnnotationDialog_updatesDeletesAndDismisses() {
        var savedNote: String? = "UNSET"
        var deleteCount by mutableIntStateOf(0)
        var dismissCount by mutableIntStateOf(0)

        composeRule.setContent {
            ReaderDialogHost(readerTheme = ReaderTheme.PAPER_WHITE) {
                EditAnnotationDialog(
                    annotation = HighlightRange(
                        id = 7L,
                        bookId = "b1",
                        chapterIndex = 1,
                        startOffset = 0,
                        endOffset = 10,
                        colorHex = HighlightAmber,
                        selectedText = "长风破浪会有时。",
                        noteContent = "原笔记"
                    ),
                    palette = ReaderTheme.PAPER_WHITE.toPalette(),
                    onSaveNote = { savedNote = it },
                    onDeleteAnnotation = { deleteCount++ },
                    onDismiss = { dismissCount++ }
                )
            }
        }

        composeRule.onNodeWithText("查看 / 编辑批注").assertIsDisplayed()
        composeRule.onNodeWithText("长风破浪会有时。").assertIsDisplayed()
        composeRule.onNodeWithText("原笔记").performTextInput("补充")
        composeRule.onNodeWithText("保存").performClick()
        composeRule.waitForIdle()
        assertTrue(savedNote?.contains("原笔记") == true)

        composeRule.onNodeWithText("删除该条标注").performClick()
        composeRule.waitForIdle()
        assertEquals(1, deleteCount)

        composeRule.onNodeWithText("关闭").performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
    }

    @Test
    fun importProgressDialog_ignoresBackAndOutsideTap() {
        var progress by mutableStateOf<ImportProgress>(ImportProgress.IndexingChapters)

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, einkMode = true, manageSystemBars = false) {
                ImportProgressDialog(progress = progress)
            }
        }

        composeRule.onNodeWithText("导入本地 TXT").assertIsDisplayed()
        composeRule.onNodeWithText("正在流式扫描章节索引…").assertIsDisplayed()

        // Press system Back -> must NOT dismiss
        Espresso.pressBackUnconditionally()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("导入本地 TXT").assertIsDisplayed()

        // Tap outside dialog -> must NOT dismiss
        composeRule.onNode(isDialog()).performTouchInput {
            down(Offset(-20f, -20f))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("导入本地 TXT").assertIsDisplayed()

        // E-Ink dialog border check
        val dialogPixels = composeRule.onNode(isDialog()).captureToImage().toPixelMap()
        val hasTopBlackBorder = (0 until 12).any { dy ->
            colorDistance(dialogPixels[dialogPixels.width / 2, dy], EinkOutline) < 0.08f
        }
        assertTrue("Expected crisp EinkOutline border on E-Ink ImportProgressDialog", hasTopBlackBorder)

        // Progress stage updates normally
        progress = ImportProgress.SavingToDatabase
        composeRule.waitForIdle()
        composeRule.onNodeWithText("正在写入离线书库…").assertIsDisplayed()
    }

    @Test
    fun deleteBookConfirmDialog_triggersConfirmAndCancel() {
        var confirmCount by mutableIntStateOf(0)
        var dismissCount by mutableIntStateOf(0)

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, einkMode = false, manageSystemBars = false) {
                DeleteBookConfirmDialog(
                    bookTitle = "墨辙测试集",
                    onConfirm = { confirmCount++ },
                    onDismiss = { dismissCount++ }
                )
            }
        }

        composeRule.onNodeWithText("移出书架").assertIsDisplayed()
        composeRule.onNodeWithText("确认移除").performClick()
        composeRule.waitForIdle()
        assertEquals(1, confirmCount)

        composeRule.onNodeWithText("取消").performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun dialogWindows_isolateDeepNightUnderLightHostAndEnforceEinkBorderNoRipple() {
        var readerTheme by mutableStateOf(ReaderTheme.DEEP_NIGHT)
        var hostEink by mutableStateOf(false)
        var observedIndication: Any? = null
        var observedRippleConfig: Any? = "UNSET"

        composeRule.setContent {
            ReaderDialogHost(
                hostDarkTheme = false,
                hostEinkMode = hostEink,
                readerTheme = readerTheme
            ) {
                EditAnnotationDialog(
                    annotation = HighlightRange(
                        id = 1L,
                        bookId = "b1",
                        chapterIndex = 0,
                        startOffset = 0,
                        endOffset = 5,
                        colorHex = HighlightAmber,
                        selectedText = "示例正文"
                    ),
                    palette = readerTheme.toPalette(forceEink = hostEink),
                    onSaveNote = {},
                    onDeleteAnnotation = {},
                    onDismiss = {
                        // Also capture locals inside dialog composition scope
                    }
                )
                observedIndication = LocalIndication.current
                observedRippleConfig = LocalRippleConfiguration.current
            }
        }

        // Light Host + DEEP_NIGHT Dialog Window must stay dark
        val nightPixels = composeRule.onNode(isDialog()).captureToImage().toPixelMap()
        val nightBgSample = nightPixels[nightPixels.width / 2, 16]
        assertTrue(
            "DEEP_NIGHT dialog surface must stay dark under light host (luminance=${nightBgSample.luminance()})",
            nightBgSample.luminance() < 0.15f
        )

        // Switch to E-Ink -> 1dp crisp black border and zero ripple on button press
        readerTheme = ReaderTheme.E_INK
        hostEink = true
        composeRule.waitForIdle()
        assertSame(InkNoOpIndication, observedIndication)
        assertNull(observedRippleConfig)

        val einkPixels = composeRule.onNode(isDialog()).captureToImage().toPixelMap()
        val hasTopBlackBorder = (0 until 12).any { dy ->
            colorDistance(einkPixels[einkPixels.width / 2, dy], EinkOutline) < 0.08f
        }
        assertTrue("Expected crisp EinkOutline border on E-Ink dialog", hasTopBlackBorder)

        val closeBtn = composeRule.onNodeWithText("关闭")
        val beforePress = closeBtn.captureToImage().toPixelMap()
        closeBtn.performTouchInput { down(Offset(width / 2f, height / 2f)) }
        composeRule.mainClock.advanceTimeBy(150L)
        composeRule.waitForIdle()
        val duringPress = closeBtn.captureToImage().toPixelMap()
        assertTrue(
            "E-Ink dialog button must not draw ripple during press",
            maxPixelDelta(beforePress, duringPress) < 0.02f
        )
        closeBtn.performTouchInput { up() }
    }

    @Test
    fun addNoteDialog_longTextAndLargeFontScale_keepsActionButtonsVisible() {
        val longQuote = "长段引文测试。".repeat(30)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = 1.6f)
            ) {
                ReaderDialogHost(readerTheme = ReaderTheme.PAPER_WHITE) {
                    AddNoteForSelectionDialog(
                        selection = TextSelectionState(0, 0, longQuote.length, longQuote),
                        palette = ReaderTheme.PAPER_WHITE.toPalette(),
                        onSaveHighlightWithNote = { _, _ -> },
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("保存批注").assertIsDisplayed()
        composeRule.onNodeWithText("取消").assertIsDisplayed()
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
