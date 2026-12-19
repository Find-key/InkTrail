package com.inktrail.reader.ui.reader

/** Power-of-two downsampling for ContentScale.Fit; cap each decoded ARGB image at ~16 MiB. */
internal fun inlineImageSampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Int {
    require(width > 0 && height > 0 && targetWidth > 0 && targetHeight > 0)
    var sample = 1
    while (sample < (1 shl 30)) {
        val w = (width.toLong() + sample - 1) / sample
        val h = (height.toLong() + sample - 1) / sample
        if (w * h <= 4_194_304L && w < targetWidth * 2L && h < targetHeight * 2L) break
        sample *= 2
    }
    return sample
}
