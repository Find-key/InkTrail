package com.inktrail.reader.engine.importer

/**
 * Reads pixel dimensions from PNG / JPEG / GIF / WEBP headers without decoding the image.
 *
 * Lives in the pure-Kotlin engine layer (no `android.graphics`) so the aspect ratio can be baked
 * into an [InlineImageMarker] at import time and unit-tested on the JVM.
 */
object ImageDimensionSniffer {

    data class Size(val width: Int, val height: Int)

    internal fun markerFor(file: java.io.File): String {
        val header = ByteArray(minOf(file.length(), 128 * 1024L).toInt())
        java.io.DataInputStream(file.inputStream()).use { it.readFully(header) }
        val size = sniff(header)
        return InlineImageMarker.encode(file.name, size?.width ?: 0, size?.height ?: 0)
    }

    fun sniff(bytes: ByteArray): Size? {
        if (bytes.size < 24) return null
        return sniffPng(bytes)
            ?: sniffGif(bytes)
            ?: sniffWebp(bytes)
            ?: sniffJpeg(bytes)
    }

    private fun u8(b: ByteArray, i: Int): Int = b[i].toInt() and 0xFF

    private fun be16(b: ByteArray, i: Int): Int = (u8(b, i) shl 8) or u8(b, i + 1)

    private fun be32(b: ByteArray, i: Int): Int =
        (u8(b, i) shl 24) or (u8(b, i + 1) shl 16) or (u8(b, i + 2) shl 8) or u8(b, i + 3)

    private fun le16(b: ByteArray, i: Int): Int = u8(b, i) or (u8(b, i + 1) shl 8)

    private fun sniffPng(b: ByteArray): Size? {
        val sig = intArrayOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        if (b.size < 24) return null
        for (i in sig.indices) if (u8(b, i) != sig[i]) return null
        // IHDR width/height are big-endian at byte 16 and 20.
        val w = be32(b, 16)
        val h = be32(b, 20)
        return if (w > 0 && h > 0) Size(w, h) else null
    }

    private fun sniffGif(b: ByteArray): Size? {
        if (u8(b, 0) != 'G'.code || u8(b, 1) != 'I'.code || u8(b, 2) != 'F'.code) return null
        if (b.size < 10) return null
        val w = le16(b, 6)
        val h = le16(b, 8)
        return if (w > 0 && h > 0) Size(w, h) else null
    }

    private fun sniffWebp(b: ByteArray): Size? {
        if (b.size < 30) return null
        if (u8(b, 0) != 'R'.code || u8(b, 1) != 'I'.code || u8(b, 8) != 'W'.code || u8(b, 9) != 'E'.code) return null
        val chunk = String(b, 12, 4, Charsets.US_ASCII)
        return when (chunk) {
            "VP8 " -> {
                val w = le16(b, 26) and 0x3FFF
                val h = le16(b, 28) and 0x3FFF
                if (w > 0 && h > 0) Size(w, h) else null
            }
            "VP8L" -> {
                val bits = (u8(b, 21) shl 16) or (u8(b, 22) shl 8) or u8(b, 23)
                val w = (bits and 0x3FFF) + 1
                val h = ((bits shr 14) and 0x3FFF) + 1
                if (w > 0 && h > 0) Size(w, h) else null
            }
            "VP8X" -> {
                val w = (u8(b, 24) or (u8(b, 25) shl 8) or (u8(b, 26) shl 16)) + 1
                val h = (u8(b, 27) or (u8(b, 28) shl 8) or (u8(b, 29) shl 16)) + 1
                if (w > 0 && h > 0) Size(w, h) else null
            }
            else -> null
        }
    }

    private fun sniffJpeg(b: ByteArray): Size? {
        if (u8(b, 0) != 0xFF || u8(b, 1) != 0xD8) return null
        var i = 2
        while (i + 9 < b.size) {
            if (u8(b, i) != 0xFF) { i++; continue }
            val marker = u8(b, i + 1)
            // Standalone markers carry no length field.
            if (marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7) { i += 2; continue }
            val segLen = be16(b, i + 2)
            if (segLen < 2) return null
            // SOF0..SOF15 excluding DHT(C4), JPG(C8), DAC(CC) carry the frame dimensions.
            val isSof = marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC
            if (isSof) {
                if (i + 9 > b.size) return null
                val h = be16(b, i + 5)
                val w = be16(b, i + 7)
                return if (w > 0 && h > 0) Size(w, h) else null
            }
            i += 2 + segLen
        }
        return null
    }
}
