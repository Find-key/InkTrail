package com.inktrail.reader.ui.reader.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inktrail.reader.ui.theme.LxgwWenKaiFontFamily
import com.inktrail.reader.ui.theme.ReaderPalette

private data class GuideStep(
    val icon: ImageVector,
    val title: String,
    val badge: String,
    val bullets: List<String>
)

private val READER_GUIDE_STEPS = listOf(
    GuideStep(
        icon = Icons.Outlined.TouchApp,
        title = "翻页、亮度与菜单",
        badge = "1 / 3",
        bullets = listOf(
            "轻触屏幕左右两侧或左右滑动翻页，也支持实体音量键翻页。",
            "轻触屏幕中央呼出顶部与底部菜单（目录、排版、简繁转换、主题）。",
            "在屏幕最左侧边缘上下滑动，可快捷调节阅读亮度。"
        )
    ),
    GuideStep(
        icon = Icons.Outlined.EditNote,
        title = "长按划线 · 笔记 · AI 释义",
        badge = "2 / 3",
        bullets = listOf(
            "长按正文并拖动（或直接长按选定分句）可一键划线高亮、扩句或写笔记。",
            "点击悬浮栏「AI 释义」，将仅检索前文并生成防剧透名词解释，支持查看前文引用与一键收藏到笔记。"
        )
    ),
    GuideStep(
        icon = Icons.Outlined.CenterFocusStrong,
        title = "焦点行画圈 · 防剧透 AI 助手",
        badge = "3 / 3",
        bullets = listOf(
            "开启「焦点行」后，在右下角旋钮顺时针画圈切换下一行、逆时针画圈退回上一行，可在排版设置中调节灵敏度。",
            "点击顶部栏 AI 图标，可基于已读内容生成剧情总结与可交互人物关系图（需先在「设置 -> AI 助手配置」填写 API）。"
        )
    )
)

@Composable
fun ReaderOnboardingOverlay(
    palette: ReaderPalette,
    onDismiss: () -> Unit
) {
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = READER_GUIDE_STEPS[stepIndex]
    val isLast = stepIndex == READER_GUIDE_STEPS.lastIndex

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 0.dp,
            shadowElevation = if (palette.isEink) 0.dp else 12.dp,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 380.dp)
                .border(1.dp, palette.divider, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = step.icon,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "阅读手势引导",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryText
                            )
                            Text(
                                text = step.title,
                                fontFamily = LxgwWenKaiFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 18.sp,
                                color = palette.primaryText
                            )
                        }
                    }

                    Text(
                        text = step.badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.cardAlt.copy(alpha = 0.55f))
                        .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    step.bullets.forEach { line ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 7.dp)
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                            )
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.primaryText,
                                lineHeight = 21.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Step dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    READER_GUIDE_STEPS.indices.forEach { idx ->
                        val active = idx == stepIndex
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(if (active) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) palette.accent
                                    else palette.divider
                                )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "跳过引导",
                            color = palette.secondaryText
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (stepIndex > 0) {
                            TextButton(onClick = { stepIndex-- }) {
                                Text(text = "上一步", color = palette.primaryText)
                            }
                        }
                        Button(
                            onClick = {
                                if (isLast) onDismiss() else stepIndex++
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isLast) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(5.dp))
                            }
                            Text(text = if (isLast) "开始阅读" else "下一步")
                        }
                    }
                }
            }
        }
    }
}
