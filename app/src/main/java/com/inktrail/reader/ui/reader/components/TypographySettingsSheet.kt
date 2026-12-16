package com.inktrail.reader.ui.reader.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inktrail.reader.domain.model.PageTurnMode
import com.inktrail.reader.domain.model.ReaderFontFamily
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.engine.converter.ChineseConversionMode
import com.inktrail.reader.ui.components.InkBoxedGroup
import com.inktrail.reader.ui.components.InkFilterPill
import com.inktrail.reader.ui.components.InkGhostIconButton
import com.inktrail.reader.ui.components.InkGroupDivider
import com.inktrail.reader.ui.components.InkOverlayScrim
import com.inktrail.reader.ui.components.InkOverlaySurface
import com.inktrail.reader.ui.components.InkSlider
import com.inktrail.reader.ui.components.InkSwitchRow
import com.inktrail.reader.ui.reader.SliderDraftCommitter
import com.inktrail.reader.ui.theme.ReaderPalette
import com.inktrail.reader.ui.theme.toComposeFontFamily
import java.util.Locale
import kotlin.math.roundToInt

private enum class SettingsTab(val label: String) {
    STYLE("样式"),
    LAYOUT("版面"),
    CLEANER("辅助与净化")
}

@Composable
fun TypographySettingsSheet(
    visible: Boolean,
    preferences: ReaderPreferences,
    palette: ReaderPalette,
    onUpdateFontSize: (Float) -> Unit,
    onUpdateLineHeight: (Float) -> Unit,
    onUpdateHorizontalMargin: (Int) -> Unit,
    onUpdateParagraphSpacing: (Int) -> Unit,
    onUpdateTheme: (ReaderTheme) -> Unit,
    onUpdateFontFamily: (ReaderFontFamily) -> Unit,
    onUpdatePageTurnMode: (PageTurnMode) -> Unit,
    onPreviewReaderBrightness: (Float?) -> Unit = {},
    onUpdateReaderBrightness: (Float) -> Unit,
    onUpdateVolumeKeyPageTurn: (Boolean) -> Unit,
    onUpdateJustifiedAlignment: (Boolean) -> Unit,
    onUpdateShowPaperTexture: (Boolean) -> Unit,
    onUpdateShowBottomProgressLine: (Boolean) -> Unit,
    onUpdateCleanerEnabled: (Boolean) -> Unit,
    onUpdateMergeBlankLines: (Boolean) -> Unit,
    onUpdateFixHardLineBreaks: (Boolean) -> Unit,
    onUpdateAddCjkSpacing: (Boolean) -> Unit,
    onUpdateNormalizeParagraphIndent: (Boolean) -> Unit,
    onUpdateChineseConversionMode: (ChineseConversionMode) -> Unit,
    onUpdateFocusLineMode: (Boolean) -> Unit,
    onUpdateFocusLineSensitivity: (Float) -> Unit,
    onUpdateEinkMode: (Boolean) -> Unit,
    onUpdateUseDynamicColor: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableStateOf(SettingsTab.STYLE) }
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val sheetBody: @Composable () -> Unit = {
        val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        InkOverlaySurface(
            shape = sheetShape,
            containerColor = palette.surface,
            contentColor = palette.primaryText,
            borderColor = palette.divider,
            borderWidth = 1.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                // Compact ReadYou/Readest pill-tab header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsTab.entries.forEach { tab ->
                            val selected = tab == activeTab
                            InkFilterPill(
                                label = tab.label,
                                selected = selected,
                                selectedContainerColor = palette.accent.copy(alpha = 0.14f),
                                selectedContentColor = palette.accent,
                                unselectedContainerColor = Color.Transparent,
                                unselectedContentColor = palette.secondaryText,
                                borderColor = Color.Transparent,
                                onClick = { activeTab = tab }
                            )
                        }
                    }

                    InkGhostIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "关闭设置",
                        tint = palette.secondaryText,
                        onClick = onDismiss
                    )
                }

                HorizontalDivider(color = palette.divider)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (activeTab) {
                        SettingsTab.STYLE -> {
                            ThemeSelectorSection(
                                activeTheme = preferences.preferredPaperTheme,
                                einkMode = preferences.einkMode,
                                palette = palette,
                                onSelectTheme = { chosen ->
                                    if (!preferences.einkMode) {
                                        onUpdateTheme(chosen)
                                    }
                                }
                            )

                            FontFamilySelectorSection(
                                activeFont = preferences.fontFamily,
                                palette = palette,
                                onSelectFont = onUpdateFontFamily
                            )

                            InkBoxedGroup(
                                sectionTitle = "字号与亮度",
                                containerColor = palette.background,
                                borderColor = palette.divider,
                                titleColor = palette.secondaryText
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FontSizeRow(
                                        fontSizeSp = preferences.fontSizeSp,
                                        palette = palette,
                                        onUpdateFontSize = onUpdateFontSize
                                    )
                                    HorizontalDivider(color = palette.divider.copy(alpha = 0.6f))
                                    BrightnessControlRow(
                                        brightness = preferences.readerBrightness,
                                        palette = palette,
                                        onPreviewBrightness = onPreviewReaderBrightness,
                                        onUpdateBrightness = onUpdateReaderBrightness
                                    )
                                }
                            }
                        }

                        SettingsTab.LAYOUT -> {
                            InkBoxedGroup(
                                sectionTitle = "段落与留白",
                                containerColor = palette.background,
                                borderColor = palette.divider,
                                titleColor = palette.secondaryText
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LabeledInkSliderRow(
                                        label = "行距倍数",
                                        formatValue = { v -> String.format(Locale.getDefault(), "%.1fx", v) },
                                        value = preferences.lineHeightMultiplier,
                                        valueRange = ReaderPreferences.MIN_LINE_HEIGHT_MULTIPLIER..ReaderPreferences.MAX_LINE_HEIGHT_MULTIPLIER,
                                        steps = 11,
                                        quantize = { raw -> (raw * 10f).roundToInt() / 10f },
                                        palette = palette,
                                        onDecrement = {
                                            val next = ((preferences.lineHeightMultiplier - 0.1f) * 10f).roundToInt() / 10f
                                            onUpdateLineHeight(next.coerceAtLeast(ReaderPreferences.MIN_LINE_HEIGHT_MULTIPLIER))
                                        },
                                        onIncrement = {
                                            val next = ((preferences.lineHeightMultiplier + 0.1f) * 10f).roundToInt() / 10f
                                            onUpdateLineHeight(next.coerceAtMost(ReaderPreferences.MAX_LINE_HEIGHT_MULTIPLIER))
                                        },
                                        onCommitValue = onUpdateLineHeight
                                    )

                                    LabeledInkSliderRow(
                                        label = "左右边距",
                                        formatValue = { v -> "${v.roundToInt()} dp" },
                                        value = preferences.horizontalMarginDp.toFloat(),
                                        valueRange = ReaderPreferences.MIN_HORIZONTAL_MARGIN_DP.toFloat()..ReaderPreferences.MAX_HORIZONTAL_MARGIN_DP.toFloat(),
                                        steps = 15,
                                        quantize = { raw -> raw.roundToInt().toFloat() },
                                        palette = palette,
                                        onDecrement = {
                                            onUpdateHorizontalMargin((preferences.horizontalMarginDp - 2).coerceAtLeast(ReaderPreferences.MIN_HORIZONTAL_MARGIN_DP))
                                        },
                                        onIncrement = {
                                            onUpdateHorizontalMargin((preferences.horizontalMarginDp + 2).coerceAtMost(ReaderPreferences.MAX_HORIZONTAL_MARGIN_DP))
                                        },
                                        onCommitValue = { finalVal ->
                                            onUpdateHorizontalMargin(finalVal.roundToInt())
                                        }
                                    )

                                    LabeledInkSliderRow(
                                        label = "段落间距",
                                        formatValue = { v -> "${v.roundToInt()} dp" },
                                        value = preferences.paragraphSpacingDp.toFloat(),
                                        valueRange = ReaderPreferences.MIN_PARAGRAPH_SPACING_DP.toFloat()..ReaderPreferences.MAX_PARAGRAPH_SPACING_DP.toFloat(),
                                        steps = 11,
                                        quantize = { raw -> raw.roundToInt().toFloat() },
                                        palette = palette,
                                        onDecrement = {
                                            onUpdateParagraphSpacing((preferences.paragraphSpacingDp - 2).coerceAtLeast(ReaderPreferences.MIN_PARAGRAPH_SPACING_DP))
                                        },
                                        onIncrement = {
                                            onUpdateParagraphSpacing((preferences.paragraphSpacingDp + 2).coerceAtMost(ReaderPreferences.MAX_PARAGRAPH_SPACING_DP))
                                        },
                                        onCommitValue = { finalVal ->
                                            onUpdateParagraphSpacing(finalVal.roundToInt())
                                        }
                                    )
                                }
                            }

                            PageTurnModeSection(
                                activeMode = preferences.pageTurnMode,
                                einkMode = preferences.einkMode,
                                palette = palette,
                                onSelectMode = onUpdatePageTurnMode
                            )

                            InkBoxedGroup(
                                sectionTitle = "版面细节",
                                containerColor = palette.background,
                                borderColor = palette.divider,
                                titleColor = palette.secondaryText
                            ) {
                                ReaderSwitchRow(
                                    title = "正文两端对齐",
                                    checked = preferences.justifiedAlignment,
                                    palette = palette,
                                    onCheckedChange = onUpdateJustifiedAlignment
                                )
                                InkGroupDivider(color = palette.divider, insetStart = 16.dp)
                                ReaderSwitchRow(
                                    title = "纸张微颗粒质感",
                                    subtitle = if (palette.isEink) "水墨屏模式下自动关闭" else null,
                                    enabled = !palette.isEink,
                                    checked = preferences.showPaperTexture && !palette.isEink,
                                    palette = palette,
                                    onCheckedChange = onUpdateShowPaperTexture
                                )
                                InkGroupDivider(color = palette.divider, insetStart = 16.dp)
                                ReaderSwitchRow(
                                    title = "底部极细阅读进度线",
                                    checked = preferences.showBottomProgressLine,
                                    palette = palette,
                                    onCheckedChange = onUpdateShowBottomProgressLine
                                )
                            }
                        }

                        SettingsTab.CLEANER -> {
                            InkBoxedGroup(
                                sectionTitle = "阅读辅助与显示模式",
                                containerColor = palette.background,
                                borderColor = palette.divider,
                                titleColor = palette.secondaryText
                            ) {
                                ReaderSwitchRow(
                                    title = "E-Ink 墨水屏全局模式",
                                    subtitle = "纯白高对比、1px 边框、零阴影与无动画切页",
                                    icon = Icons.Outlined.Contrast,
                                    checked = preferences.einkMode,
                                    palette = palette,
                                    onCheckedChange = onUpdateEinkMode
                                )
                                InkGroupDivider(color = palette.divider, insetStart = 50.dp)
                                ReaderSwitchRow(
                                    title = "Material You 动态取色",
                                    subtitle = when {
                                        preferences.einkMode -> "墨水屏模式下暂不启用动态取色"
                                        !supportsDynamicColor -> "需要 Android 12+ 系统支持"
                                        else -> "作用于书架与系统界面外观"
                                    },
                                    icon = Icons.Outlined.ColorLens,
                                    enabled = supportsDynamicColor && !preferences.einkMode,
                                    checked = preferences.useDynamicColor && !preferences.einkMode && supportsDynamicColor,
                                    palette = palette,
                                    onCheckedChange = onUpdateUseDynamicColor
                                )
                                InkGroupDivider(color = palette.divider, insetStart = 50.dp)
                                ReaderSwitchRow(
                                    title = "焦点行高亮（防走神模式）",
                                    subtitle = "突出当前阅读行并柔化上下文，画圈顺/逆时针切换行",
                                    checked = preferences.focusLineMode,
                                    palette = palette,
                                    onCheckedChange = onUpdateFocusLineMode
                                )
                                if (preferences.focusLineMode) {
                                    InkGroupDivider(color = palette.divider, insetStart = 16.dp)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "画圈旋钮灵敏度",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = palette.primaryText
                                            )
                                            Text(
                                                text = String.format(Locale.US, "%.1fx", preferences.focusLineSensitivity),
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = palette.accent
                                            )
                                        }
                                        InkSlider(
                                            value = preferences.focusLineSensitivity,
                                            onValueChange = onUpdateFocusLineSensitivity,
                                            valueRange = ReaderPreferences.MIN_FOCUS_LINE_SENSITIVITY..ReaderPreferences.MAX_FOCUS_LINE_SENSITIVITY,
                                            steps = 19,
                                            activeTrackColor = palette.accent,
                                            inactiveTrackColor = palette.inactiveTrack
                                        )
                                    }
                                }
                                InkGroupDivider(color = palette.divider, insetStart = 16.dp)
                                ReaderSwitchRow(
                                    title = "实体音量键翻页",
                                    checked = preferences.volumeKeyPageTurn,
                                    palette = palette,
                                    onCheckedChange = onUpdateVolumeKeyPageTurn
                                )
                            }

                            InkBoxedGroup(
                                sectionTitle = "智能排版清洗引擎",
                                containerColor = palette.background,
                                borderColor = palette.divider,
                                titleColor = palette.secondaryText
                            ) {
                                ReaderSwitchRow(
                                    title = "启用智能排版清洗",
                                    subtitle = "关闭后按原始 TXT 格式原样展示",
                                    checked = preferences.cleanerEnabled,
                                    palette = palette,
                                    onCheckedChange = onUpdateCleanerEnabled
                                )
                                if (preferences.cleanerEnabled) {
                                    InkGroupDivider(color = palette.divider, insetStart = 16.dp)
                                    ReaderSwitchRow(
                                        title = "合并多余空行",
                                        checked = preferences.mergeBlankLines,
                                        palette = palette,
                                        onCheckedChange = onUpdateMergeBlankLines
                                    )
                                    InkGroupDivider(color = palette.divider, insetStart = 16.dp)
                                    ReaderSwitchRow(
                                        title = "修复异常硬换行",
                                        checked = preferences.fixHardLineBreaks,
                                        palette = palette,
                                        onCheckedChange = onUpdateFixHardLineBreaks
                                    )
                                    InkGroupDivider(color = palette.divider, insetStart = 16.dp)
                                    ReaderSwitchRow(
                                        title = "中西文与数字混排加空隙",
                                        checked = preferences.addCjkSpacing,
                                        palette = palette,
                                        onCheckedChange = onUpdateAddCjkSpacing
                                    )
                                    InkGroupDivider(color = palette.divider, insetStart = 16.dp)
                                    ReaderSwitchRow(
                                        title = "正文段首规范缩进",
                                        checked = preferences.normalizeParagraphIndent,
                                        palette = palette,
                                        onCheckedChange = onUpdateNormalizeParagraphIndent
                                    )
                                }
                            }

                            InkBoxedGroup(
                                sectionTitle = "简繁转换",
                                containerColor = palette.surface,
                                borderColor = palette.divider,
                                titleColor = palette.secondaryText
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ChineseConversionMode.entries.forEach { mode ->
                                        val selected = preferences.chineseConversionMode == mode
                                        val pillShape = RoundedCornerShape(10.dp)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(pillShape)
                                                .background(
                                                    if (selected) palette.accent.copy(alpha = 0.14f)
                                                    else palette.cardAlt.copy(alpha = 0.5f)
                                                )
                                                .border(
                                                    width = if (selected) 1.5.dp else 1.dp,
                                                    color = if (selected) palette.accent else palette.divider,
                                                    shape = pillShape
                                                )
                                                .clickable { onUpdateChineseConversionMode(mode) }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = mode.displayName,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = if (selected) palette.accent else palette.primaryText
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (palette.isEink) {
            if (visible) {
                InkOverlayScrim(
                    color = palette.scrim,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                )
                Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                    sheetBody()
                }
            }
        } else {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                InkOverlayScrim(
                    color = palette.scrim,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                )
            }

            AnimatedVisibility(
                visible = visible,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                sheetBody()
            }
        }
    }
}

@Composable
private fun ThemeSelectorSection(
    activeTheme: ReaderTheme,
    einkMode: Boolean,
    palette: ReaderPalette,
    onSelectTheme: (ReaderTheme) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (einkMode) {
                "阅读纸色（墨水屏全局模式已启用，关闭后恢复「${activeTheme.displayName}」）"
            } else {
                "阅读纸色"
            },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.secondaryText,
            modifier = Modifier.padding(start = 4.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReaderTheme.paperThemes.forEach { theme ->
                val selected = theme == activeTheme
                val bg = Color(theme.backgroundHex)
                val fg = Color(theme.primaryTextHex)
                val checkTint = if (einkMode) Color(theme.accentHex) else palette.accent
                val borderColor = if (selected) checkTint else palette.divider

                Column(
                    modifier = Modifier
                        .width(66.dp)
                        .alpha(if (einkMode) 0.55f else 1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bg)
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable(enabled = !einkMode) { onSelectTheme(theme) }
                        .padding(vertical = 9.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "墨",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = fg
                        )
                        if (selected) {
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = checkTint,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = theme.displayName,
                        fontSize = 10.sp,
                        color = fg.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FontFamilySelectorSection(
    activeFont: ReaderFontFamily,
    palette: ReaderPalette,
    onSelectFont: (ReaderFontFamily) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "正文字体",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.secondaryText,
            modifier = Modifier.padding(start = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReaderFontFamily.entries.forEach { font ->
                val selected = font == activeFont
                val bg = when {
                    selected && palette.isEink -> Color.Black
                    selected -> palette.accent.copy(alpha = 0.14f)
                    else -> palette.background
                }
                val fg = when {
                    selected && palette.isEink -> Color.White
                    selected -> palette.accent
                    else -> palette.primaryText
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .border(
                            width = if (selected && !palette.isEink) 1.5.dp else 1.dp,
                            color = if (selected) palette.accent else palette.divider,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectFont(font) }
                        .padding(horizontal = 6.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = font.displayName,
                        fontFamily = font.toComposeFontFamily(),
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = fg,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PageTurnModeSection(
    activeMode: PageTurnMode,
    einkMode: Boolean,
    palette: ReaderPalette,
    onSelectMode: (PageTurnMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (einkMode) "翻页方式（墨水屏推荐无动画）" else "翻页方式",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.secondaryText,
            modifier = Modifier.padding(start = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PageTurnMode.entries.forEach { mode ->
                val selected = mode == activeMode
                val bg = when {
                    selected && palette.isEink -> Color.Black
                    selected -> palette.accent.copy(alpha = 0.14f)
                    else -> palette.background
                }
                val fg = when {
                    selected && palette.isEink -> Color.White
                    selected -> palette.accent
                    else -> palette.primaryText
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .border(
                            width = if (selected && !palette.isEink) 1.5.dp else 1.dp,
                            color = if (selected) palette.accent else palette.divider,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectMode(mode) }
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.displayName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = fg,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FontSizeRow(
    fontSizeSp: Float,
    palette: ReaderPalette,
    onUpdateFontSize: (Float) -> Unit
) {
    val committer = remember { SliderDraftCommitter(fontSizeSp) }
    var draftTick by remember { mutableLongStateOf(0L) }
    @Suppress("UNUSED_VARIABLE")
    val readTick = draftTick
    committer.onExternalUpdate(fontSizeSp)
    val displayFontSize = committer.displayValue

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "正文字号",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.primaryText
            )
            Text(
                text = "${displayFontSize.roundToInt()} sp",
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
                fontWeight = FontWeight.SemiBold
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StepCapsuleButton(
                label = "A-",
                enabled = displayFontSize > ReaderPreferences.MIN_FONT_SIZE_SP,
                palette = palette,
                onClick = {
                    onUpdateFontSize((displayFontSize - 1f).coerceAtLeast(ReaderPreferences.MIN_FONT_SIZE_SP))
                }
            )
            InkSlider(
                value = displayFontSize,
                onValueChange = { raw ->
                    committer.onDragChange(raw.roundToInt().toFloat())
                    draftTick++
                },
                onValueChangeFinished = {
                    committer.onDragEnd(onUpdateFontSize)
                    draftTick++
                },
                onValueChangeCancelled = {
                    committer.onDragCancel()
                    draftTick++
                },
                valueRange = ReaderPreferences.MIN_FONT_SIZE_SP..ReaderPreferences.MAX_FONT_SIZE_SP,
                steps = (ReaderPreferences.MAX_FONT_SIZE_SP - ReaderPreferences.MIN_FONT_SIZE_SP).toInt() - 1,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.inactiveTrack,
                thumbBorderColor = palette.surface,
                contentDescription = "正文字号",
                stateDescription = "${displayFontSize.roundToInt()} sp",
                disabledActiveTrackColor = palette.disabledContent,
                disabledInactiveTrackColor = palette.disabledContainer,
                disabledThumbColor = palette.disabledContent,
                disabledThumbBorderColor = palette.surface,
                modifier = Modifier.weight(1f)
            )
            StepCapsuleButton(
                label = "A+",
                enabled = displayFontSize < ReaderPreferences.MAX_FONT_SIZE_SP,
                palette = palette,
                onClick = {
                    onUpdateFontSize((displayFontSize + 1f).coerceAtMost(ReaderPreferences.MAX_FONT_SIZE_SP))
                }
            )
        }
    }
}

@Composable
private fun BrightnessControlRow(
    brightness: Float,
    palette: ReaderPalette,
    onPreviewBrightness: (Float?) -> Unit,
    onUpdateBrightness: (Float) -> Unit
) {
    val committer = remember { SliderDraftCommitter(brightness) }
    var draftTick by remember { mutableLongStateOf(0L) }
    @Suppress("UNUSED_VARIABLE")
    val readTick = draftTick
    committer.onExternalUpdate(brightness)
    val displayBrightness = committer.displayValue
    val followSystem = displayBrightness < 0f
    val sliderVal = if (followSystem) 0.5f else displayBrightness

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "屏幕亮度",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.primaryText
            )
            val badgeBg = when {
                followSystem && palette.isEink -> Color.Black
                followSystem -> palette.accent.copy(alpha = 0.14f)
                else -> palette.surface
            }
            val badgeFg = when {
                followSystem && palette.isEink -> Color.White
                followSystem -> palette.accent
                else -> palette.primaryText
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(badgeBg)
                    .border(
                        width = 1.dp,
                        color = if (followSystem) palette.accent else palette.divider,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable {
                        onPreviewBrightness(null)
                        if (followSystem) {
                            onUpdateBrightness(0.55f)
                        } else {
                            onUpdateBrightness(ReaderPreferences.FOLLOW_SYSTEM_BRIGHTNESS)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BrightnessAuto,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (followSystem) "跟随系统" else "${(sliderVal * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg
                    )
                }
            }
        }
        InkSlider(
            value = sliderVal,
            onValueChange = { next ->
                committer.onDragChange(next)
                onPreviewBrightness(next)
                draftTick++
            },
            onValueChangeFinished = {
                var didCommit = false
                committer.onDragEnd { finalVal ->
                    didCommit = true
                    onUpdateBrightness(finalVal)
                }
                if (!didCommit) {
                    onPreviewBrightness(null)
                }
                draftTick++
            },
            onValueChangeCancelled = {
                committer.onDragCancel()
                onPreviewBrightness(null)
                draftTick++
            },
            valueRange = ReaderPreferences.MIN_BRIGHTNESS..ReaderPreferences.MAX_BRIGHTNESS,
            activeTrackColor = if (followSystem) palette.secondaryText.copy(alpha = 0.5f) else palette.accent,
            inactiveTrackColor = palette.inactiveTrack,
            thumbBorderColor = palette.surface,
            contentDescription = "屏幕亮度",
            stateDescription = if (followSystem) "跟随系统" else "${(sliderVal * 100).roundToInt()}%",
            disabledActiveTrackColor = palette.disabledContent,
            disabledInactiveTrackColor = palette.disabledContainer,
            disabledThumbColor = palette.disabledContent,
            disabledThumbBorderColor = palette.surface
        )
    }
}

@Composable
private fun StepCapsuleButton(
    label: String,
    enabled: Boolean,
    palette: ReaderPalette,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surface)
            .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (enabled) palette.primaryText else palette.secondaryText.copy(alpha = 0.35f)
        )
    }
}

@Composable
private fun LabeledInkSliderRow(
    label: String,
    formatValue: (Float) -> String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    quantize: (Float) -> Float,
    palette: ReaderPalette,
    onDecrement: (() -> Unit)? = null,
    onIncrement: (() -> Unit)? = null,
    onCommitValue: (Float) -> Unit
) {
    val committer = remember { SliderDraftCommitter(value) }
    var draftTick by remember { mutableLongStateOf(0L) }
    @Suppress("UNUSED_VARIABLE")
    val readTick = draftTick
    committer.onExternalUpdate(value)
    val displayValue = committer.displayValue

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.primaryText
            )
            Text(
                text = formatValue(displayValue),
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
                fontWeight = FontWeight.SemiBold
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onDecrement != null) {
                StepCapsuleButton(
                    label = "－",
                    enabled = displayValue > valueRange.start + 0.001f,
                    palette = palette,
                    horizontalPadding = 11.dp,
                    onClick = onDecrement
                )
            }
            InkSlider(
                value = displayValue,
                onValueChange = { raw ->
                    committer.onDragChange(quantize(raw))
                    draftTick++
                },
                onValueChangeFinished = {
                    committer.onDragEnd(onCommitValue)
                    draftTick++
                },
                onValueChangeCancelled = {
                    committer.onDragCancel()
                    draftTick++
                },
                valueRange = valueRange,
                steps = steps,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.inactiveTrack,
                thumbBorderColor = palette.surface,
                contentDescription = label,
                stateDescription = formatValue(displayValue),
                disabledActiveTrackColor = palette.disabledContent,
                disabledInactiveTrackColor = palette.disabledContainer,
                disabledThumbColor = palette.disabledContent,
                disabledThumbBorderColor = palette.surface,
                modifier = Modifier.weight(1f)
            )
            if (onIncrement != null) {
                StepCapsuleButton(
                    label = "＋",
                    enabled = displayValue < valueRange.endInclusive - 0.001f,
                    palette = palette,
                    horizontalPadding = 11.dp,
                    onClick = onIncrement
                )
            }
        }
    }
}

@Composable
private fun ReaderSwitchRow(
    title: String,
    checked: Boolean,
    palette: ReaderPalette,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    InkSwitchRow(
        title = title,
        checked = checked,
        onCheckedChange = onCheckedChange,
        subtitle = subtitle,
        icon = icon,
        enabled = enabled,
        titleColor = palette.primaryText,
        subtitleColor = palette.secondaryText,
        accentColor = palette.accent,
        onAccentColor = palette.onAccent,
        surfaceColor = palette.surface,
        borderColor = palette.divider,
        disabledContainerColor = palette.disabledContainer,
        disabledContentColor = palette.disabledContent,
        disabledSubtitleColor = palette.disabledContent
    )
}
