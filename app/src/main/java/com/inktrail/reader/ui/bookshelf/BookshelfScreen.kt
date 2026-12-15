package com.inktrail.reader.ui.bookshelf

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LinearScale
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.ImportProgress
import com.inktrail.reader.domain.model.PageTurnMode
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.domain.model.formatReadingDuration
import com.inktrail.reader.ui.components.InkActionRow
import com.inktrail.reader.ui.components.InkBoxedGroup
import com.inktrail.reader.ui.components.InkButtonTier
import com.inktrail.reader.ui.components.InkFilterPill
import com.inktrail.reader.ui.components.InkGhostIconButton
import com.inktrail.reader.ui.components.InkGroupDivider
import com.inktrail.reader.ui.components.InkSwitchRow
import com.inktrail.reader.ui.components.InkTieredButton
import com.inktrail.reader.ui.theme.LocalInkDesignTokens
import com.inktrail.reader.ui.theme.LxgwWenKaiFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BookshelfRoute(
    onOpenBook: (String) -> Unit,
    viewModel: BookshelfViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var coverTargetBookId by remember { mutableStateOf<String?>(null) }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onImportBookUri(uri.toString())
        }
    }

    val pickCoverImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val bookId = coverTargetBookId
        coverTargetBookId = null
        if (uri != null && bookId != null) {
            viewModel.setBookCoverImageUri(bookId, uri.toString())
        }
    }

    BookshelfScreen(
        uiState = uiState,
        onImportClick = {
            openDocumentLauncher.launch(
                arrayOf(
                    "text/plain",
                    "text/*",
                    "application/epub+zip",
                    "application/x-mobipocket-ebook",
                    "application/vnd.amazon.ebook",
                    "application/octet-stream"
                )
            )
        },
        onOpenBook = onOpenBook,
        onSelectHomeTab = viewModel::selectHomeTab,
        onToggleLayoutMode = viewModel::toggleLayoutMode,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onUpdateSortOrder = viewModel::updateSortOrder,
        onUpdateFilter = viewModel::updateFilter,
        onUpdateUseDynamicColor = viewModel::updateUseDynamicColor,
        onUpdateEinkMode = viewModel::updateEinkMode,
        onUpdateTheme = viewModel::updateTheme,
        onUpdatePageTurnMode = viewModel::updatePageTurnMode,
        onUpdateVolumeKeyPageTurn = viewModel::updateVolumeKeyPageTurn,
        onUpdateSpoilerFreeMode = viewModel::updateSpoilerFreeMode,
        onUpdateShowPaperTexture = viewModel::updateShowPaperTexture,
        onUpdateShowBottomProgressLine = viewModel::updateShowBottomProgressLine,
        onUpdateCleanerEnabled = viewModel::updateCleanerEnabled,
        onUpdateMergeBlankLines = viewModel::updateMergeBlankLines,
        onUpdateFixHardLineBreaks = viewModel::updateFixHardLineBreaks,
        onUpdateAddCjkSpacing = viewModel::updateAddCjkSpacing,
        onOpenBookInfo = viewModel::openBookInfo,
        onDismissBookInfo = viewModel::dismissBookInfo,
        onPickCustomCoverImage = { bookId ->
            coverTargetBookId = bookId
            pickCoverImageLauncher.launch("image/*")
        },
        onSelectCoverPalette = viewModel::setBookCoverPalette,
        onRequestDeleteBook = viewModel::requestDeleteBook,
        onConfirmDeleteBook = viewModel::confirmDeleteBook,
        onDismissDeleteDialog = viewModel::dismissDeleteDialog,
        onClearError = viewModel::clearError,
        onSaveLlmConfig = viewModel::saveLlmConfig,
        onTestLlmConnection = viewModel::testLlmConnection,
        onResetLlmTestState = viewModel::resetLlmTestState,
        onReplayReaderGuide = viewModel::replayReaderGuide
    )
}

@Composable
fun BookshelfScreen(
    uiState: BookshelfUiState,
    onImportClick: () -> Unit,
    onOpenBook: (String) -> Unit,
    onSelectHomeTab: (HomeTab) -> Unit,
    onToggleLayoutMode: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onUpdateSortOrder: (BookshelfSortOrder) -> Unit,
    onUpdateFilter: (BookshelfFilter) -> Unit,
    onUpdateUseDynamicColor: (Boolean) -> Unit,
    onUpdateEinkMode: (Boolean) -> Unit,
    onUpdateTheme: (ReaderTheme) -> Unit,
    onUpdatePageTurnMode: (PageTurnMode) -> Unit,
    onUpdateVolumeKeyPageTurn: (Boolean) -> Unit,
    onUpdateSpoilerFreeMode: (Boolean) -> Unit,
    onUpdateShowPaperTexture: (Boolean) -> Unit,
    onUpdateShowBottomProgressLine: (Boolean) -> Unit,
    onUpdateCleanerEnabled: (Boolean) -> Unit,
    onUpdateMergeBlankLines: (Boolean) -> Unit,
    onUpdateFixHardLineBreaks: (Boolean) -> Unit,
    onUpdateAddCjkSpacing: (Boolean) -> Unit,
    onOpenBookInfo: (Book) -> Unit,
    onDismissBookInfo: () -> Unit,
    onPickCustomCoverImage: (String) -> Unit,
    onSelectCoverPalette: (bookId: String, paletteIndex: Int?) -> Unit,
    onRequestDeleteBook: (Book) -> Unit,
    onConfirmDeleteBook: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onClearError: () -> Unit,
    onSaveLlmConfig: (baseUrl: String, apiKey: String, model: String) -> Unit,
    onTestLlmConnection: (baseUrl: String, apiKey: String, model: String) -> Unit,
    onResetLlmTestState: () -> Unit,
    onReplayReaderGuide: () -> Unit
) {
    val tokens = LocalInkDesignTokens.current
    val snackbarHostState = remember { SnackbarHostState() }
    val displayedBooks = uiState.displayedBooks

    LaunchedEffect(uiState.errorMessage) {
        val message = uiState.errorMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            onClearError()
        }
    }

    Scaffold(
        containerColor = tokens.windowBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            when (uiState.selectedTab) {
                HomeTab.BOOKSHELF -> ReadestReadYouTopBar(
                    uiState = uiState,
                    onSearchQueryChange = onSearchQueryChange,
                    onUpdateSortOrder = onUpdateSortOrder,
                    onToggleLayoutMode = onToggleLayoutMode,
                    onUpdateFilter = onUpdateFilter
                )
                HomeTab.STATS -> HomeTitleTopBar(title = "阅读统计")
                HomeTab.SETTINGS -> HomeTitleTopBar(title = "设置")
            }
        },
        bottomBar = {
            ReadYouBottomNavigationBar(
                selectedTab = uiState.selectedTab,
                onSelectTab = onSelectHomeTab
            )
        },
        floatingActionButton = {
            if (uiState.selectedTab == HomeTab.BOOKSHELF && uiState.books.isNotEmpty() && !uiState.isImporting) {
                val fabShape = RoundedCornerShape(16.dp)
                FloatingActionButton(
                    onClick = onImportClick,
                    shape = fabShape,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = if (tokens.isEink) 0.dp else 3.dp,
                        pressedElevation = if (tokens.isEink) 0.dp else 5.dp
                    ),
                    modifier = if (tokens.isEink) {
                        Modifier.border(1.dp, tokens.borderColor, fabShape)
                    } else {
                        Modifier
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "导入书籍",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (uiState.selectedTab) {
                HomeTab.STATS -> {
                    HomeStatsPage(
                        books = uiState.books,
                        preferences = uiState.preferences,
                        onOpenBook = onOpenBook,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                HomeTab.SETTINGS -> {
                    HomeSettingsPage(
                        bookCount = uiState.books.size,
                        preferences = uiState.preferences,
                        onUpdateEinkMode = onUpdateEinkMode,
                        onUpdateUseDynamicColor = onUpdateUseDynamicColor,
                        onUpdateTheme = onUpdateTheme,
                        onUpdatePageTurnMode = onUpdatePageTurnMode,
                        onUpdateVolumeKeyPageTurn = onUpdateVolumeKeyPageTurn,
                        onUpdateSpoilerFreeMode = onUpdateSpoilerFreeMode,
                        onUpdateShowPaperTexture = onUpdateShowPaperTexture,
                        onUpdateShowBottomProgressLine = onUpdateShowBottomProgressLine,
                        onUpdateCleanerEnabled = onUpdateCleanerEnabled,
                        onUpdateMergeBlankLines = onUpdateMergeBlankLines,
                        onUpdateFixHardLineBreaks = onUpdateFixHardLineBreaks,
                        onUpdateAddCjkSpacing = onUpdateAddCjkSpacing,
                        llmTestState = uiState.llmTestState,
                        onSaveLlmConfig = onSaveLlmConfig,
                        onTestLlmConnection = onTestLlmConnection,
                        onResetLlmTestState = onResetLlmTestState,
                        onReplayReaderGuide = onReplayReaderGuide,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                HomeTab.BOOKSHELF -> when {
                    !uiState.isLoading && uiState.books.isEmpty() -> {
                        EmptyBookshelfView(
                            onImportClick = onImportClick,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    !uiState.isLoading && displayedBooks.isEmpty() && uiState.searchQuery.isNotBlank() -> {
                        EmptyFilterOrSearchView(
                            message = "未找到包含“${uiState.searchQuery}”的书籍",
                            actionLabel = "清空搜索",
                            onAction = { onSearchQueryChange("") },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    !uiState.isLoading && displayedBooks.isEmpty() && uiState.filter != BookshelfFilter.ALL -> {
                        EmptyFilterOrSearchView(
                            message = "「${uiState.filter.label}」分类暂无书籍",
                            actionLabel = "查看全部",
                            onAction = { onUpdateFilter(BookshelfFilter.ALL) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    uiState.isGridMode -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 102.dp),
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 88.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(22.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(displayedBooks, key = { it.id }) { book ->
                                BookGridItem(
                                    book = book,
                                    onClick = { onOpenBook(book.id) },
                                    onMoreClick = { onOpenBookInfo(book) }
                                )
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(displayedBooks, key = { it.id }) { book ->
                                BookListCard(
                                    book = book,
                                    onClick = { onOpenBook(book.id) },
                                    onMoreClick = { onOpenBookInfo(book) }
                                )
                            }
                        }
                    }
                }
            }

            uiState.importProgress?.let { progress ->
                ImportProgressDialog(progress = progress)
            }

            uiState.infoBook?.let { book ->
                BookDetailBottomSheet(
                    book = book,
                    onOpenBook = {
                        onDismissBookInfo()
                        onOpenBook(book.id)
                    },
                    onPickCustomCoverImage = { onPickCustomCoverImage(book.id) },
                    onSelectCoverPalette = { idx -> onSelectCoverPalette(book.id, idx) },
                    onDeleteBook = { onRequestDeleteBook(book) },
                    onDismiss = onDismissBookInfo
                )
            }

            uiState.pendingDeleteBook?.let { target ->
                DeleteBookConfirmDialog(
                    bookTitle = target.title,
                    onConfirm = onConfirmDeleteBook,
                    onDismiss = onDismissDeleteDialog
                )
            }
        }
    }
}

@Composable
private fun ReadestReadYouTopBar(
    uiState: BookshelfUiState,
    onSearchQueryChange: (String) -> Unit,
    onUpdateSortOrder: (BookshelfSortOrder) -> Unit,
    onToggleLayoutMode: () -> Unit,
    onUpdateFilter: (BookshelfFilter) -> Unit
) {
    val tokens = LocalInkDesignTokens.current
    val bookCount = uiState.books.size
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val sectionTitle = when {
        bookCount == 0 -> "墨辙"
        uiState.filter == BookshelfFilter.ALL -> "全部藏书"
        else -> uiState.filter.label
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.windowBg)
            .statusBarsPadding()
            .padding(top = 10.dp, bottom = 6.dp)
    ) {
        // ReadYou-style contextual top title bar + Readest ghost actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = sectionTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (bookCount > 0) {
                    Text(
                        text = "${uiState.displayedBooks.size}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }

            if (bookCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box {
                        InkGhostIconButton(
                            icon = Icons.AutoMirrored.Outlined.Sort,
                            contentDescription = "排序方式",
                            onClick = { sortMenuExpanded = true }
                        )
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            BookshelfSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    trailingIcon = {
                                        if (order == uiState.sortOrder) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    onClick = {
                                        sortMenuExpanded = false
                                        onUpdateSortOrder(order)
                                    }
                                )
                            }
                        }
                    }
                    InkGhostIconButton(
                        icon = if (uiState.isGridMode) {
                            Icons.AutoMirrored.Outlined.ViewList
                        } else {
                            Icons.Outlined.GridView
                        },
                        contentDescription = "切换视图",
                        onClick = onToggleLayoutMode
                    )
                }
            }
        }

        // Readest-style embedded docked search bar + lightweight filter pills in library header
        if (bookCount > 0) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "搜索书库 (${uiState.sortOrder.label})…",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(tokens.pillCornerRadius),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "清空",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = tokens.cardBg,
                    unfocusedContainerColor = if (tokens.isEink) tokens.cardBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = if (tokens.isEink) tokens.borderColor else Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BookshelfFilter.entries.forEach { filter ->
                    val count = uiState.countForFilter(filter)
                    val label = if (filter == BookshelfFilter.ALL || count == 0) {
                        filter.label
                    } else {
                        "${filter.label} $count"
                    }
                    InkFilterPill(
                        label = label,
                        selected = uiState.filter == filter,
                        onClick = { onUpdateFilter(filter) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeTitleTopBar(title: String) {
    val tokens = LocalInkDesignTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.windowBg)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun ReadYouBottomNavigationBar(
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit
) {
    val tokens = LocalInkDesignTokens.current
    Column(modifier = Modifier.fillMaxWidth()) {
        if (tokens.isEink) {
            HorizontalDivider(color = Color.Black, thickness = 1.dp)
        }
        NavigationBar(
            containerColor = if (tokens.isEink) Color.White else MaterialTheme.colorScheme.surface,
            tonalElevation = if (tokens.isEink) 0.dp else 2.dp
        ) {
            HomeTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                val icon = when (tab) {
                    HomeTab.BOOKSHELF -> Icons.AutoMirrored.Outlined.LibraryBooks
                    HomeTab.STATS -> Icons.Outlined.BarChart
                    HomeTab.SETTINGS -> Icons.Outlined.Settings
                }
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    icon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = tab.label,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        )
                    },
                    colors = if (tokens.isEink) {
                        NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            selectedTextColor = Color.Black,
                            indicatorColor = Color.Black,
                            unselectedIconColor = Color(0xFF4A4A4A),
                            unselectedTextColor = Color(0xFF4A4A4A)
                        )
                    } else {
                        NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookGridItem(
    book: Book,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val progressPercent = (book.progressFraction * 100).toInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onMoreClick
            )
    ) {
        BookCoverCard(
            book = book,
            titleFontSize = 14.sp,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = book.title,
            fontFamily = LxgwWenKaiFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = if (progressPercent > 0) {
                "已读 $progressPercent% · ${book.currentChapterIndex + 1}/${book.totalChapters.coerceAtLeast(1)}章"
            } else {
                "未读 · ${book.totalChapters.coerceAtLeast(1)}章"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookListCard(
    book: Book,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val tokens = LocalInkDesignTokens.current
    val shape = RoundedCornerShape(tokens.cardCornerRadius)
    val progressPercent = (book.progressFraction * 100).toInt()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.cardBg)
            .border(tokens.borderWidth, tokens.borderColor, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onMoreClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCoverCard(
                book = book,
                titleFontSize = 10.sp,
                enforceAspectRatio = false,
                modifier = Modifier.size(width = 52.dp, height = 76.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    fontFamily = LxgwWenKaiFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "第 ${book.currentChapterIndex + 1} / ${book.totalChapters.coerceAtLeast(1)} 章 · ${formatTimestamp(book.lastReadAt)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(if (tokens.isEink) 3.dp else 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(tokens.cardAltBg)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(book.progressFraction.coerceIn(0.02f, 1f))
                                .height(if (tokens.isEink) 3.dp else 4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "$progressPercent%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            InkGhostIconButton(
                icon = Icons.Outlined.MoreHoriz,
                contentDescription = "书籍操作",
                onClick = onMoreClick
            )
        }
    }
}

@Composable
private fun HomeSettingsPage(
    bookCount: Int,
    preferences: ReaderPreferences,
    onUpdateEinkMode: (Boolean) -> Unit,
    onUpdateUseDynamicColor: (Boolean) -> Unit,
    onUpdateTheme: (ReaderTheme) -> Unit,
    onUpdatePageTurnMode: (PageTurnMode) -> Unit,
    onUpdateVolumeKeyPageTurn: (Boolean) -> Unit,
    onUpdateSpoilerFreeMode: (Boolean) -> Unit,
    onUpdateShowPaperTexture: (Boolean) -> Unit,
    onUpdateShowBottomProgressLine: (Boolean) -> Unit,
    onUpdateCleanerEnabled: (Boolean) -> Unit,
    onUpdateMergeBlankLines: (Boolean) -> Unit,
    onUpdateFixHardLineBreaks: (Boolean) -> Unit,
    onUpdateAddCjkSpacing: (Boolean) -> Unit,
    llmTestState: LlmConnectionTestState,
    onSaveLlmConfig: (baseUrl: String, apiKey: String, model: String) -> Unit,
    onTestLlmConnection: (baseUrl: String, apiKey: String, model: String) -> Unit,
    onResetLlmTestState: () -> Unit,
    onReplayReaderGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalInkDesignTokens.current
    val context = LocalContext.current
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val versionName = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.2.0"
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        InkBoxedGroup(sectionTitle = "外观与护眼") {
            InkSwitchRow(
                title = "E-Ink 墨水屏模式",
                subtitle = "纯白高对比、1px 清晰边框、零阴影与零过场动画",
                icon = Icons.Outlined.Contrast,
                checked = preferences.einkMode,
                onCheckedChange = onUpdateEinkMode
            )
            InkGroupDivider(insetStart = 50.dp)
            InkSwitchRow(
                title = "Material You 动态取色",
                subtitle = when {
                    preferences.einkMode -> "墨水屏模式下暂不启用动态取色"
                    !supportsDynamicColor -> "需要 Android 12 及以上系统支持"
                    else -> "关闭时使用经典「现代纸墨风」配色"
                },
                icon = Icons.Outlined.ColorLens,
                checked = preferences.useDynamicColor && !preferences.einkMode && supportsDynamicColor,
                onCheckedChange = { next ->
                    if (supportsDynamicColor && !preferences.einkMode) {
                        onUpdateUseDynamicColor(next)
                    }
                }
            )
            if (!preferences.einkMode) {
                InkGroupDivider(insetStart = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "默认阅读纸色",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReaderTheme.entries.filter { it != ReaderTheme.E_INK }.forEach { theme ->
                            val selected = preferences.theme == theme
                            val chipShape = RoundedCornerShape(12.dp)
                            val borderColor = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                tokens.borderColor
                            }
                            Box(
                                modifier = Modifier
                                    .clip(chipShape)
                                    .background(Color(theme.backgroundHex))
                                    .border(if (selected) 2.dp else 1.dp, borderColor, chipShape)
                                    .clickable { onUpdateTheme(theme) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = theme.displayName,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = Color(theme.primaryTextHex)
                                )
                            }
                        }
                    }
                }
            }
        }

        InkBoxedGroup(sectionTitle = "阅读与翻页") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (preferences.einkMode) "默认翻页方式（墨水屏推荐无动画）" else "默认翻页方式",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PageTurnMode.entries.forEach { mode ->
                        val selected = preferences.pageTurnMode == mode
                        val pillShape = RoundedCornerShape(12.dp)
                        val bg = when {
                            selected && tokens.isEink -> Color.Black
                            selected -> MaterialTheme.colorScheme.primaryContainer
                            else -> tokens.cardAltBg
                        }
                        val fg = when {
                            selected && tokens.isEink -> Color.White
                            selected -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        val stroke = when {
                            selected && tokens.isEink -> Color.Black
                            selected -> MaterialTheme.colorScheme.primary
                            else -> tokens.borderColor
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(pillShape)
                                .background(bg)
                                .border(if (selected) 1.5.dp else tokens.borderWidth, stroke, pillShape)
                                .clickable { onUpdatePageTurnMode(mode) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.displayName,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = fg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            InkGroupDivider(insetStart = 50.dp)
            InkSwitchRow(
                title = "实体音量键翻页",
                subtitle = "阅读页无弹窗遮挡时可用音量加减键上下翻页",
                icon = Icons.AutoMirrored.Outlined.VolumeUp,
                checked = preferences.volumeKeyPageTurn,
                onCheckedChange = onUpdateVolumeKeyPageTurn
            )
            InkGroupDivider(insetStart = 50.dp)
            InkSwitchRow(
                title = "防剧透进度过滤",
                subtitle = "全书搜索与批注列表默认只展示当前进度之前的内容",
                icon = Icons.Outlined.Shield,
                checked = preferences.spoilerFreeMode,
                onCheckedChange = onUpdateSpoilerFreeMode
            )
            InkGroupDivider(insetStart = 50.dp)
            InkSwitchRow(
                title = "显示纸纹质感",
                subtitle = "非墨水屏模式下在阅读页面叠加细腻纸张肌理",
                icon = Icons.Outlined.Texture,
                checked = preferences.showPaperTexture,
                onCheckedChange = onUpdateShowPaperTexture
            )
            InkGroupDivider(insetStart = 50.dp)
            InkSwitchRow(
                title = "显示底部阅读进度线",
                subtitle = "在阅读页面底边显示全书进度细线",
                icon = Icons.Outlined.LinearScale,
                checked = preferences.showBottomProgressLine,
                onCheckedChange = onUpdateShowBottomProgressLine
            )
        }

        InkBoxedGroup(sectionTitle = "智能排版净化") {
            InkSwitchRow(
                title = "启用排版清洗引擎",
                subtitle = "阅读长篇 TXT 时自动整理混乱空行、断句与间距",
                icon = Icons.Outlined.AutoAwesome,
                checked = preferences.cleanerEnabled,
                onCheckedChange = onUpdateCleanerEnabled
            )
            if (preferences.cleanerEnabled) {
                InkGroupDivider(insetStart = 50.dp)
                InkSwitchRow(
                    title = "合并多余空行",
                    icon = Icons.Outlined.AutoStories,
                    checked = preferences.mergeBlankLines,
                    onCheckedChange = onUpdateMergeBlankLines
                )
                InkGroupDivider(insetStart = 50.dp)
                InkSwitchRow(
                    title = "修复硬换行断句",
                    icon = Icons.Outlined.AutoStories,
                    checked = preferences.fixHardLineBreaks,
                    onCheckedChange = onUpdateFixHardLineBreaks
                )
                InkGroupDivider(insetStart = 50.dp)
                InkSwitchRow(
                    title = "中西文自动留白",
                    icon = Icons.Outlined.AutoStories,
                    checked = preferences.addCjkSpacing,
                    onCheckedChange = onUpdateAddCjkSpacing
                )
            }
        }

        InkBoxedGroup(sectionTitle = "AI 助手配置") {
            var baseUrlInput by remember(preferences.llmBaseUrl) {
                mutableStateOf(preferences.llmBaseUrl)
            }
            var apiKeyInput by remember(preferences.llmApiKey) {
                mutableStateOf(preferences.llmApiKey)
            }
            var modelInput by remember(preferences.llmModel) {
                mutableStateOf(preferences.llmModel)
            }
            var showApiKey by remember { mutableStateOf(false) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "OpenAI 兼容接口（支持 DeepSeek / OpenAI / 本地模型）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = baseUrlInput,
                    onValueChange = {
                        baseUrlInput = it
                        onResetLlmTestState()
                    },
                    label = { Text("API Base URL") },
                    placeholder = { Text("https://api.openai.com/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = {
                        apiKeyInput = it
                        onResetLlmTestState()
                    },
                    label = { Text("API Key") },
                    placeholder = { Text("sk-...") },
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showApiKey) "隐藏密钥" else "显示密钥"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = modelInput,
                    onValueChange = {
                        modelInput = it
                        onResetLlmTestState()
                    },
                    label = { Text("模型名称") },
                    placeholder = { Text("gpt-4o-mini / deepseek-chat") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    InkTieredButton(
                        label = "保存配置",
                        tier = InkButtonTier.SECONDARY,
                        onClick = { onSaveLlmConfig(baseUrlInput, apiKeyInput, modelInput) },
                        modifier = Modifier.weight(1f)
                    )
                    InkTieredButton(
                        label = if (llmTestState is LlmConnectionTestState.Testing) "测试中..." else "保存并测试",
                        tier = InkButtonTier.PRIMARY,
                        onClick = {
                            if (llmTestState !is LlmConnectionTestState.Testing) {
                                onTestLlmConnection(baseUrlInput, apiKeyInput, modelInput)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                when (llmTestState) {
                    LlmConnectionTestState.Idle -> Unit
                    LlmConnectionTestState.Testing -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    is LlmConnectionTestState.Success -> {
                        Text(
                            text = llmTestState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is LlmConnectionTestState.Error -> {
                        Text(
                            text = llmTestState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        InkBoxedGroup(sectionTitle = "关于墨辙") {
            InkActionRow(
                title = "阅读手势与功能引导",
                subtitle = "下次打开任意书籍时重新展示操作引导",
                icon = Icons.Outlined.AutoStories,
                onClick = onReplayReaderGuide
            )
            InkGroupDivider(insetStart = 50.dp)
            InkActionRow(
                title = "本地书库",
                subtitle = "已收录 $bookCount 本离线 TXT 书籍",
                icon = Icons.Outlined.Storage
            )
            InkGroupDivider(insetStart = 50.dp)
            InkActionRow(
                title = "InkTrail · 墨辙",
                subtitle = "v$versionName · 现代纸墨风长篇离线阅读器",
                icon = Icons.Outlined.Info
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun EmptyBookshelfView(
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalInkDesignTokens.current
    val iconShape = RoundedCornerShape(26.dp)
    Column(
        modifier = modifier.padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(92.dp)
                .clip(iconShape)
                .background(
                    if (tokens.isEink) Color.White
                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                )
                .border(tokens.borderWidth, tokens.borderColor, iconShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoStories,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(42.dp)
            )
        }
        Spacer(modifier = Modifier.height(22.dp))
        Text(
            text = "一纸墨痕，静待翻阅",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "导入本地 TXT 文本即可秒开阅读，自动探测编码、智能清洗排版并支持防剧透全文检索。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(26.dp))
        InkTieredButton(
            label = "导入本地 TXT",
            leadingIcon = Icons.Outlined.Add,
            tier = InkButtonTier.PRIMARY,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            onClick = onImportClick
        )
    }
}

@Composable
private fun EmptyFilterOrSearchView(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))
        InkTieredButton(
            label = actionLabel,
            tier = InkButtonTier.SECONDARY,
            onClick = onAction
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookDetailBottomSheet(
    book: Book,
    onOpenBook: () -> Unit,
    onPickCustomCoverImage: () -> Unit,
    onSelectCoverPalette: (Int?) -> Unit,
    onDeleteBook: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalInkDesignTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activePaletteIndex = parseCoverPaletteIndex(book.coverPath)
    val hasCustomImage = isCustomImageCover(book.coverPath)
    val isDefaultCover = book.coverPath == null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.viewBg,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BookCoverCard(
                    book = book,
                    titleFontSize = 11.sp,
                    enforceAspectRatio = false,
                    modifier = Modifier.size(width = 62.dp, height = 91.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.title,
                        fontFamily = LxgwWenKaiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "阅读进度 ${(book.progressFraction * 100).toInt()}% · 第 ${book.currentChapterIndex + 1}/${book.totalChapters.coerceAtLeast(1)} 章",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "已读时长：${formatReadingDuration(book.readingTimeSeconds)} · 最近阅读：${formatTimestamp(book.lastReadAt)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            InkBoxedGroup(sectionTitle = "书籍封面") {
                InkActionRow(
                    title = if (hasCustomImage) "更换自定义封面图片" else "从相册选择封面图片",
                    subtitle = if (hasCustomImage) "已使用本地图片封面" else "支持导入本地图片或选择预设纸墨配色",
                    icon = Icons.Outlined.Image,
                    onClick = onPickCustomCoverImage,
                    trailing = {
                        if (!isDefaultCover) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(tokens.cardAltBg)
                                    .border(tokens.borderWidth, tokens.borderColor, RoundedCornerShape(14.dp))
                                    .clickable { onSelectCoverPalette(null) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.RestartAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "恢复默认",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                )
                InkGroupDivider(insetStart = 16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CoverPaletteSwatch(
                        label = "自动",
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        selected = isDefaultCover,
                        isAuto = true,
                        onClick = { onSelectCoverPalette(null) }
                    )
                    BookCoverPalettes.forEachIndexed { idx, palette ->
                        CoverPaletteSwatch(
                            label = palette.name,
                            color = palette.backgroundColor,
                            textColor = palette.textColor,
                            selected = !hasCustomImage && activePaletteIndex == idx,
                            isAuto = false,
                            onClick = { onSelectCoverPalette(idx) }
                        )
                    }
                }
            }

            InkBoxedGroup(sectionTitle = "书目档案") {
                InkActionRow(
                    title = "文本编码",
                    icon = Icons.Outlined.Description,
                    trailing = {
                        Text(
                            text = book.charsetName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                InkGroupDivider(insetStart = 50.dp)
                InkActionRow(
                    title = "文件体积",
                    icon = Icons.Outlined.Storage,
                    trailing = {
                        Text(
                            text = formatFileSize(book.fileSizeBytes),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                InkGroupDivider(insetStart = 50.dp)
                InkActionRow(
                    title = "章节数量",
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    trailing = {
                        Text(
                            text = "${book.totalChapters.coerceAtLeast(1)} 章",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InkTieredButton(
                    label = "移出书架",
                    leadingIcon = Icons.Outlined.DeleteOutline,
                    tier = InkButtonTier.SECONDARY,
                    secondaryContentColor = MaterialTheme.colorScheme.error,
                    onClick = onDeleteBook,
                    modifier = Modifier.weight(1f)
                )
                InkTieredButton(
                    label = "打开阅读",
                    leadingIcon = Icons.Outlined.AutoStories,
                    tier = InkButtonTier.PRIMARY,
                    onClick = onOpenBook,
                    modifier = Modifier.weight(1.3f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun CoverPaletteSwatch(
    label: String,
    color: Color,
    textColor: Color,
    selected: Boolean,
    isAuto: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalInkDesignTokens.current
    val shape = RoundedCornerShape(10.dp)
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else tokens.borderColor

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 42.dp, height = 46.dp)
                .clip(shape)
                .background(color)
                .border(if (selected) 2.dp else 1.dp, borderColor, shape),
            contentAlignment = Alignment.Center
        ) {
            when {
                selected -> {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                isAuto -> {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun ImportProgressDialog(progress: ImportProgress) {
    val tokens = LocalInkDesignTokens.current
    val (stageTitle, stageFraction) = when (progress) {
        is ImportProgress.Copying -> {
            val total = progress.totalBytes
            val ratio = if (total != null && total > 0L) {
                (progress.bytesCopied.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            } else null
            "正在拷贝文本 (${formatFileSize(progress.bytesCopied)})" to ratio
        }
        ImportProgress.DetectingEncoding -> "正在自动探测文本编码…" to null
        ImportProgress.IndexingChapters -> "正在流式扫描章节索引…" to null
        ImportProgress.SavingToDatabase -> "正在写入离线书库…" to null
        is ImportProgress.Completed -> "导入完成" to 1f
        is ImportProgress.Failed -> "导入失败" to 0f
    }

    AlertDialog(
        onDismissRequest = {},
        containerColor = tokens.cardBg,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "导入本地 TXT",
                fontFamily = LxgwWenKaiFontFamily,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stageTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))
                if (stageFraction != null) {
                    LinearProgressIndicator(
                        progress = { stageFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun DeleteBookConfirmDialog(
    bookTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalInkDesignTokens.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.cardBg,
        title = {
            Text(
                text = "移出书架",
                fontFamily = LxgwWenKaiFontFamily,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Text("确定要将《$bookTitle》从书架移除吗？书籍缓存文件及关联的章节索引与划线批注将一并删除。")
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("确认移除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.getDefault(), "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}

private fun formatTimestamp(epochMillis: Long): String {
    if (epochMillis <= 0L) return "刚刚"
    val formatter = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    return formatter.format(Date(epochMillis))
}
