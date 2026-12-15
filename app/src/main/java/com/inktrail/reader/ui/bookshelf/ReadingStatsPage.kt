package com.inktrail.reader.ui.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.formatReadingDuration
import com.inktrail.reader.ui.components.InkBoxedGroup
import com.inktrail.reader.ui.components.InkGroupDivider
import com.inktrail.reader.ui.theme.LocalInkDesignTokens
import com.inktrail.reader.ui.theme.LxgwWenKaiFontFamily

@Composable
fun HomeStatsPage(
    books: List<Book>,
    preferences: ReaderPreferences,
    onOpenBook: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalInkDesignTokens.current
    val readingBooksCount = books.count { !it.isUnread() && !it.isFinished() }
    val finishedBooksCount = books.count { it.isFinished() }
    val sortedByTime = books.sortedWith(
        compareByDescending<Book> { it.readingTimeSeconds }
            .thenByDescending { it.lastReadAt }
    )
    val maxBookSeconds = sortedByTime.maxOfOrNull { it.readingTimeSeconds }?.coerceAtLeast(1L) ?: 1L

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Summary highlight cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatsSummaryTile(
                title = "今日阅读",
                value = formatReadingDuration(preferences.todayReadingSeconds),
                icon = Icons.Outlined.Schedule,
                highlight = true,
                modifier = Modifier.weight(1f)
            )
            StatsSummaryTile(
                title = "累计阅读",
                value = formatReadingDuration(preferences.totalReadingSeconds),
                icon = Icons.Outlined.TrendingUp,
                highlight = false,
                modifier = Modifier.weight(1f)
            )
        }

        // Library overview
        InkBoxedGroup(sectionTitle = "藏书概览") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                OverviewCountCell(label = "全部藏书", count = books.size)
                OverviewCountCell(label = "正在阅读", count = readingBooksCount)
                OverviewCountCell(label = "已读完", count = finishedBooksCount)
            }
        }

        // Per-book reading duration ranking
        InkBoxedGroup(sectionTitle = "书籍阅读时长") {
            if (sortedByTime.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoStories,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "导入书籍并开始阅读后，这里会记录每本书的阅读时长",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                sortedByTime.forEachIndexed { idx, book ->
                    if (idx > 0) {
                        InkGroupDivider(insetStart = 16.dp)
                    }
                    val fraction = if (book.readingTimeSeconds <= 0L) {
                        0f
                    } else {
                        (book.readingTimeSeconds.toFloat() / maxBookSeconds.toFloat()).coerceIn(0.06f, 1f)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenBook(book.id) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = book.title,
                                fontFamily = LxgwWenKaiFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.size(10.dp))
                            Text(
                                text = formatReadingDuration(book.readingTimeSeconds),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        // Horizontal bar showing relative reading time
                        val trackShape = RoundedCornerShape(4.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(trackShape)
                                .background(
                                    if (tokens.isEink) Color(0xFFE5E5E5)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        ) {
                            if (fraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction)
                                        .fillMaxHeight()
                                        .clip(trackShape)
                                        .background(
                                            if (tokens.isEink) Color.Black
                                            else MaterialTheme.colorScheme.primary
                                        )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${book.format.name} · 第 ${book.currentChapterIndex + 1}/${book.totalChapters.coerceAtLeast(1)} 章",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "进度 ${(book.progressFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StatsSummaryTile(
    title: String,
    value: String,
    icon: ImageVector,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalInkDesignTokens.current
    val shape = RoundedCornerShape(16.dp)
    val bg = when {
        tokens.isEink -> Color.White
        highlight -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else -> tokens.cardBg
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(tokens.borderWidth, tokens.borderColor, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlight && !tokens.isEink) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OverviewCountCell(
    label: String,
    count: Int
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
