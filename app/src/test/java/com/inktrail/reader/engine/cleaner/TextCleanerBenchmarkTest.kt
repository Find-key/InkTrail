package com.inktrail.reader.engine.cleaner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.management.ManagementFactory
import kotlin.math.ceil

/**
 * Lightweight JVM benchmark comparing [TextCleaner.clean] vs [TextCleaner.cleanWithMapping]
 * across 50 KB and 500 KB realistic chapter texts without introducing external benchmark dependencies.
 *
 * Environment caveats:
 * - Runs on host desktop JVM (JDK 21 HotSpot), not Android ART; absolute latencies will differ on mobile CPUs.
 * - Runs inside Gradle's unit-test JVM without JMH fork isolation; GC pauses and OS scheduling add variance.
 * - Treat timing ratios and thread-allocated byte deltas as directional engineering measurements.
 */
class TextCleanerBenchmarkTest {

    private val cleaner = TextCleaner()

    private val fullOptions = TextCleanerOptions(
        enabled = true,
        mergeBlankLines = true,
        fixHardLineBreaks = true,
        addCjkSpacing = true,
        normalizeParagraphIndent = true
    )

    private data class TimingStats(
        val minMs: Double,
        val medianMs: Double,
        val p95Ms: Double,
        val meanMs: Double,
        val allocBytesPerRun: Long?
    )

    @Test
    fun `benchmark clean vs cleanWithMapping on 50KB and 500KB normal and heavy-cleaning texts`() {
        val scenarios = listOf(
            Triple("50KB_normal_clean", buildNormalCleanText(targetUtf8Bytes = 50 * 1024), true),
            Triple("50KB_dirty_heavy", buildDirtyHeavyText(targetUtf8Bytes = 50 * 1024), false),
            Triple("500KB_normal_clean", buildNormalCleanText(targetUtf8Bytes = 500 * 1024), true),
            Triple("500KB_dirty_heavy", buildDirtyHeavyText(targetUtf8Bytes = 500 * 1024), false)
        )

        val report = StringBuilder()
        report.appendLine("=== InkTrail TextCleaner JVM Benchmark ===")
        report.appendLine("JVM: ${System.getProperty("java.vm.name")} ${System.getProperty("java.version")} | OS: ${System.getProperty("os.name")}")
        report.appendLine(
            "%-20s | %8s | %8s | %10s | %10s | %7s | %11s | %11s | %11s".format(
                "Scenario", "UTF8_KB", "Chars", "clean_med", "map_med", "ratio", "clean_alloc", "map_alloc", "map_retained"
            )
        )

        var blackhole = 0L

        for ((name, rawText, expectIdentity) in scenarios) {
            val utf8Bytes = rawText.toByteArray(Charsets.UTF_8).size
            val expectedClean = cleaner.clean(rawText, fullOptions)
            val initialMapped = cleaner.cleanWithMapping(rawText, fullOptions)
            assertEquals("clean() vs cleanWithMapping().text mismatch on $name", expectedClean, initialMapped.text)
            assertEquals(rawText.length, initialMapped.mapping.sourceLength)
            assertEquals(initialMapped.text.length, initialMapped.mapping.displayLength)
            if (expectIdentity) {
                assertTrue("Expected identity fast path on $name", initialMapped.mapping.isIdentity)
            } else {
                assertFalse("Expected non-identity mapping on $name", initialMapped.mapping.isIdentity)
            }

            val isLarge = utf8Bytes >= 250 * 1024
            val warmupRuns = if (isLarge) 3 else 6
            val measuredRuns = if (isLarge) 7 else 15

            val cleanStats = measure(warmupRuns, measuredRuns) {
                val out = cleaner.clean(rawText, fullOptions)
                blackhole = blackhole xor out.length.toLong()
            }
            val mappedStats = measure(warmupRuns, measuredRuns) {
                val out = cleaner.cleanWithMapping(rawText, fullOptions)
                blackhole = blackhole xor (out.text.length.toLong() + out.mapping.displayLength.toLong())
            }

            // Analytical retained heap overhead of TextOffsetMapping arrays:
            // identity -> 0 bytes; non-identity -> 2 IntArrays (srcStart + srcEnd) = 8 * displayLength bytes (+ ~32B headers)
            val retainedMappingBytes = if (initialMapped.mapping.isIdentity) {
                0L
            } else {
                initialMapped.mapping.displayLength.toLong() * 8L + 32L
            }

            val ratio = if (cleanStats.medianMs > 0.0) mappedStats.medianMs / cleanStats.medianMs else 0.0
            report.appendLine(
                "%-20s | %6.1fKB | %8d | %8.2fms | %8.2fms | %6.2fx | %9sKB | %9sKB | %9.1fKB".format(
                    name,
                    utf8Bytes / 1024.0,
                    rawText.length,
                    cleanStats.medianMs,
                    mappedStats.medianMs,
                    ratio,
                    formatKb(cleanStats.allocBytesPerRun),
                    formatKb(mappedStats.allocBytesPerRun),
                    retainedMappingBytes / 1024.0
                )
            )
            report.appendLine(
                "  detail [$name]: clean(min=%.2fms p95=%.2fms mean=%.2fms) | cleanWithMapping(min=%.2fms p95=%.2fms mean=%.2fms) | isIdentity=%s"
                    .format(
                        cleanStats.minMs,
                        cleanStats.p95Ms,
                        cleanStats.meanMs,
                        mappedStats.minMs,
                        mappedStats.p95Ms,
                        mappedStats.meanMs,
                        initialMapped.mapping.isIdentity
                    )
            )
        }

        // Prevent JIT from eliminating blackhole
        assertTrue(blackhole != Long.MIN_VALUE)
        println(report.toString())
    }

    private fun measure(warmupRuns: Int, measuredRuns: Int, block: () -> Unit): TimingStats {
        repeat(warmupRuns) { block() }

        val threadMxBean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        val allocSupported = threadMxBean?.isThreadAllocatedMemorySupported == true &&
            threadMxBean.isThreadAllocatedMemoryEnabled
        val tid = Thread.currentThread().id

        val samplesNs = LongArray(measuredRuns)
        var totalAllocBytes = 0L

        for (i in 0 until measuredRuns) {
            val allocBefore = if (allocSupported) threadMxBean!!.getThreadAllocatedBytes(tid) else -1L
            val t0 = System.nanoTime()
            block()
            val t1 = System.nanoTime()
            val allocAfter = if (allocSupported) threadMxBean!!.getThreadAllocatedBytes(tid) else -1L

            samplesNs[i] = t1 - t0
            if (allocSupported && allocBefore >= 0L && allocAfter >= allocBefore) {
                totalAllocBytes += (allocAfter - allocBefore)
            }
        }

        samplesNs.sort()
        val minMs = samplesNs.first() / 1_000_000.0
        val medianMs = samplesNs[measuredRuns / 2] / 1_000_000.0
        val p95Idx = (ceil(measuredRuns * 0.95).toInt() - 1).coerceIn(0, measuredRuns - 1)
        val p95Ms = samplesNs[p95Idx] / 1_000_000.0
        val meanMs = samplesNs.average() / 1_000_000.0
        val avgAlloc = if (allocSupported) totalAllocBytes / measuredRuns else null

        return TimingStats(
            minMs = minMs,
            medianMs = medianMs,
            p95Ms = p95Ms,
            meanMs = meanMs,
            allocBytesPerRun = avgAlloc
        )
    }

    private fun formatKb(bytes: Long?): String =
        if (bytes == null) "N/A" else "%.1f".format(bytes / 1024.0)

    /**
     * Generates clean LF-only Chinese/English novel prose that requires zero modifications
     * under [fullOptions] (already normalized newlines, no trailing spaces, proper `\u3000\u3000`
     * paragraph indentation, proper CJK-Latin spacing, single blank line between paragraphs).
     */
    private fun buildNormalCleanText(targetUtf8Bytes: Int): String {
        val paragraphs = listOf(
            "第一章 寒江孤影",
            "\u3000\u3000夜色渐深，江面浮起一层薄雾，远岸灯火在微风中摇曳不定。少年凭栏远眺，手中紧握着那卷泛黄的古籍。",
            "\u3000\u3000他在笔记本上记录下版本 2026 的修订说明，顺手核对了 Android 与 Kotlin 的排版参数，确认字距与行高皆无偏差。",
            "\u3000\u3000“明日拂晓便启程吧。”老者合上书页，语气平和而坚定，“山路虽远，一步一印终能抵达。”",
            "\u3000\u3000窗外竹影婆娑，墨香在静谧的书房里缓缓散开，仿佛将整座江南的秋意都收进了方寸纸页之间。"
        )
        val sb = StringBuilder(targetUtf8Bytes / 2)
        var byteCount = 0
        var idx = 0
        while (byteCount < targetUtf8Bytes) {
            val block = paragraphs[idx % paragraphs.size]
            if (sb.isNotEmpty()) {
                sb.append("\n\n")
                byteCount += 2
            }
            sb.append(block)
            byteCount += block.toByteArray(Charsets.UTF_8).size
            idx++
        }
        return sb.toString()
    }

    /**
     * Generates realistic messy web-novel TXT requiring all 5 cleaning steps:
     * leading BOM, CRLF/CR newlines, trailing spaces, hard-wrapped CJK & ASCII lines,
     * consecutive blank lines, unspaced CJK-Latin/digit boundaries, and mixed space/tab indents.
     */
    private fun buildDirtyHeavyText(targetUtf8Bytes: Int): String {
        val blocks = listOf(
            "  第一章 风雪夜归人   \r\n\r\n\r\n",
            "  少年推开木窗，只见   \r\n远处山峦银装素裹，寒风卷着细雪\r\n掠过檐角。   \r\n\r\n\r\n",
            "\t他在2026年用Kotlin编写Android阅读器，支持UTF8编码\r\n以及50MB超大TXT文件秒开。  \r",
            "  broken\r\n English\r\n sentence wrapped across\r\n multiple lines for testing.   \r\n\r\n\r\n",
            "    “听闻前方驿站尚有灯火，”行者抖落肩头积雪，\r\n“不如先行歇脚，明晨再赶路。”  \r\n"
        )
        val sb = StringBuilder(targetUtf8Bytes / 2)
        sb.append('\uFEFF')
        var byteCount = 3
        var idx = 0
        while (byteCount < targetUtf8Bytes) {
            val block = blocks[idx % blocks.size]
            sb.append(block)
            byteCount += block.toByteArray(Charsets.UTF_8).size
            idx++
        }
        return sb.toString()
    }
}
