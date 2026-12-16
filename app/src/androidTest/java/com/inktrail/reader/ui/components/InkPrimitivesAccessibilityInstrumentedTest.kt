package com.inktrail.reader.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.ui.reader.SliderDraftCommitter
import com.inktrail.reader.ui.theme.InkOutline
import com.inktrail.reader.ui.theme.InkTrailTheme
import com.inktrail.reader.ui.theme.toPalette
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InkPrimitivesAccessibilityInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun actionRowAndIndependentTrailingButtonDistinguishClicksAndEnabledState() {
        var rowEnabled by mutableStateOf(true)
        var resetEnabled by mutableStateOf(true)
        var rowClicks by mutableIntStateOf(0)
        var resetClicks by mutableIntStateOf(0)

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, einkMode = false, manageSystemBars = false) {
                InkBoxedGroup(sectionTitle = "书籍封面") {
                    InkActionRow(
                        title = "更换自定义封面图片",
                        subtitle = "支持导入本地图片",
                        icon = Icons.Outlined.Image,
                        enabled = rowEnabled,
                        onClick = { rowClicks++ },
                        trailing = {
                            InkTieredButton(
                                label = "恢复默认",
                                leadingIcon = Icons.Outlined.RestartAlt,
                                tier = InkButtonTier.SECONDARY,
                                enabled = resetEnabled,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                onClick = { resetClicks++ }
                            )
                        }
                    )
                    InkGroupDivider(InkOutline, 16.dp)
                    InkActionRow(
                        title = "文本编码",
                        trailing = { Text("UTF-8") }
                    )
                    InkGroupDivider(insetStart = 16.dp)
                    InkActionRow(
                        title = "版本信息",
                        subtitle = "只读展示行",
                        enabled = false,
                        onClick = null,
                        trailing = { Text("v1.2") }
                    )
                }
            }
        }

        val rowNode = composeRule.onNode(
            hasText("更换自定义封面图片") and hasClickAction()
        )
        val resetNode = composeRule.onNode(hasText("恢复默认") and hasClickAction())

        rowNode
            .assertIsEnabled()
            .assertHeightIsAtLeast(48.dp)
            .assert(hasRole(Role.Button))
        resetNode
            .assertIsEnabled()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .assert(hasRole(Role.Button))

        // Static InkActionRow: >= 48dp height, merged text/trailing, NO Button/ClickAction/Disabled semantics
        val staticCodingRow = composeRule.onNodeWithText("文本编码")
        staticCodingRow
            .assertHeightIsAtLeast(48.dp)
            .assert(hasText("UTF-8"))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Disabled))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Role))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))

        // Even if enabled = false is passed with onClick = null, static row must NOT expose Disabled semantics
        composeRule.onNodeWithText("版本信息")
            .assertHeightIsAtLeast(48.dp)
            .assert(hasText("只读展示行"))
            .assert(hasText("v1.2"))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Disabled))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Role))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))

        // Tap left half of ActionRow -> only rowClicks increments
        rowNode.performTouchInput {
            down(androidx.compose.ui.geometry.Offset(x = left + 24f, y = centerY))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, rowClicks)
        assertEquals(0, resetClicks)

        // Tap independent trailing button -> only resetClicks increments
        resetNode.performClick()
        composeRule.waitForIdle()
        assertEquals(1, rowClicks)
        assertEquals(1, resetClicks)

        // Disable trailing button only -> row still fires, trailing button does not
        composeRule.runOnUiThread { resetEnabled = false }
        composeRule.waitForIdle()
        resetNode.assertIsNotEnabled()
        resetNode.performClick()
        rowNode.performTouchInput {
            down(androidx.compose.ui.geometry.Offset(x = left + 24f, y = centerY))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(2, rowClicks)
        assertEquals(1, resetClicks)

        // Disable outer ActionRow -> row exposes disabled and drops clicks
        composeRule.runOnUiThread { rowEnabled = false }
        composeRule.waitForIdle()
        rowNode.assertIsNotEnabled()
        rowNode.performTouchInput {
            down(androidx.compose.ui.geometry.Offset(x = left + 24f, y = centerY))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(2, rowClicks)
    }

    @Test
    fun switchRowExposesSingleToggleableNodeTogglesOncePerTapAndHonorsDisabledState() {
        var checked by mutableStateOf(false)
        var enabled by mutableStateOf(true)
        var toggles by mutableIntStateOf(0)

        composeRule.setContent {
            InkTrailTheme(darkTheme = true, einkMode = false, manageSystemBars = false) {
                InkBoxedGroup(sectionTitle = "阅读偏好") {
                    InkSwitchRow(
                        title = "防剧透过滤",
                        subtitle = "隐藏后续章节批注",
                        icon = Icons.Outlined.Shield,
                        checked = checked,
                        enabled = enabled,
                        onCheckedChange = { next ->
                            checked = next
                            toggles++
                        }
                    )
                }
            }
        }

        // Exactly ONE toggleable node across the entire row + embedded visual Switch
        composeRule.onAllNodes(isToggleable()).fetchSemanticsNodes().also { nodes ->
            assertEquals("Expected single toggleable Switch node per InkSwitchRow", 1, nodes.size)
        }
        val switchNode = composeRule.onNode(isToggleable())
        switchNode
            .assertIsEnabled()
            .assertIsOff()
            .assertHeightIsAtLeast(48.dp)
            .assert(hasRole(Role.Switch))
            .assert(hasText("防剧透过滤"))

        // Tap near the left edge (title/icon) -> toggles ONCE
        switchNode.performTouchInput {
            down(androidx.compose.ui.geometry.Offset(x = left + 28f, y = centerY))
            up()
        }
        composeRule.waitForIdle()
        switchNode.assertIsOn()
        assertEquals(1, toggles)

        // Tap near the right edge directly over the visual Switch -> still toggles ONLY ONCE
        switchNode.performTouchInput {
            down(androidx.compose.ui.geometry.Offset(x = right - 28f, y = centerY))
            up()
        }
        composeRule.waitForIdle()
        switchNode.assertIsOff()
        assertEquals(2, toggles)

        // Disable switch row -> disabled semantics exposed and taps anywhere do not toggle
        composeRule.runOnUiThread { enabled = false }
        composeRule.waitForIdle()
        switchNode.assertIsNotEnabled()
        switchNode.performClick()
        switchNode.performTouchInput {
            down(androidx.compose.ui.geometry.Offset(x = right - 28f, y = centerY))
            up()
        }
        composeRule.waitForIdle()
        switchNode.assertIsOff()
        assertEquals(2, toggles)
    }

    @Test
    fun switchRowProvidesClearDarkAndEinkThumbContrastForCheckedUncheckedAndDisabledStates() {
        var isEink by mutableStateOf(false)
        var isChecked by mutableStateOf(false)
        var isEnabled by mutableStateOf(true)

        composeRule.setContent {
            val palette = if (isEink) ReaderTheme.E_INK.toPalette() else ReaderTheme.DEEP_NIGHT.toPalette()
            InkTrailTheme(darkTheme = !isEink, einkMode = isEink, manageSystemBars = false) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.background)
                        .padding(16.dp)
                ) {
                    InkSwitchRow(
                        title = "开关视觉校验",
                        checked = isChecked,
                        enabled = isEnabled,
                        titleColor = palette.primaryText,
                        subtitleColor = palette.secondaryText,
                        accentColor = palette.accent,
                        onAccentColor = palette.onAccent,
                        surfaceColor = palette.surface,
                        borderColor = palette.divider,
                        disabledContainerColor = palette.disabledContainer,
                        disabledContentColor = palette.disabledContent,
                        disabledSubtitleColor = palette.disabledContent,
                        onCheckedChange = {}
                    )
                }
            }
        }

        val switchNode = composeRule.onNode(isToggleable())
        composeRule.waitForIdle()
        val darkUncheckedRange = sampleTrailingSwitchLuminanceRange(switchNode.captureToImage().toPixelMap())
        assertTrue(
            "DEEP_NIGHT unchecked switch should show visible thumb contrast against dark track, got range=$darkUncheckedRange",
            darkUncheckedRange > 0.20f
        )

        composeRule.runOnUiThread { isChecked = true }
        composeRule.waitForIdle()
        val darkCheckedRange = sampleTrailingSwitchLuminanceRange(switchNode.captureToImage().toPixelMap())
        assertTrue(
            "DEEP_NIGHT checked switch should contrast onAccent thumb against accent track, got range=$darkCheckedRange",
            darkCheckedRange > 0.30f
        )

        composeRule.runOnUiThread { isEnabled = false }
        composeRule.waitForIdle()
        val darkDisabledImg = switchNode.captureToImage().toPixelMap()
        composeRule.runOnUiThread { isEnabled = true }
        composeRule.waitForIdle()
        val darkEnabledImg = switchNode.captureToImage().toPixelMap()
        assertTrue(
            "DEEP_NIGHT disabled switch must be visually distinct from enabled switch",
            countDifferentPixels(darkEnabledImg, darkDisabledImg) > 40
        )

        // E-Ink high contrast B&W
        composeRule.runOnUiThread {
            isEink = true
            isEnabled = true
            isChecked = true
        }
        composeRule.waitForIdle()
        val einkCheckedRange = sampleTrailingSwitchLuminanceRange(switchNode.captureToImage().toPixelMap())
        assertTrue(
            "E-Ink checked switch must span crisp black-and-white luminance, got range=$einkCheckedRange",
            einkCheckedRange > 0.85f
        )
    }

    @Test
    fun filterPillsExposeSelectionDisabledState48dpTouchTargetsAndZeroNeighborOverlap() {
        var selectedFilter by mutableStateOf("全部")
        var unreadEnabled by mutableStateOf(true)
        var allClicks by mutableIntStateOf(0)
        var readingClicks by mutableIntStateOf(0)
        var unreadClicks by mutableIntStateOf(0)

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, einkMode = false, manageSystemBars = false) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InkFilterPill(
                        label = "全部",
                        selected = selectedFilter == "全部",
                        onClick = {
                            selectedFilter = "全部"
                            allClicks++
                        }
                    )
                    InkFilterPill(
                        label = "在读",
                        selected = selectedFilter == "在读",
                        onClick = {
                            selectedFilter = "在读"
                            readingClicks++
                        }
                    )
                    InkFilterPill(
                        label = "未读",
                        selected = selectedFilter == "未读",
                        enabled = unreadEnabled,
                        onClick = {
                            selectedFilter = "未读"
                            unreadClicks++
                        }
                    )
                }
            }
        }

        val allNode = composeRule.onNodeWithText("全部")
        val readingNode = composeRule.onNodeWithText("在读")
        val unreadNode = composeRule.onNodeWithText("未读")

        listOf(allNode, readingNode, unreadNode).forEach { node ->
            node
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
                .assert(hasRole(Role.Tab))
        }

        allNode.assertIsSelected()
        readingNode.assertIsNotSelected()

        val allBounds = allNode.getBoundsInRoot()
        val readingBounds = readingNode.getBoundsInRoot()
        val unreadBounds = unreadNode.getBoundsInRoot()
        assertFalse("Adjacent InkFilterPills must not overlap", rectsOverlap(allBounds, readingBounds))
        assertFalse("Adjacent InkFilterPills must not overlap", rectsOverlap(readingBounds, unreadBounds))

        // Clicking outer top cushion of "在读" selects ONLY "在读"
        readingNode.performTouchInput {
            down(androidx.compose.ui.geometry.Offset(x = centerX, y = top + 2f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(0, allClicks)
        assertEquals(1, readingClicks)
        readingNode.assertIsSelected()
        allNode.assertIsNotSelected()

        // Disabling "未读" exposes disabled semantics and drops clicks
        composeRule.runOnUiThread { unreadEnabled = false }
        composeRule.waitForIdle()
        unreadNode.assertIsNotEnabled()
        unreadNode.performClick()
        composeRule.waitForIdle()
        assertEquals(0, unreadClicks)
        assertEquals("在读", selectedFilter)
    }

    @Test
    fun ghostIconButtonsExposeContentDescription48dpTargetsAndNonOverlappingAdjacentClicks() {
        var sortEnabled by mutableStateOf(true)
        var einkMode by mutableStateOf(true)
        var sortClicks by mutableIntStateOf(0)
        var gridClicks by mutableIntStateOf(0)

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, einkMode = einkMode, manageSystemBars = false) {
                Box(
                    modifier = Modifier
                        .background(com.inktrail.reader.ui.theme.LocalInkDesignTokens.current.windowBg)
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        InkGhostIconButton(
                            icon = Icons.AutoMirrored.Outlined.Sort,
                            contentDescription = "排序方式",
                            enabled = sortEnabled,
                            onClick = { sortClicks++ }
                        )
                        InkGhostIconButton(
                            icon = Icons.Outlined.GridView,
                            contentDescription = "切换视图",
                            active = true,
                            onClick = { gridClicks++ }
                        )
                    }
                }
            }
        }

        val sortNode = composeRule.onNodeWithContentDescription("排序方式")
        val gridNode = composeRule.onNodeWithContentDescription("切换视图")

        sortNode
            .assertIsEnabled()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assert(hasRole(Role.Button))
        gridNode
            .assertIsEnabled()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assert(hasRole(Role.Button))

        // Verify the visual E-Ink circle retains 1:1 aspect ratio inside its 48dp touch cushion
        val einkCirclePixels = sortNode.captureToImage().toPixelMap()
        var minX = einkCirclePixels.width
        var maxX = -1
        var minY = einkCirclePixels.height
        var maxY = -1
        for (y in 0 until einkCirclePixels.height) {
            for (x in 0 until einkCirclePixels.width) {
                val p = einkCirclePixels[x, y]
                if (p.red < 0.9f && p.green < 0.9f && p.blue < 0.9f) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val drawnWidth = maxX - minX + 1
        val drawnHeight = maxY - minY + 1
        assertTrue(
            "E-Ink circle border must keep 1:1 circular proportions inside 48dp target, got ${drawnWidth}x${drawnHeight}",
            abs(drawnWidth - drawnHeight) <= 3 && drawnWidth < einkCirclePixels.width - 6
        )

        composeRule.runOnUiThread { einkMode = false }
        composeRule.waitForIdle()

        assertFalse(
            "Adjacent 48dp InkGhostIconButtons with 2dp spacing must not overlap",
            rectsOverlap(sortNode.getBoundsInRoot(), gridNode.getBoundsInRoot())
        )

        // Click inner right edge of Sort & inner left edge of Grid -> strict ownership
        sortNode.performTouchInput {
            down(androidx.compose.ui.geometry.Offset(x = right - 2f, y = centerY))
            up()
        }
        gridNode.performTouchInput {
            down(androidx.compose.ui.geometry.Offset(x = left + 2f, y = centerY))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, sortClicks)
        assertEquals(1, gridClicks)

        composeRule.runOnUiThread { sortEnabled = false }
        composeRule.waitForIdle()
        sortNode.assertIsNotEnabled()
        sortNode.performClick()
        composeRule.waitForIdle()
        assertEquals(1, sortClicks)
    }

    @Test
    fun tieredButtonsKeepWeightFillDisabledSemanticsAnd48dpTouchHeight() {
        var primaryEnabled by mutableStateOf(true)
        var primaryClicks by mutableIntStateOf(0)
        var secondaryClicks by mutableIntStateOf(0)

        composeRule.setContent {
            InkTrailTheme(darkTheme = false, einkMode = false, manageSystemBars = false) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    InkTieredButton(
                        label = "移出书架",
                        tier = InkButtonTier.SECONDARY,
                        onClick = { secondaryClicks++ },
                        modifier = Modifier.weight(1f)
                    )
                    InkTieredButton(
                        label = "打开阅读",
                        tier = InkButtonTier.PRIMARY,
                        enabled = primaryEnabled,
                        onClick = { primaryClicks++ },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        val secondaryNode = composeRule.onNodeWithText("移出书架")
        val primaryNode = composeRule.onNodeWithText("打开阅读")

        secondaryNode.assertHeightIsAtLeast(48.dp).assert(hasRole(Role.Button))
        primaryNode.assertIsEnabled().assertHeightIsAtLeast(48.dp).assert(hasRole(Role.Button))

        // Width stretches across weight(1f) cleanly rather than collapsing to wrap_content
        assertTrue(
            "Weighted InkTieredButton must stretch cleanly; width=${primaryNode.getBoundsInRoot().let { it.right - it.left }}",
            (primaryNode.getBoundsInRoot().right - primaryNode.getBoundsInRoot().left) >= 120.dp
        )

        primaryNode.performTouchInput {
            down(Offset(x = centerX, y = top + 2f))
            up()
        }
        secondaryNode.performClick()
        composeRule.waitForIdle()
        assertEquals(1, primaryClicks)
        assertEquals(1, secondaryClicks)

        composeRule.runOnUiThread { primaryEnabled = false }
        composeRule.waitForIdle()
        primaryNode.assertIsNotEnabled()
        primaryNode.performClick()
        composeRule.waitForIdle()
        assertEquals(1, primaryClicks)
    }

    @Test
    fun inkSliderExposesRangeStepsCommitsOnSetProgressPreservesDragPreviewAndBlocksWhenDisabled() {
        var persistedValue by mutableFloatStateOf(18f)
        var sliderValue by mutableFloatStateOf(18f)
        var sliderEnabled by mutableStateOf(true)
        var previewChanges by mutableIntStateOf(0)
        var commitCount by mutableIntStateOf(0)
        var cancelCount by mutableIntStateOf(0)

        composeRule.setContent {
            val palette = ReaderTheme.PAPER_WHITE.toPalette()
            InkTrailTheme(darkTheme = false, einkMode = false, manageSystemBars = false) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    InkSlider(
                        value = sliderValue,
                        onValueChange = { next ->
                            sliderValue = next
                            previewChanges++
                        },
                        onValueChangeFinished = {
                            persistedValue = sliderValue
                            commitCount++
                        },
                        onValueChangeCancelled = {
                            sliderValue = persistedValue
                            cancelCount++
                        },
                        valueRange = ReaderPreferences.MIN_FONT_SIZE_SP..ReaderPreferences.MAX_FONT_SIZE_SP,
                        steps = (ReaderPreferences.MAX_FONT_SIZE_SP - ReaderPreferences.MIN_FONT_SIZE_SP).toInt() - 1,
                        enabled = sliderEnabled,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.inactiveTrack,
                        thumbBorderColor = palette.surface,
                        contentDescription = "正文字号",
                        stateDescription = "${sliderValue.toInt()} sp"
                    )
                }
            }
        }

        val sliderNode = composeRule.onNode(
            hasContentDescription("正文字号") and SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
        )
        sliderNode
            .assertIsEnabled()
            .assertHeightIsAtLeast(48.dp)
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    ProgressBarRangeInfo(
                        current = 18f,
                        range = ReaderPreferences.MIN_FONT_SIZE_SP..ReaderPreferences.MAX_FONT_SIZE_SP,
                        steps = 15
                    )
                )
            )
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "18 sp"))

        // Non-finite inputs (NaN / +Infinity / -Infinity) must fail safely with zero callbacks
        listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { invalid ->
            var acceptedInvalid = true
            val prevBeforeInvalid = previewChanges
            sliderNode.performSemanticsAction(SemanticsActions.SetProgress) { action ->
                acceptedInvalid = action(invalid)
            }
            composeRule.waitForIdle()
            assertFalse("Non-finite SetProgress($invalid) must return false", acceptedInvalid)
            assertEquals(18f, sliderValue, 0.01f)
            assertEquals(18f, persistedValue, 0.01f)
            assertEquals(prevBeforeInvalid, previewChanges)
            assertEquals(0, commitCount)
            assertEquals(0, cancelCount)
        }

        // Accessibility adjustment snaps to step and commits once without intermediate spam
        sliderNode.performSemanticsAction(SemanticsActions.SetProgress) { action ->
            action(22.4f)
        }
        composeRule.waitForIdle()
        assertEquals(22f, sliderValue, 0.01f)
        assertEquals(22f, persistedValue, 0.01f)
        assertEquals(1, commitCount)
        sliderNode.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "22 sp"))

        // Out-of-bounds SetProgress clamps safely to MIN and MAX
        sliderNode.performSemanticsAction(SemanticsActions.SetProgress) { action -> action(5f) }
        composeRule.waitForIdle()
        assertEquals(ReaderPreferences.MIN_FONT_SIZE_SP, sliderValue, 0.01f)
        assertEquals(ReaderPreferences.MIN_FONT_SIZE_SP, persistedValue, 0.01f)
        assertEquals(2, commitCount)

        sliderNode.performSemanticsAction(SemanticsActions.SetProgress) { action -> action(99f) }
        composeRule.waitForIdle()
        assertEquals(ReaderPreferences.MAX_FONT_SIZE_SP, sliderValue, 0.01f)
        assertEquals(ReaderPreferences.MAX_FONT_SIZE_SP, persistedValue, 0.01f)
        assertEquals(3, commitCount)

        // Touch drag emits multiple preview updates before a SINGLE commit at drag end
        val prevPreviewCount = previewChanges
        sliderNode.performTouchInput {
            down(Offset(x = right - 40f, y = centerY))
            moveBy(Offset(x = -120f, y = 0f))
            moveBy(Offset(x = -120f, y = 0f))
            up()
        }
        composeRule.waitForIdle()
        assertTrue("Drag should produce preview callbacks", previewChanges > prevPreviewCount)
        assertEquals("Drag should commit once on release", 4, commitCount)
        assertEquals(0, cancelCount)
        assertEquals(sliderValue, persistedValue, 0.01f)

        // Disable slider -> exposes disabled state, blocks both touch and accessibility adjustment
        composeRule.runOnUiThread { sliderEnabled = false }
        composeRule.waitForIdle()
        sliderNode.assertIsNotEnabled()
        val lockedValue = sliderValue
        val lockedCommits = commitCount

        var accepted = true
        sliderNode.performSemanticsAction(SemanticsActions.SetProgress) { action ->
            accepted = action(15f)
        }
        sliderNode.performTouchInput { swipeRight() }
        composeRule.waitForIdle()

        assertFalse("Disabled slider must reject SetProgress", accepted)
        assertEquals(lockedValue, sliderValue, 0.01f)
        assertEquals(lockedCommits, commitCount)
        assertEquals(0, cancelCount)
    }

    @Test
    fun inkSliderDistinguishesDragCancelDisabledInterruptAndLegacyNoCancelFromNormalCommit() {
        var persistedValue by mutableFloatStateOf(20f)
        var sliderValue by mutableFloatStateOf(20f)
        var enabled by mutableStateOf(true)
        var includeCancelCallback by mutableStateOf(true)
        var previewCount by mutableIntStateOf(0)
        var finishCount by mutableIntStateOf(0)
        var cancelCount by mutableIntStateOf(0)

        composeRule.setContent {
            val palette = ReaderTheme.PAPER_WHITE.toPalette()
            InkTrailTheme(darkTheme = false, einkMode = false, manageSystemBars = false) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    InkSlider(
                        value = sliderValue,
                        onValueChange = { next ->
                            sliderValue = next
                            previewCount++
                        },
                        onValueChangeFinished = {
                            persistedValue = sliderValue
                            finishCount++
                        },
                        onValueChangeCancelled = if (includeCancelCallback) {
                            {
                                sliderValue = persistedValue
                                cancelCount++
                            }
                        } else {
                            null
                        },
                        valueRange = ReaderPreferences.MIN_FONT_SIZE_SP..ReaderPreferences.MAX_FONT_SIZE_SP,
                        steps = 15,
                        enabled = enabled,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.inactiveTrack,
                        thumbBorderColor = palette.surface,
                        contentDescription = "字号取消测试"
                    )
                }
            }
        }

        val sliderNode = composeRule.onNodeWithContentDescription("字号取消测试")
        composeRule.waitForIdle()

        // 1. Real gesture cancel: produces preview, calls cancel ONCE, never commits
        sliderNode.performTouchInput {
            down(Offset(x = left + 40f, y = centerY))
            moveBy(Offset(x = 180f, y = 0f))
        }
        composeRule.waitForIdle()
        assertTrue("Expected preview update during drag", previewCount > 0)
        assertEquals(0, finishCount)
        assertEquals(0, cancelCount)

        sliderNode.performTouchInput { cancel() }
        composeRule.waitForIdle()
        assertEquals("Drag cancel must invoke onValueChangeCancelled once", 1, cancelCount)
        assertEquals("Drag cancel must never invoke onValueChangeFinished", 0, finishCount)
        assertEquals(20f, sliderValue, 0.01f)
        assertEquals(20f, persistedValue, 0.01f)

        // 2. Legacy caller with null onValueChangeCancelled: cancel must NOT fall back to commit
        composeRule.runOnUiThread { includeCancelCallback = false }
        composeRule.waitForIdle()
        sliderNode.performTouchInput {
            down(Offset(x = left + 40f, y = centerY))
            moveBy(Offset(x = 180f, y = 0f))
            cancel()
        }
        composeRule.waitForIdle()
        assertEquals("Null cancel callback must never fall back to finish commit", 0, finishCount)
        assertEquals(1, cancelCount)

        // 3. Mid-drag disabled interrupt: exactly ONE cancel, residual up does not commit, re-enable works
        composeRule.runOnUiThread {
            sliderValue = 20f
            persistedValue = 20f
            includeCancelCallback = true
            enabled = true
        }
        composeRule.waitForIdle()
        val prevPreviewBeforeDisable = previewCount

        sliderNode.performTouchInput {
            down(Offset(x = left + 40f, y = centerY))
            moveBy(Offset(x = 180f, y = 0f))
        }
        composeRule.waitForIdle()
        assertTrue(previewCount > prevPreviewBeforeDisable)
        assertEquals(0, finishCount)

        composeRule.runOnUiThread { enabled = false }
        composeRule.waitForIdle()
        sliderNode.assertIsNotEnabled()
        assertEquals("Disabling mid-drag must cancel active session once", 2, cancelCount)
        assertEquals("Disabling mid-drag must never commit", 0, finishCount)
        assertEquals(20f, sliderValue, 0.01f)

        // Releasing stale pointer (even if re-enabled mid-stroke) must not double-cancel or commit
        val previewWhileDisabled = previewCount
        composeRule.runOnUiThread { enabled = true }
        sliderNode.performTouchInput {
            moveBy(Offset(x = 80f, y = 0f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(previewWhileDisabled, previewCount)
        assertEquals(2, cancelCount)
        assertEquals(0, finishCount)

        // Subsequent fresh drag after re-enable works and commits normally once
        sliderNode.performTouchInput {
            down(Offset(x = left + 40f, y = centerY))
            moveBy(Offset(x = (right - left) * 0.7f, y = 0f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(2, cancelCount)
        assertEquals(1, finishCount)
        assertTrue(persistedValue > 20f)
        assertEquals(persistedValue, sliderValue, 0.01f)
    }

    @Test
    fun inkSliderIntegratesSliderDraftCommitterBrightnessAndScrubbingCancelRecovery() {
        var persistedFont by mutableFloatStateOf(18f)
        var persistedBrightness by mutableFloatStateOf(ReaderPreferences.FOLLOW_SYSTEM_BRIGHTNESS)
        var previewBrightness by mutableStateOf<Float?>(null)
        var currentChapter by mutableIntStateOf(1)
        var committedChapter by mutableIntStateOf(1)
        var scrubbingChapter by mutableStateOf<Int?>(null)
        var fontCommits by mutableIntStateOf(0)
        var brightnessCommits by mutableIntStateOf(0)
        var chapterCommits by mutableIntStateOf(0)

        composeRule.setContent {
            val palette = ReaderTheme.PAPER_WHITE.toPalette()
            InkTrailTheme(darkTheme = false, einkMode = false, manageSystemBars = false) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val fontCommitter = remember { SliderDraftCommitter(persistedFont) }
                    var fontTick by remember { mutableLongStateOf(0L) }
                    @Suppress("UNUSED_VARIABLE")
                    val readFontTick = fontTick
                    fontCommitter.onExternalUpdate(persistedFont)
                    val displayFont = fontCommitter.displayValue

                    InkSlider(
                        value = displayFont,
                        onValueChange = { raw ->
                            fontCommitter.onDragChange(kotlin.math.round(raw))
                            fontTick++
                        },
                        onValueChangeFinished = {
                            fontCommitter.onDragEnd {
                                persistedFont = it
                                fontCommits++
                            }
                            fontTick++
                        },
                        onValueChangeCancelled = {
                            fontCommitter.onDragCancel()
                            fontTick++
                        },
                        valueRange = ReaderPreferences.MIN_FONT_SIZE_SP..ReaderPreferences.MAX_FONT_SIZE_SP,
                        steps = 15,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.inactiveTrack,
                        thumbBorderColor = palette.surface,
                        contentDescription = "联动字号",
                        stateDescription = "${displayFont.toInt()} sp"
                    )

                    val brightCommitter = remember { SliderDraftCommitter(persistedBrightness) }
                    var brightTick by remember { mutableLongStateOf(0L) }
                    @Suppress("UNUSED_VARIABLE")
                    val readBrightTick = brightTick
                    brightCommitter.onExternalUpdate(persistedBrightness)
                    val displayBright = brightCommitter.displayValue
                    val sliderBright = if (displayBright < 0f) 0.5f else displayBright

                    InkSlider(
                        value = sliderBright,
                        onValueChange = { next ->
                            brightCommitter.onDragChange(next)
                            previewBrightness = next
                            brightTick++
                        },
                        onValueChangeFinished = {
                            var didCommit = false
                            brightCommitter.onDragEnd { finalVal ->
                                didCommit = true
                                persistedBrightness = finalVal
                                brightnessCommits++
                            }
                            if (!didCommit) previewBrightness = null
                            brightTick++
                        },
                        onValueChangeCancelled = {
                            brightCommitter.onDragCancel()
                            previewBrightness = null
                            brightTick++
                        },
                        valueRange = ReaderPreferences.MIN_BRIGHTNESS..ReaderPreferences.MAX_BRIGHTNESS,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.inactiveTrack,
                        thumbBorderColor = palette.surface,
                        contentDescription = "联动亮度",
                        stateDescription = if (displayBright < 0f) "跟随系统" else "${(sliderBright * 100).toInt()}%"
                    )

                    InkSlider(
                        value = (scrubbingChapter ?: currentChapter).toFloat(),
                        onValueChange = { raw ->
                            scrubbingChapter = kotlin.math.round(raw).toInt().coerceIn(0, 9)
                        },
                        onValueChangeFinished = {
                            val target = scrubbingChapter
                            scrubbingChapter = null
                            if (target != null && target != currentChapter) {
                                currentChapter = target
                                committedChapter = target
                                chapterCommits++
                            }
                        },
                        onValueChangeCancelled = {
                            scrubbingChapter = null
                        },
                        valueRange = 0f..9f,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.inactiveTrack,
                        thumbBorderColor = palette.surface,
                        contentDescription = "联动章节",
                        stateDescription = "第 ${(scrubbingChapter ?: currentChapter) + 1} / 10 章"
                    )
                }
            }
        }

        val fontNode = composeRule.onNodeWithContentDescription("联动字号")
        val brightNode = composeRule.onNodeWithContentDescription("联动亮度")
        val chapterNode = composeRule.onNodeWithContentDescription("联动章节")

        // 1. Font: preview -> cancel restores 18 sp; external update during drag -> cancel preserves external 24 sp
        fontNode.performTouchInput {
            down(Offset(x = left + 40f, y = centerY))
            moveBy(Offset(x = 200f, y = 0f))
        }
        composeRule.waitForIdle()
        fontNode.performTouchInput { cancel() }
        composeRule.waitForIdle()
        fontNode.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "18 sp"))
        assertEquals(0, fontCommits)

        fontNode.performTouchInput {
            down(Offset(x = left + 40f, y = centerY))
            moveBy(Offset(x = 120f, y = 0f))
        }
        composeRule.runOnUiThread { persistedFont = 24f }
        composeRule.waitForIdle()
        fontNode.performTouchInput { cancel() }
        composeRule.waitForIdle()
        fontNode.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "24 sp"))
        assertEquals(0, fontCommits)

        // Re-drag and commit normally
        fontNode.performTouchInput {
            down(Offset(x = left + 40f, y = centerY))
            moveBy(Offset(x = 260f, y = 0f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, fontCommits)
        assertTrue(persistedFont != 24f)

        // 2. Brightness: follow-system (-1f) drag sets previewBrightness, cancel restores null + "跟随系统"
        brightNode.performTouchInput {
            down(Offset(x = centerX, y = centerY))
            moveBy(Offset(x = 180f, y = 0f))
        }
        composeRule.waitForIdle()
        assertTrue("Expected live previewBrightness while dragging", (previewBrightness ?: -1f) > 0.5f)
        brightNode.performTouchInput { cancel() }
        composeRule.waitForIdle()
        assertEquals(null, previewBrightness)
        assertEquals(0, brightnessCommits)
        brightNode.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "跟随系统"))

        // 3. Chapter scrubbing: drag previews later chapter, cancel clears scrubbingChapter without jump
        chapterNode.performTouchInput {
            down(Offset(x = left + 40f, y = centerY))
            moveBy(Offset(x = 240f, y = 0f))
        }
        composeRule.waitForIdle()
        assertTrue("Expected non-null scrubbingChapter during drag", scrubbingChapter != null)
        chapterNode.performTouchInput { cancel() }
        composeRule.waitForIdle()
        assertEquals(null, scrubbingChapter)
        assertEquals(1, committedChapter)
        assertEquals(0, chapterCommits)
        chapterNode.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "第 2 / 10 章"))
    }

    @Test
    fun disabledAndSelectedStatesProduceDistinctVisualsAcrossPaperOledAndEinkThemes() {
        var activeTheme by mutableStateOf(ReaderTheme.PAPER_WHITE)
        var controlsEnabled by mutableStateOf(true)
        var pillSelected by mutableStateOf(true)

        composeRule.setContent {
            val palette = activeTheme.toPalette()
            InkTrailTheme(darkTheme = activeTheme.isDark, einkMode = palette.isEink, manageSystemBars = false) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.background)
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        InkTieredButton(
                            label = "主题主按钮",
                            tier = InkButtonTier.PRIMARY,
                            enabled = controlsEnabled,
                            primaryColor = palette.accent,
                            onPrimaryColor = palette.onAccent,
                            disabledContainerColor = palette.disabledContainer,
                            disabledContentColor = palette.disabledContent,
                            onClick = {}
                        )
                        InkFilterPill(
                            label = "精选筛选",
                            selected = pillSelected,
                            enabled = controlsEnabled,
                            selectedContainerColor = palette.accent.copy(alpha = 0.16f),
                            selectedContentColor = palette.accent,
                            unselectedContainerColor = palette.surface,
                            unselectedContentColor = palette.secondaryText,
                            borderColor = palette.divider,
                            disabledContainerColor = palette.disabledContainer,
                            disabledContentColor = palette.disabledContent,
                            onClick = {}
                        )
                    }
                }
            }
        }

        listOf(ReaderTheme.PAPER_WHITE, ReaderTheme.OLED_BLACK, ReaderTheme.E_INK).forEach { theme ->
            composeRule.runOnUiThread {
                activeTheme = theme
                controlsEnabled = true
                pillSelected = true
            }
            composeRule.waitForIdle()
            val btnEnabled = composeRule.onNodeWithText("主题主按钮").captureToImage().toPixelMap()
            val pillSelectedImg = composeRule.onNodeWithText("精选筛选").captureToImage().toPixelMap()

            composeRule.runOnUiThread { pillSelected = false }
            composeRule.waitForIdle()
            val pillUnselectedImg = composeRule.onNodeWithText("精选筛选").captureToImage().toPixelMap()
            assertTrue(
                "[$theme] Selected InkFilterPill must be visually distinct from unselected",
                countDifferentPixelsFull(pillSelectedImg, pillUnselectedImg) > 40
            )

            composeRule.runOnUiThread {
                pillSelected = true
                controlsEnabled = false
            }
            composeRule.waitForIdle()
            val btnDisabled = composeRule.onNodeWithText("主题主按钮").captureToImage().toPixelMap()
            val pillDisabled = composeRule.onNodeWithText("精选筛选").captureToImage().toPixelMap()
            assertTrue(
                "[$theme] Disabled InkTieredButton must be visually distinct from enabled",
                countDifferentPixelsFull(btnEnabled, btnDisabled) > 40
            )
            assertTrue(
                "[$theme] Disabled InkFilterPill must be visually distinct from enabled selected",
                countDifferentPixelsFull(pillSelectedImg, pillDisabled) > 40
            )
        }
    }

    private fun rectsOverlap(a: DpRect, b: DpRect): Boolean =
        a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    private fun countDifferentPixelsFull(a: PixelMap, b: PixelMap): Int {
        var diff = 0
        for (y in 0 until minOf(a.height, b.height)) {
            for (x in 0 until minOf(a.width, b.width)) {
                val c1 = a[x, y]
                val c2 = b[x, y]
                val delta = maxOf(
                    abs(c1.red - c2.red),
                    abs(c1.green - c2.green),
                    abs(c1.blue - c2.blue)
                )
                if (delta > 0.04f) {
                    diff++
                }
            }
        }
        return diff
    }

    private fun hasRole(role: Role): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    private fun sampleTrailingSwitchLuminanceRange(pixels: PixelMap): Float {
        val startX = (pixels.width * 0.72f).toInt().coerceIn(0, pixels.width - 1)
        var minLum = 1f
        var maxLum = 0f
        for (y in 0 until pixels.height) {
            for (x in startX until pixels.width) {
                val c = pixels[x, y]
                val lum = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
                if (lum < minLum) minLum = lum
                if (lum > maxLum) maxLum = lum
            }
        }
        return maxLum - minLum
    }

    private fun countDifferentPixels(a: PixelMap, b: PixelMap): Int {
        var diff = 0
        val startX = (a.width * 0.72f).toInt().coerceIn(0, a.width - 1)
        for (y in 0 until a.height) {
            for (x in startX until a.width) {
                val c1 = a[x, y]
                val c2 = b[x, y]
                val delta = maxOf(
                    abs(c1.red - c2.red),
                    abs(c1.green - c2.green),
                    abs(c1.blue - c2.blue)
                )
                if (delta > 0.04f) {
                    diff++
                }
            }
        }
        return diff
    }
}
