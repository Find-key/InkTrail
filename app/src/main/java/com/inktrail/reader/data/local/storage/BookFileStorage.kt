package com.inktrail.reader.data.local.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

data class CopiedBookFile(
    val title: String,
    val filePath: String,
    val fileSizeBytes: Long
)

class EmptyBookException(message: String = "导入的文本文件为空") : IOException(message)

interface BookFileStorage {
    fun copyFromUri(
        uriString: String,
        bookId: String,
        onProgress: (bytesCopied: Long, totalBytes: Long?) -> Unit = { _, _ -> }
    ): CopiedBookFile

    fun openInputStream(filePath: String): InputStream

    fun deleteBookFile(filePath: String): Boolean

    fun saveCoverImageFromUri(bookId: String, uriString: String): String

    fun saveCoverImageFromFile(bookId: String, sourceFile: File): String

    fun deleteCoverFile(coverPath: String?): Boolean

    /** App-private directory holding extracted EPUB/MOBI images for one book. */
    fun imagesDir(bookId: String): File

    fun deleteImagesDir(bookId: String): Boolean

    /**
     * Writes normalized plain text (with inline image placeholders) and returns the new file path.
     * Used when converting a rich book into the byte-offset TXT pipeline.
     */
    fun writeNormalizedText(bookId: String, text: String): File
}

@Singleton
class AndroidBookFileStorage @Inject constructor(
    @ApplicationContext private val context: Context
) : BookFileStorage {

    override fun copyFromUri(
        uriString: String,
        bookId: String,
        onProgress: (bytesCopied: Long, totalBytes: Long?) -> Unit
    ): CopiedBookFile {
        val uri = Uri.parse(uriString)
        val booksDir = File(context.filesDir, BOOKS_DIR_NAME).apply { mkdirs() }
        val targetFile = File(booksDir, "$bookId.txt")

        val metadata = queryMetadata(uri)
        val rawTitle = metadata.displayName ?: uri.lastPathSegment ?: DEFAULT_BOOK_TITLE
        val cleanTitle = deriveBookTitle(rawTitle)

        // Preserve the original extension so the format detector can sniff it reliably later.
        val originalExt = rawTitle.substringAfterLast('.', "")
            .lowercase()
            .takeIf { it.isNotEmpty() && it.length <= 5 && it.all(Char::isLetterOrDigit) }
            ?: "bin"
        val storedFile = File(booksDir, "$bookId.$originalExt").also {
            if (targetFile.exists()) targetFile.delete()
        }

        var totalCopied = 0L
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("无法打开所选文件，可能缺少读取权限")

            input.use { source ->
                FileOutputStream(storedFile).use { output ->
                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                    onProgress(0L, metadata.sizeBytes)
                    while (true) {
                        val read = source.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        totalCopied += read
                        onProgress(totalCopied, metadata.sizeBytes)
                    }
                    output.flush()
                }
            }

            if (totalCopied <= 0L) {
                storedFile.delete()
                throw EmptyBookException()
            }

            return CopiedBookFile(
                title = cleanTitle,
                filePath = storedFile.absolutePath,
                fileSizeBytes = totalCopied
            )
        } catch (t: Throwable) {
            storedFile.delete()
            throw t
        }
    }

    override fun imagesDir(bookId: String): File =
        File(File(context.filesDir, BOOKS_DIR_NAME), "$bookId.images").apply { mkdirs() }

    override fun deleteImagesDir(bookId: String): Boolean {
        val dir = File(File(context.filesDir, BOOKS_DIR_NAME), "$bookId.images")
        return !dir.exists() || dir.deleteRecursively()
    }

    override fun writeNormalizedText(bookId: String, text: String): File {
        val booksDir = File(context.filesDir, BOOKS_DIR_NAME).apply { mkdirs() }
        val target = File(booksDir, "$bookId.txt")
        target.writeText(text, Charsets.UTF_8)
        return target
    }

    override fun openInputStream(filePath: String): InputStream {
        val file = File(filePath)
        if (!file.exists() || !file.isFile) {
            throw BookFileMissingException(filePath)
        }
        return BufferedInputStream(FileInputStream(file), STREAM_BUFFER_SIZE)
    }

    override fun deleteBookFile(filePath: String): Boolean {
        val file = File(filePath)
        return if (file.exists()) file.delete() else true
    }

    override fun saveCoverImageFromUri(bookId: String, uriString: String): String {
        val uri = Uri.parse(uriString)
        return saveCoverFromStream(bookId) { context.contentResolver.openInputStream(uri) }
    }

    override fun saveCoverImageFromFile(bookId: String, sourceFile: File): String {
        return saveCoverFromStream(bookId) {
            if (sourceFile.exists()) FileInputStream(sourceFile) else null
        }
    }

    private fun saveCoverFromStream(bookId: String, openStream: () -> InputStream?): String {
        val coversDir = File(context.filesDir, COVERS_DIR_NAME).apply { mkdirs() }
        // Clean up older cover files for this book
        coversDir.listFiles()?.forEach { existing ->
            if (existing.name.startsWith("${bookId}_")) {
                existing.delete()
            }
        }
        val targetFile = File(coversDir, "${bookId}_${System.currentTimeMillis()}.jpg")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = openStream() ?: throw IOException("无法读取所选封面图片")
        boundsStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }

        val maxDim = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > MAX_COVER_DIMENSION_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = openStream()?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IOException("无法解码所选封面图片")

        try {
            val scaled = if (max(bitmap.width, bitmap.height) > MAX_COVER_DIMENSION_PX) {
                val ratio = MAX_COVER_DIMENSION_PX.toFloat() / max(bitmap.width, bitmap.height).toFloat()
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            try {
                FileOutputStream(targetFile).use { out ->
                    if (!scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)) {
                        throw IOException("保存封面图片失败")
                    }
                    out.flush()
                }
            } finally {
                if (scaled !== bitmap) scaled.recycle()
            }
        } finally {
            bitmap.recycle()
        }
        return targetFile.absolutePath
    }

    override fun deleteCoverFile(coverPath: String?): Boolean {
        if (coverPath.isNullOrBlank() || coverPath.startsWith(PALETTE_PREFIX)) return true
        val file = File(coverPath)
        return if (file.exists()) file.delete() else true
    }

    private data class UriMetadata(
        val displayName: String?,
        val sizeBytes: Long?
    )

    private fun queryMetadata(uri: Uri): UriMetadata {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return UriMetadata(null, null)
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else null
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else null
                UriMetadata(name, size?.takeIf { it > 0L })
            } ?: UriMetadata(null, null)
        } catch (_: Exception) {
            UriMetadata(null, null)
        }
    }

    companion object {
        private const val BOOKS_DIR_NAME = "books"
        private const val COVERS_DIR_NAME = "covers"
        private const val MAX_COVER_DIMENSION_PX = 720
        const val PALETTE_PREFIX = "palette:"
        private const val DEFAULT_BOOK_TITLE = "未命名书籍"
        private const val COPY_BUFFER_SIZE = 16 * 1024
        private const val STREAM_BUFFER_SIZE = 16 * 1024

        internal fun deriveBookTitle(rawName: String): String {
            val trimmed = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
            val stripped = if (trimmed.endsWith(".txt", ignoreCase = true)) {
                trimmed.dropLast(4).trim()
            } else {
                trimmed
            }
            return stripped.ifEmpty { DEFAULT_BOOK_TITLE }
        }
    }
}
