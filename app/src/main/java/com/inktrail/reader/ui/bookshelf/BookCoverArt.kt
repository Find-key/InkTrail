package com.inktrail.reader.ui.bookshelf

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inktrail.reader.data.local.storage.AndroidBookFileStorage
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.ui.theme.LocalInkDesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.absoluteValue

data class BookCoverStylePalette(
    val name: String,
    val backgroundColor: Color,
    val textColor: Color
)

private val EinkCoverPalette = BookCoverStylePalette(
    name = "水墨",
    backgroundColor = Color.White,
    textColor = Color.Black
)

val BookCoverPalettes = listOf(
    BookCoverStylePalette(
        name = "宣纸米",
        backgroundColor = Color(0xFFEDE7DC),
        textColor = Color(0xFF2B2B2E)
    ),
    BookCoverStylePalette(
        name = "竹青灰",
        backgroundColor = Color(0xFFD8E0DC),
        textColor = Color(0xFF1F2D27)
    ),
    BookCoverStylePalette(
        name = "黛蓝",
        backgroundColor = Color(0xFF2C3E50),
        textColor = Color(0xFFF4F6F8)
    ),
    BookCoverStylePalette(
        name = "松烟墨",
        backgroundColor = Color(0xFF2B2B2E),
        textColor = Color(0xFFEFECE6)
    ),
    BookCoverStylePalette(
        name = "陶土棕",
        backgroundColor = Color(0xFFDFCFC2),
        textColor = Color(0xFF382A20)
    ),
    BookCoverStylePalette(
        name = "雾霾蓝",
        backgroundColor = Color(0xFFD6DEE6),
        textColor = Color(0xFF22303C)
    )
)

private object CoverBitmapCache {
    private val cache = LruCache<String, ImageBitmap>(24)

    fun get(path: String): ImageBitmap? = cache.get(path)

    fun put(path: String, bmp: ImageBitmap) {
        cache.put(path, bmp)
    }
}

fun parseCoverPaletteIndex(coverPath: String?): Int? {
    if (coverPath == null || !coverPath.startsWith(AndroidBookFileStorage.PALETTE_PREFIX)) return null
    val idx = coverPath.removePrefix(AndroidBookFileStorage.PALETTE_PREFIX).toIntOrNull() ?: return null
    return idx.takeIf { it in BookCoverPalettes.indices }
}

fun isCustomImageCover(coverPath: String?): Boolean {
    return !coverPath.isNullOrBlank() && !coverPath.startsWith(AndroidBookFileStorage.PALETTE_PREFIX)
}

/**
 * Physical book cover card with 0.68f aspect ratio, asymmetric bookbinding corners,
 * 10.dp left spine crease gradient, 6 low-saturation literary palettes, and custom image support.
 */
@Composable
fun BookCoverCard(
    book: Book,
    modifier: Modifier = Modifier,
    titleFontSize: TextUnit = 15.sp,
    enforceAspectRatio: Boolean = true
) {
    val isEink = LocalInkDesignTokens.current.isEink
    val explicitPaletteIndex = parseCoverPaletteIndex(book.coverPath)
    val palette = remember(book.title, explicitPaletteIndex, isEink) {
        when {
            isEink -> EinkCoverPalette
            explicitPaletteIndex != null -> BookCoverPalettes[explicitPaletteIndex]
            else -> BookCoverPalettes[(book.title.hashCode().toLong().absoluteValue % BookCoverPalettes.size).toInt()]
        }
    }

    val imagePath = book.coverPath?.takeIf { isCustomImageCover(it) }
    val customBitmap by produceState<ImageBitmap?>(initialValue = imagePath?.let { CoverBitmapCache.get(it) }, imagePath) {
        if (imagePath == null) {
            value = null
            return@produceState
        }
        val cached = CoverBitmapCache.get(imagePath)
        if (cached != null) {
            value = cached
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val file = File(imagePath)
            if (!file.exists() || !file.isFile) return@withContext null
            runCatching {
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()?.also {
                    CoverBitmapCache.put(imagePath, it)
                }
            }.getOrNull()
        }
    }

    val shape = RoundedCornerShape(
        topStart = 2.dp,
        bottomStart = 2.dp,
        topEnd = 8.dp,
        bottomEnd = 8.dp
    )

    val ratioModifier = if (enforceAspectRatio) modifier.aspectRatio(0.68f) else modifier
    val styledModifier = if (isEink) {
        ratioModifier
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color.Black, shape)
    } else {
        ratioModifier
            .shadow(
                elevation = 4.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.24f),
                clip = false
            )
            .clip(shape)
            .background(palette.backgroundColor)
    }

    val grayscaleFilter = remember(isEink) {
        if (isEink) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        } else {
            null
        }
    }

    BoxWithConstraints(modifier = styledModifier) {
        val isCompact = maxWidth < 85.dp
        val spineWidth = if (isCompact) 6.dp else 10.dp
        val effectiveTitleSize = if (isCompact) 10.sp else titleFontSize
        val topPad = if (isCompact) 9.dp else 18.dp
        val horizontalPad = if (isCompact) 8.dp else 12.dp
        val dividerWidth = if (isCompact) 14.dp else 24.dp
        val dividerTopGap = if (isCompact) 5.dp else 8.dp

        val loadedImage = customBitmap
        if (loadedImage != null) {
            Image(
                bitmap = loadedImage,
                contentDescription = book.title,
                contentScale = ContentScale.Crop,
                colorFilter = grayscaleFilter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topPad, start = horizontalPad, end = horizontalPad, bottom = 8.dp)
            ) {
                Text(
                    text = book.title,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = effectiveTitleSize,
                    lineHeight = effectiveTitleSize * 1.28f,
                    color = palette.textColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(dividerTopGap))
                Box(
                    modifier = Modifier
                        .width(dividerWidth)
                        .height(1.dp)
                        .background(palette.textColor.copy(alpha = 0.35f))
                )
            }
        }

        // Left spine crease gradient (Black 12% -> White 15% -> Transparent)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(spineWidth)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = if (isEink) 0.24f else 0.12f),
                            Color.White.copy(alpha = if (isEink) 0.0f else 0.15f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Bottom 3.dp minimal reading progress bar flush against edge
        val progress = book.progressFraction.coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(3.dp)
                .background(
                    when {
                        isEink -> Color(0xFFE2E2E2)
                        loadedImage != null -> Color.Black.copy(alpha = 0.22f)
                        else -> palette.textColor.copy(alpha = 0.10f)
                    }
                )
        ) {
            if (progress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(
                            when {
                                isEink -> Color.Black
                                loadedImage != null -> Color.White.copy(alpha = 0.90f)
                                else -> palette.textColor.copy(alpha = 0.55f)
                            }
                        )
                )
            }
        }
    }
}
