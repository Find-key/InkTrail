package com.inktrail.reader.ui.reader.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inktrail.reader.engine.ai.CharacterGraphResult
import com.inktrail.reader.engine.ai.CharacterNode
import com.inktrail.reader.engine.ai.CharacterRelation
import com.inktrail.reader.engine.ai.PlotSummaryResult
import com.inktrail.reader.engine.ai.TermExplanationResult
import com.inktrail.reader.engine.ai.TermReference
import com.inktrail.reader.ui.theme.ReaderPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private enum class AiSheetTab(val label: String) {
    PLOT_SUMMARY("剧情总结"),
    CHARACTER_GRAPH("人物关系图")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantSheet(
    palette: ReaderPalette,
    currentChapterIndex: Int,
    currentChapterTitle: String,
    isLlmConfigured: Boolean,
    isGeneratingPlotSummary: Boolean,
    plotSummaryResult: PlotSummaryResult?,
    plotSummaryError: String?,
    isGeneratingCharacterGraph: Boolean,
    characterGraphResult: CharacterGraphResult?,
    characterGraphError: String?,
    onGeneratePlotSummary: () -> Unit,
    onGenerateCharacterGraph: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableStateOf(AiSheetTab.PLOT_SUMMARY) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
        contentColor = palette.primaryText,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "AI 阅读助手",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.primaryText
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "关闭",
                        tint = palette.secondaryText
                    )
                }
            }

            // Anti-spoiler scope banner
            val scopeText = buildString {
                append("防剧透保护：仅分析第 1–${currentChapterIndex + 1} 章")
                if (currentChapterTitle.isNotBlank()) {
                    append("（截至「$currentChapterTitle」当前页）")
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accent.copy(alpha = 0.08f))
                    .border(1.dp, palette.accent.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = scopeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.primaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isLlmConfigured) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.sealAccent.copy(alpha = 0.08f))
                        .border(1.dp, palette.sealAccent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "尚未配置 LLM API。请返回书架 -> 底部「设置」->「AI 助手配置」填写 API 地址、密钥与模型名称。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.sealAccent
                    )
                }
            }

            // Tab selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AiSheetTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(
                                if (selected) palette.accent.copy(alpha = 0.14f)
                                else palette.cardAlt.copy(alpha = 0.5f)
                            )
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) palette.accent else palette.divider,
                                shape = shape
                            )
                            .clickable { selectedTab = tab }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (tab == AiSheetTab.PLOT_SUMMARY) {
                                    Icons.Outlined.MenuBook
                                } else {
                                    Icons.Outlined.Hub
                                },
                                contentDescription = null,
                                tint = if (selected) palette.accent else palette.secondaryText,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (selected) palette.accent else palette.primaryText
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.divider)

            // Tab content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    AiSheetTab.PLOT_SUMMARY -> {
                        PlotSummaryTabContent(
                            palette = palette,
                            isLlmConfigured = isLlmConfigured,
                            isLoading = isGeneratingPlotSummary,
                            result = plotSummaryResult,
                            error = plotSummaryError,
                            onGenerate = onGeneratePlotSummary
                        )
                    }
                    AiSheetTab.CHARACTER_GRAPH -> {
                        CharacterGraphTabContent(
                            palette = palette,
                            isLlmConfigured = isLlmConfigured,
                            isLoading = isGeneratingCharacterGraph,
                            result = characterGraphResult,
                            error = characterGraphError,
                            onGenerate = onGenerateCharacterGraph
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlotSummaryTabContent(
    palette: ReaderPalette,
    isLlmConfigured: Boolean,
    isLoading: Boolean,
    result: PlotSummaryResult?,
    error: String?,
    onGenerate: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (result != null) "已读剧情脉络（${result.readChapterRange}）" else "基于已读内容梳理主线剧情",
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryText,
            modifier = Modifier.weight(1f)
        )
        Button(
            onClick = onGenerate,
            enabled = isLlmConfigured && !isLoading,
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(10.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
            } else {
                Icon(
                    imageVector = if (result != null) Icons.Outlined.Refresh else Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.size(6.dp))
            Text(text = if (isLoading) "生成中..." else if (result != null) "重新生成" else "生成总结")
        }
    }

    if (error != null) {
        AiErrorRetryCard(
            error = error,
            isLlmConfigured = isLlmConfigured,
            palette = palette,
            onRetry = onGenerate
        )
    }

    if (result == null && !isLoading) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 36.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "点击「生成总结」，将发送截至当前页的近期已读片段，供 AI 整理剧情。",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText
            )
        }
        return
    }

    if (result != null) {
        if (result.wasTruncated) {
            Text(
                text = "已读内容较长，本次仅总结截至当前页的最近 32,000 个字符。",
                style = MaterialTheme.typography.labelSmall,
                color = palette.secondaryText
            )
        }

        SummarySectionCard(
            title = "剧情概览",
            palette = palette
        ) {
            Text(
                text = result.overview,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.primaryText,
                lineHeight = 22.sp
            )
        }

        if (result.keyEvents.isNotEmpty()) {
            SummarySectionCard(
                title = "关键事件",
                palette = palette
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    result.keyEvents.forEachIndexed { idx, event ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                            )
                            Text(
                                text = event,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.primaryText,
                                lineHeight = 21.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (result.currentSituation.isNotBlank()) {
            SummarySectionCard(
                title = "当前局势与悬念",
                palette = palette
            ) {
                Text(
                    text = result.currentSituation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.primaryText,
                    lineHeight = 22.sp
                )
            }
        }
    }
}

@Composable
private fun SummarySectionCard(
    title: String,
    palette: ReaderPalette,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.cardAlt.copy(alpha = 0.45f))
            .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = palette.accent
        )
        content()
    }
}

@Composable
private fun CharacterGraphTabContent(
    palette: ReaderPalette,
    isLlmConfigured: Boolean,
    isLoading: Boolean,
    result: CharacterGraphResult?,
    error: String?,
    onGenerate: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (result != null) {
                "已登场 ${result.characters.size} 位角色 · ${result.relations.size} 条关系"
            } else {
                "基于已读内容提取人物关系网络"
            },
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryText,
            modifier = Modifier.weight(1f)
        )
        Button(
            onClick = onGenerate,
            enabled = isLlmConfigured && !isLoading,
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(10.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
            } else {
                Icon(
                    imageVector = if (result != null) Icons.Outlined.Refresh else Icons.Outlined.Hub,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.size(6.dp))
            Text(text = if (isLoading) "生成中..." else if (result != null) "重新生成" else "生成关系图")
        }
    }

    if (error != null) {
        AiErrorRetryCard(
            error = error,
            isLlmConfigured = isLlmConfigured,
            palette = palette,
            onRetry = onGenerate
        )
    }

    if (result == null && !isLoading) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 36.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "点击「生成关系图」，将发送截至当前页的近期已读片段。点击图中节点可查看人物详情与关联。",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText
            )
        }
        return
    }

    if (result != null) {
        if (result.wasTruncated) {
            Text(
                text = "仅根据近期已读片段生成：${result.readChapterRange}。",
                style = MaterialTheme.typography.labelSmall,
                color = palette.secondaryText
            )
        }
        var selectedNodeIndex by remember(result) { mutableIntStateOf(0) }
        val safeSelected = selectedNodeIndex.coerceIn(0, (result.characters.size - 1).coerceAtLeast(0))

        CharacterGraphCanvas(
            characters = result.characters,
            relations = result.relations,
            selectedIndex = safeSelected,
            onSelectIndex = { selectedNodeIndex = it },
            palette = palette,
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.cardAlt.copy(alpha = 0.35f))
                .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
        )

        // Character quick-select pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            result.characters.forEachIndexed { idx, node ->
                val isSelected = idx == safeSelected
                val shape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(
                            if (isSelected) palette.accent.copy(alpha = 0.14f)
                            else palette.cardAlt.copy(alpha = 0.5f)
                        )
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) palette.accent else palette.divider,
                            shape = shape
                        )
                        .clickable { selectedNodeIndex = idx }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "${node.name} · ${node.role}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) palette.accent else palette.primaryText
                    )
                }
            }
        }

        // Selected character detail card
        val selectedChar = result.characters.getOrNull(safeSelected)
        if (selectedChar != null) {
            val charMap = result.characters.associateBy { it.id }
            val connected = result.relations.filter {
                it.sourceId == selectedChar.id || it.targetId == selectedChar.id
            }
            SummarySectionCard(
                title = "${selectedChar.name}（${selectedChar.role}）",
                palette = palette
            ) {
                if (selectedChar.description.isNotBlank()) {
                    Text(
                        text = selectedChar.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.primaryText
                    )
                }
                if (connected.isNotEmpty()) {
                    HorizontalDivider(color = palette.divider)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        connected.forEach { rel ->
                            val otherId = if (rel.sourceId == selectedChar.id) rel.targetId else rel.sourceId
                            val otherName = charMap[otherId]?.name ?: otherId
                            Text(
                                text = "↔ $otherName【${rel.relation}】${if (rel.detail.isNotBlank()) "：${rel.detail}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterGraphCanvas(
    characters: List<CharacterNode>,
    relations: List<CharacterRelation>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    palette: ReaderPalette,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val nodePositions = remember(characters, relations, canvasSize) {
        computeGraphLayout(characters, relations, canvasSize.width.toFloat(), canvasSize.height.toFloat())
    }
    val nodeRadiusPx = with(density) { 24.dp.toPx() }

    Canvas(
        modifier = modifier
            .onSizeChanged { canvasSize = it }
            .pointerInput(nodePositions) {
                detectTapGestures { tap ->
                    var bestIdx = -1
                    var bestDist = nodeRadiusPx * 1.6f
                    nodePositions.forEachIndexed { idx, center ->
                        val d = hypot(tap.x - center.x, tap.y - center.y)
                        if (d <= bestDist) {
                            bestDist = d
                            bestIdx = idx
                        }
                    }
                    if (bestIdx >= 0) {
                        onSelectIndex(bestIdx)
                    }
                }
            }
    ) {
        if (characters.isEmpty() || nodePositions.size != characters.size) return@Canvas
        val idToIndex = characters.mapIndexed { idx, c -> c.id to idx }.toMap()
        val selectedId = characters.getOrNull(selectedIndex)?.id

        // Draw edges first
        relations.forEach { rel ->
            val srcIdx = idToIndex[rel.sourceId] ?: return@forEach
            val dstIdx = idToIndex[rel.targetId] ?: return@forEach
            val p1 = nodePositions[srcIdx]
            val p2 = nodePositions[dstIdx]
            val isHighlighted = selectedId != null && (rel.sourceId == selectedId || rel.targetId == selectedId)

            drawLine(
                color = if (isHighlighted) palette.accent else palette.divider.copy(alpha = 0.85f),
                start = p1,
                end = p2,
                strokeWidth = if (isHighlighted) 2.2.dp.toPx() else 1.2.dp.toPx(),
                pathEffect = if (isHighlighted) null else PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            )

            // Midpoint relation label (always drawn for highlighted edges, or when <= 8 edges)
            if (isHighlighted || relations.size <= 8) {
                val mid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
                drawRelationPill(
                    textMeasurer = textMeasurer,
                    label = rel.relation,
                    center = mid,
                    bgColor = palette.surface,
                    borderColor = if (isHighlighted) palette.accent else palette.divider,
                    textColor = if (isHighlighted) palette.accent else palette.secondaryText
                )
            }
        }

        // Draw character nodes
        characters.forEachIndexed { idx, node ->
            val center = nodePositions[idx]
            val isSelected = idx == selectedIndex
            val radius = if (isSelected) nodeRadiusPx * 1.12f else nodeRadiusPx

            drawCircle(
                color = if (isSelected) palette.accent else palette.surface,
                radius = radius,
                center = center
            )
            drawCircle(
                color = if (isSelected) palette.accent else palette.primaryText.copy(alpha = 0.5f),
                radius = radius,
                center = center,
                style = Stroke(width = if (isSelected) 2.5.dp.toPx() else 1.5.dp.toPx())
            )

            val shortName = if (node.name.length > 4) node.name.take(3) + "…" else node.name
            val layout = textMeasurer.measure(
                text = shortName,
                style = TextStyle(
                    fontSize = 11.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) Color.White else palette.primaryText
                )
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    x = center.x - layout.size.width / 2f,
                    y = center.y - layout.size.height / 2f
                )
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRelationPill(
    textMeasurer: TextMeasurer,
    label: String,
    center: Offset,
    bgColor: Color,
    borderColor: Color,
    textColor: Color
) {
    val shortLabel = if (label.length > 5) label.take(4) + "…" else label
    val layout = textMeasurer.measure(
        text = shortLabel,
        style = TextStyle(fontSize = 9.sp, color = textColor)
    )
    val padX = 5.dp.toPx()
    val padY = 2.dp.toPx()
    val w = layout.size.width + padX * 2f
    val h = layout.size.height + padY * 2f
    val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
    drawRoundRect(
        color = bgColor,
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
    )
    drawRoundRect(
        color = borderColor,
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
        style = Stroke(width = 0.8.dp.toPx())
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(topLeft.x + padX, topLeft.y + padY)
    )
}

/**
 * Hub-and-spoke layout: places the most-connected character in the center when there are >= 4
 * characters, and arranges the remaining characters evenly around an ellipse.
 */
private fun computeGraphLayout(
    characters: List<CharacterNode>,
    relations: List<CharacterRelation>,
    width: Float,
    height: Float
): List<Offset> {
    if (characters.isEmpty() || width <= 0f || height <= 0f) return emptyList()
    val cx = width / 2f
    val cy = height / 2f
    if (characters.size == 1) return listOf(Offset(cx, cy))

    val rx = (width * 0.36f).coerceAtLeast(40f)
    val ry = (height * 0.34f).coerceAtLeast(40f)

    if (characters.size <= 3) {
        return characters.indices.map { i ->
            val angle = -PI / 2.0 + (2.0 * PI * i / characters.size)
            Offset(
                x = cx + (rx * cos(angle)).toFloat(),
                y = cy + (ry * sin(angle)).toFloat()
            )
        }
    }

    val degree = HashMap<String, Int>()
    relations.forEach { rel ->
        degree[rel.sourceId] = (degree[rel.sourceId] ?: 0) + 1
        degree[rel.targetId] = (degree[rel.targetId] ?: 0) + 1
    }
    val hubIdx = characters.indices.maxByOrNull { degree[characters[it].id] ?: 0 } ?: 0
    val ringIndices = characters.indices.filter { it != hubIdx }

    val positions = MutableList(characters.size) { Offset(cx, cy) }
    ringIndices.forEachIndexed { ringPos, charIdx ->
        val angle = -PI / 2.0 + (2.0 * PI * ringPos / ringIndices.size)
        positions[charIdx] = Offset(
            x = cx + (rx * cos(angle)).toFloat(),
            y = cy + (ry * sin(angle)).toFloat()
        )
    }
    return positions
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermExplanationSheet(
    palette: ReaderPalette,
    termQuery: String,
    isLlmConfigured: Boolean,
    isLoading: Boolean,
    result: TermExplanationResult?,
    error: String?,
    isSaved: Boolean,
    onSaveToNotes: () -> Unit,
    onRetry: () -> Unit,
    onJumpToReference: (TermReference) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
        contentColor = palette.primaryText,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "AI 释义 · $termQuery",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "关闭",
                        tint = palette.secondaryText
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accent.copy(alpha = 0.08f))
                    .border(1.dp, palette.accent.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "防剧透保护：仅检索当前位置之前的前文片段",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.primaryText
                )
            }

            if (!isLlmConfigured) {
                Text(
                    text = "尚未配置 LLM API。请返回书架 -> 底部「设置」->「AI 助手配置」填写 API 地址、密钥与模型名称。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.sealAccent
                )
            }

            HorizontalDivider(color = palette.divider)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    isLoading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent
                            )
                            Spacer(modifier = Modifier.size(10.dp))
                            Text(
                                text = "正在检索前文并生成释义...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.secondaryText
                            )
                        }
                    }
                    error != null -> {
                        AiErrorRetryCard(
                            error = error,
                            isLlmConfigured = isLlmConfigured,
                            palette = palette,
                            onRetry = onRetry
                        )
                    }
                    result != null -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "来源：${result.sourceLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.secondaryText
                            )
                            val saveShape = RoundedCornerShape(10.dp)
                            Row(
                                modifier = Modifier
                                    .clip(saveShape)
                                    .background(
                                        if (isSaved) palette.accent.copy(alpha = 0.14f)
                                        else palette.cardAlt.copy(alpha = 0.6f)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSaved) palette.accent else palette.divider,
                                        shape = saveShape
                                    )
                                    .clickable(enabled = !isSaved, onClick = onSaveToNotes)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = null,
                                    tint = if (isSaved) palette.accent else palette.primaryText,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (isSaved) "已收藏到笔记" else "收藏解释",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSaved) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isSaved) palette.accent else palette.primaryText
                                )
                            }
                        }

                        SummarySectionCard(
                            title = "名词解释（${result.sourceLabel}）",
                            palette = palette
                        ) {
                            Text(
                                text = result.explanation,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.primaryText,
                                lineHeight = 22.sp
                            )
                        }

                        if (result.references.isNotEmpty()) {
                            Text(
                                text = "前文引用（点击可跳转）",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.accent
                            )
                            result.references.forEach { ref ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.cardAlt.copy(alpha = 0.45f))
                                        .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
                                        .clickable { onJumpToReference(ref) }
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = ref.chapterTitle,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.accent
                                    )
                                    Text(
                                        text = "“${ref.quote}”",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.primaryText,
                                        lineHeight = 19.sp
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "前文中暂无该词条的其他出现记录，以上为 AI 结合当前语境生成的释义。",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiErrorRetryCard(
    error: String,
    isLlmConfigured: Boolean,
    palette: ReaderPalette,
    onRetry: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.sealAccent.copy(alpha = 0.08f))
            .border(1.dp, palette.sealAccent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = palette.sealAccent,
            modifier = Modifier.weight(1f)
        )
        if (isLlmConfigured) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.sealAccent.copy(alpha = 0.14f))
                    .border(1.dp, palette.sealAccent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "重试",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.sealAccent
                )
            }
        }
    }
}
