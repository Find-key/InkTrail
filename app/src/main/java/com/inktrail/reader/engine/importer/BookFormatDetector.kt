package com.inktrail.reader.engine.importer

import java.io.File

/**
 * Detects the container format of an imported book by sniffing its magic bytes, independent of the
 * (often wrong) MIME type reported by the SAF document picker.
 */
enum class BookFormat {
    TXT,
    EPUB,
    MOBI
}

object BookFormatDetector {

    fun detect(file: File, declaredName: String? = null): BookFormat {
        val header = readHeader(file, 68)
        return detectFromHeader(header, declaredName)
    }

    fun detectFromHeader(header: ByteArray, declaredName: String? = null): BookFormat {
        // ZIP local file header "PK\u0003\u0004"
        if (header.size >= 4 &&
            header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
        ) {
            return BookFormat.EPUB
        }
        // PalmDB signature "BOOKMOBI" sits at offset 60.
        if (header.size >= 68) {
            val sig = String(header, 60, 8, Charsets.US_ASCII)
            if (sig == "BOOKMOBI" || sig == "TEXtREAd") {
                return BookFormat.MOBI
            }
        }
        return when (declaredName?.substringAfterLast('.', "")?.lowercase()) {
            "epub" -> BookFormat.EPUB
            "mobi", "azw", "prc" -> BookFormat.MOBI
            else -> BookFormat.TXT
        }
    }

    private fun readHeader(file: File, size: Int): ByteArray {
        if (!file.exists() || !file.isFile) return ByteArray(0)
        return file.inputStream().use { stream ->
            val buffer = ByteArray(size)
            var read = 0
            while (read < size) {
                val n = stream.read(buffer, read, size - read)
                if (n <= 0) break
                read += n
            }
            if (read == size) buffer else buffer.copyOf(read)
        }
    }
}
