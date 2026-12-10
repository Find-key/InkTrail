package com.inktrail.reader.ui.reader.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inktrail.reader.engine.search.SearchHit
import com.inktrail.reader.ui.components.InkBoxedGroup
import com.inktrail.reader.ui.components.InkOverlayHeader
import com.inktrail.reader.ui.components.InkOverlayScrim
import com.inktrail.reader.ui.components.InkOverlaySurface
import com.inktrail.reader.ui.components.InkSearchField
import com.inktrail.reader.ui.components.InkSwitchRow
import com.inktrail.reader.ui.theme.LxgwWenKaiFontFamily
import com.inktrail.reader.ui.theme.ReaderPalette

@Composable
fun BookSearchSheet(
    visible: Boolean,
    query: String,
    spoilerFreeMode: Boolean,
    currentChapterNumber: Int,
    isSearching: Boolean,
    hasExecutedSearch: Boolean,
    results: List<SearchHit>,
    palette: ReaderPalette,
    onQueryChange: (String) -> Unit,
    onExecuteSearch: () -> Unit,
    onToggleSpoilerFree: (Boolean) -> Unit,
    onSelectHit: (SearchHit) -> Unit,
    onDismiss: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = if (palette.isEink) EnterTransition.None else fadeIn(),
            exit = if (palette.isEink) ExitTransition.None else fadeOut()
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
            enter = if (palette.isEink) EnterTransition.None else fadeIn() + slideInVertically { it },
            exit = if (palette.isEink) ExitTransition.None else fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            InkOverlaySurface(
                shape = shape,
                containerColor = palette.surface,
                contentColor = palette.primaryText,
                borderColor = palette.divider,
                borderWidth = 1.dp,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    InkOverlayHeader(
                        title = "全书关键词检索",
                        titleColor = palette.primaryText,
                        closeContentDescription = "关闭搜索",
                        contentPadding = PaddingValues(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                        onClose = onDismiss
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InkSearchField(
                            value = query,
                            onValueChange = onQueryChange,
                            placeholder = "输入关键词、人物或线索…",
                            shape = RoundedCornerShape(24.dp),
                            focusedContainerColor = palette.background,
                            unfocusedContainerColor = palette.background,
                            textColor = palette.primaryText,
                            placeholderColor = palette.secondaryText.copy(alpha = if (palette.isEink) 1f else 0.7f),
                            accentColor = palette.accent,
                            unfocusedBorderColor = palette.divider,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onExecuteSearch() }),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = onExecuteSearch,
                            enabled = query.isNotBlank() && !isSearching,
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                                disabledContainerColor = palette.disabledContainer,
                                disabledContentColor = palette.disabledContent
                            )
                        ) {
                            Text("搜索")
                        }
                    }

                    InkBoxedGroup(
                        containerColor = if (spoilerFreeMode && !palette.isEink) {
                            palette.accent.copy(alpha = 0.09f)
                        } else {
                            palette.background
                        },
                        borderColor = if (spoilerFreeMode) palette.accent.copy(alpha = 0.4f) else palette.divider,
                        cornerRadius = 14.dp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        InkSwitchRow(
                            title = "防剧透进度保护",
                            subtitle = if (spoilerFreeMode) {
                                "已开启：仅检索第 $currentChapterNumber 章当前进度及之前"
                            } else {
                                "已关闭：将搜索全书所有章节（可能包含未读剧情）"
                            },
                            icon = Icons.Outlined.Shield,
                            checked = spoilerFreeMode,
                            titleColor = palette.primaryText,
                            subtitleColor = palette.secondaryText,
                            accentColor = palette.accent,
                            onAccentColor = palette.onAccent,
                            surfaceColor = palette.surface,
                            borderColor = palette.divider,
                            disabledContainerColor = palette.disabledContainer,
                            disabledContentColor = palette.disabledContent,
                            disabledSubtitleColor = palette.disabledContent,
                            onCheckedChange = onToggleSpoilerFree
                        )
                    }

                    HorizontalDivider(color = palette.divider)

                    when {
                        isSearching -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = palette.accent)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "正在流式扫描章节…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.secondaryText
                                    )
                                }
                            }
                        }
                        !hasExecutedSearch -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "输入关键词后点击“搜索”，支持毫秒级流式检索与一键直达对应页码。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.secondaryText
                                )
                            }
                        }
                        results.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (spoilerFreeMode) {
                                        "在当前已读进度内未找到“$query”；可尝试关闭“防剧透进度保护”检索全书。"
                                    } else {
                                        "全书中未找到包含“$query”的匹配结果。"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.secondaryText
                                )
                            }
                        }
                        else -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "共找到 ${results.size} 处匹配",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.secondaryText
                                )
                            }
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                items(
                                    items = results,
                                    key = { "${it.chapterIndex}:${it.matchStartOffset}" }
                                ) { hit ->
                                    SearchHitCard(
                                        hit = hit,
                                        palette = palette,
                                        onClick = { onSelectHit(hit) }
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

@Composable
private fun SearchHitCard(
    hit: SearchHit,
    palette: ReaderPalette,
    onClick: () -> Unit
) {
    val highlightedSnippet = remember(hit.snippet, hit.highlightStartInSnippet, hit.highlightEndInSnippet) {
        buildAnnotatedString {
            append(hit.snippet)
            val start = hit.highlightStartInSnippet.coerceIn(0, hit.snippet.length)
            val end = hit.highlightEndInSnippet.coerceIn(start, hit.snippet.length)
            if (end > start) {
                addStyle(
                    SpanStyle(
                        color = palette.accent,
                        background = palette.accent.copy(alpha = 0.18f),
                        fontWeight = FontWeight.SemiBold
                    ),
                    start,
                    end
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.background)
            .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.accent)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = hit.chapterTitle,
                fontFamily = LxgwWenKaiFontFamily,
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = highlightedSnippet,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.primaryText,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}
