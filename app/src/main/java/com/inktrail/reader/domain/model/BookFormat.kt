package com.inktrail.reader.domain.model

/**
 * Container format of an imported book. Reading always happens against normalized plain text,
 * so this only drives display and import-time behaviour.
 */
enum class BookFormat {
    TXT,
    EPUB,
    MOBI
}
