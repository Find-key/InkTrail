package com.inktrail.reader.ui.bookshelf

import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.ImportProgress
import com.inktrail.reader.domain.model.ReaderPreferences

enum class HomeTab(val label: String) {
    BOOKSHELF("书架"),
    STATS("统计"),
    SETTINGS("设置")
}

enum class BookshelfSortOrder(val label: String) {
    LAST_READ("最近阅读"),
    IMPORTED_AT("最近导入"),
    TITLE("书名排序"),
    PROGRESS("阅读进度")
}

enum class BookshelfFilter(val label: String) {
    ALL("全部"),
    READING("在读"),
    UNREAD("未读"),
    FINISHED("已读完")
}

sealed interface LlmConnectionTestState {
    data object Idle : LlmConnectionTestState
    data object Testing : LlmConnectionTestState
    data class Success(val message: String) : LlmConnectionTestState
    data class Error(val message: String) : LlmConnectionTestState
}

data class BookshelfUiState(
    val books: List<Book> = emptyList(),
    val isLoading: Boolean = true,
    val isGridMode: Boolean = true,
    val searchQuery: String = "",
    val isSearchBarVisible: Boolean = false,
    val sortOrder: BookshelfSortOrder = BookshelfSortOrder.LAST_READ,
    val filter: BookshelfFilter = BookshelfFilter.ALL,
    val selectedTab: HomeTab = HomeTab.BOOKSHELF,
    val preferences: ReaderPreferences = ReaderPreferences(),
    val useDynamicColor: Boolean = ReaderPreferences.DEFAULT_USE_DYNAMIC_COLOR,
    val einkMode: Boolean = false,
    val heroChapterTitle: String? = null,
    val infoBook: Book? = null,
    val importProgress: ImportProgress? = null,
    val pendingDeleteBook: Book? = null,
    val errorMessage: String? = null,
    val llmTestState: LlmConnectionTestState = LlmConnectionTestState.Idle
) {
    val isImporting: Boolean
        get() = importProgress != null &&
            importProgress !is ImportProgress.Completed &&
            importProgress !is ImportProgress.Failed

    val heroBook: Book?
        get() {
            if (books.isEmpty() || searchQuery.isNotBlank() || filter != BookshelfFilter.ALL) return null
            return books.filter { it.lastReadAt > 0L }.maxByOrNull { it.lastReadAt }
                ?: books.firstOrNull()
        }

    fun countForFilter(target: BookshelfFilter): Int = when (target) {
        BookshelfFilter.ALL -> books.size
        BookshelfFilter.READING -> books.count { !it.isUnread() && !it.isFinished() }
        BookshelfFilter.UNREAD -> books.count { it.isUnread() }
        BookshelfFilter.FINISHED -> books.count { it.isFinished() }
    }

    val displayedBooks: List<Book>
        get() {
            val query = searchQuery.trim()
            val byFilter = when (filter) {
                BookshelfFilter.ALL -> books
                BookshelfFilter.READING -> books.filter { !it.isUnread() && !it.isFinished() }
                BookshelfFilter.UNREAD -> books.filter { it.isUnread() }
                BookshelfFilter.FINISHED -> books.filter { it.isFinished() }
            }
            val filtered = if (query.isEmpty()) {
                byFilter
            } else {
                byFilter.filter { it.title.contains(query, ignoreCase = true) }
            }
            return when (sortOrder) {
                BookshelfSortOrder.LAST_READ -> filtered.sortedWith(
                    compareByDescending<Book> { it.lastReadAt }.thenByDescending { it.createdAt }
                )
                BookshelfSortOrder.IMPORTED_AT -> filtered.sortedByDescending { it.createdAt }
                BookshelfSortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
                BookshelfSortOrder.PROGRESS -> filtered.sortedByDescending { it.progressFraction }
            }
        }
}

internal fun Book.isUnread(): Boolean = currentChapterIndex == 0 && currentCharOffset == 0

internal fun Book.isFinished(): Boolean =
    totalChapters > 1 && currentChapterIndex >= totalChapters - 1

