package com.inktrail.reader.engine.cleaner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TextOffsetMappingPropertyTest {

    private val cleaner = TextCleaner()

    private val all32Options: List<TextCleanerOptions> = buildList {
        for (enabled in listOf(false, true)) {
            for (mergeBlank in listOf(false, true)) {
                for (fixHard in listOf(false, true)) {
                    for (cjkSpace in listOf(false, true)) {
                        for (indent in listOf(false, true)) {
                            add(
                                TextCleanerOptions(
                                    enabled = enabled,
                                    mergeBlankLines = mergeBlank,
                                    fixHardLineBreaks = fixHard,
                                    addCjkSpacing = cjkSpace,
                                    normalizeParagraphIndent = indent
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `property - all 32 cleaner option combinations satisfy mapping invariants on random texts`() {
        assertEquals(32, all32Options.size)
        val masterSeed = 20261208L
        val rng = Random(masterSeed)

        repeat(40) { sampleIdx ->
            val sampleSeed = rng.nextLong()
            val sampleRng = Random(sampleSeed)
            val raw = generateRandomRawText(sampleRng)

            for (opts in all32Options) {
                val expectedClean = cleaner.clean(raw, opts)
                val result = cleaner.cleanWithMapping(raw, opts)
                val display = result.text
                val mapping = result.mapping
                val debugHeader = buildDebugContext(sampleSeed, sampleIdx, raw, opts, mapping)

                // 1. Fast path clean() == cleanWithMapping().text
                assertEquals("$debugHeader clean() text mismatch", expectedClean, display)
                assertEquals("$debugHeader sourceLength mismatch", raw.length, mapping.sourceLength)
                assertEquals("$debugHeader displayLength mismatch", display.length, mapping.displayLength)

                // 2. Monotonicity & bounds
                var prevStart = 0
                var prevEnd = 0
                for (d in 0 until display.length) {
                    val span = mapping.sourceSpanOfDisplayChar(d)
                    assertTrue("$debugHeader span out of bounds at d=$d: $span", span.start in 0..raw.length && span.endExclusive in 0..raw.length)
                    assertTrue("$debugHeader srcStart non-monotonic at d=$d", prevStart <= span.start)
                    assertTrue("$debugHeader srcEnd non-monotonic at d=$d", prevEnd <= span.endExclusive)
                    prevStart = span.start
                    prevEnd = span.endExclusive
                }

                // 3. Deleted source gaps map to empty display range
                val coveredSource = BooleanArray(raw.length)
                for (d in 0 until display.length) {
                    val span = mapping.sourceSpanOfDisplayChar(d)
                    if (!span.isEmpty) {
                        for (s in span.start until span.endExclusive) {
                            coveredSource[s] = true
                        }
                    }
                }
                var g = 0
                while (g < raw.length) {
                    if (!coveredSource[g]) {
                        val gStart = g
                        while (g < raw.length && !coveredSource[g]) g++
                        val mappedGap = mapping.sourceRangeToDisplay(gStart, g)
                        assertTrue(
                            "$debugHeader deleted source gap [$gStart, $g) falsely mapped to $mappedGap",
                            mappedGap.isEmpty
                        )
                    } else {
                        g++
                    }
                }

                // 4. Synthetic display chars map to empty source range and do not pollute adjacent real selections
                for (d in 0 until display.length) {
                    if (mapping.isSyntheticDisplayChar(d)) {
                        val synToSrc = mapping.displayRangeToSource(d, d + 1)
                        assertTrue("$debugHeader synthetic char d=$d mapped to non-empty $synToSrc", synToSrc.isEmpty)

                        if (d > 0 && !mapping.isSyntheticDisplayChar(d - 1)) {
                            val leftRoundTrip = mapping.sourceRangeToDisplay(
                                mapping.displayRangeToSource(d - 1, d).start,
                                mapping.displayRangeToSource(d - 1, d).endExclusive
                            )
                            assertFalse("$debugHeader synthetic d=$d leaked into left neighbor $leftRoundTrip", d in leftRoundTrip.start until leftRoundTrip.endExclusive)
                        }
                        if (d + 1 < display.length && !mapping.isSyntheticDisplayChar(d + 1)) {
                            val rightRoundTrip = mapping.sourceRangeToDisplay(
                                mapping.displayRangeToSource(d + 1, d + 2).start,
                                mapping.displayRangeToSource(d + 1, d + 2).endExclusive
                            )
                            assertFalse("$debugHeader synthetic d=$d leaked into right neighbor $rightRoundTrip", d in rightRoundTrip.start until rightRoundTrip.endExclusive)
                        }
                    }
                }

                // 5 & 6. Surrogate pair safety + semantic round-trip on random ranges
                val probeRng = Random(sampleSeed xor opts.hashCode().toLong())
                repeat(20) {
                    if (display.isNotEmpty()) {
                        val a = probeRng.nextInt(0, display.length + 1)
                        val b = probeRng.nextInt(0, display.length + 1)
                        val dStart = minOf(a, b)
                        val dEnd = maxOf(a, b)

                        val pStart = mapping.displayOffsetToSource(dStart, MappingBias.START)
                        val pEnd = mapping.displayOffsetToSource(dEnd, MappingBias.END)
                        assertFalse("$debugHeader displayOffsetToSource($dStart, START) split surrogate at $pStart", TextOffsetMapping.isInsideSurrogatePair(raw, pStart))
                        assertFalse("$debugHeader displayOffsetToSource($dEnd, END) split surrogate at $pEnd", TextOffsetMapping.isInsideSurrogatePair(raw, pEnd))

                        val sRange = mapping.displayRangeToSource(dStart, dEnd)
                        assertFalse("$debugHeader displayRangeToSource($dStart,$dEnd) start split surrogate", TextOffsetMapping.isInsideSurrogatePair(raw, sRange.start))
                        assertFalse("$debugHeader displayRangeToSource($dStart,$dEnd) end split surrogate", TextOffsetMapping.isInsideSurrogatePair(raw, sRange.endExclusive))

                        if (!sRange.isEmpty) {
                            val dBack = mapping.sourceRangeToDisplay(sRange.start, sRange.endExclusive)
                            assertFalse("$debugHeader round-trip start split surrogate", TextOffsetMapping.isInsideSurrogatePair(display, dBack.start))
                            assertFalse("$debugHeader round-trip end split surrogate", TextOffsetMapping.isInsideSurrogatePair(display, dBack.endExclusive))
                            assertFalse("$debugHeader non-empty source range $sRange collapsed to empty display range", dBack.isEmpty)

                            val normDStart = if (TextOffsetMapping.isInsideSurrogatePair(display, dStart)) dStart - 1 else dStart
                            val normDEnd = if (TextOffsetMapping.isInsideSurrogatePair(display, dEnd)) dEnd + 1 else dEnd
                            val origNonWs = display.substring(normDStart, normDEnd).filter { !it.isWhitespace() }
                            val backNonWs = display.substring(dBack.start, dBack.endExclusive).filter { !it.isWhitespace() }
                            assertEquals(
                                "$debugHeader semantic round-trip non-whitespace mismatch for D=[$dStart,$dEnd) -> S=$sRange -> D2=$dBack",
                                origNonWs,
                                backNonWs
                            )
                        }
                    }

                    if (raw.isNotEmpty()) {
                        val sa = probeRng.nextInt(0, raw.length + 1)
                        val sb = probeRng.nextInt(0, raw.length + 1)
                        val sStart = minOf(sa, sb)
                        val sEnd = maxOf(sa, sb)

                        val dpStart = mapping.sourceOffsetToDisplay(sStart, MappingBias.START)
                        val dpEnd = mapping.sourceOffsetToDisplay(sEnd, MappingBias.END)
                        assertFalse("$debugHeader sourceOffsetToDisplay($sStart, START) split surrogate at $dpStart", TextOffsetMapping.isInsideSurrogatePair(display, dpStart))
                        assertFalse("$debugHeader sourceOffsetToDisplay($sEnd, END) split surrogate at $dpEnd", TextOffsetMapping.isInsideSurrogatePair(display, dpEnd))

                        val dRange = mapping.sourceRangeToDisplay(sStart, sEnd)
                        assertFalse("$debugHeader sourceRangeToDisplay($sStart,$sEnd) start split surrogate", TextOffsetMapping.isInsideSurrogatePair(display, dRange.start))
                        assertFalse("$debugHeader sourceRangeToDisplay($sStart,$sEnd) end split surrogate", TextOffsetMapping.isInsideSurrogatePair(display, dRange.endExclusive))
                    }
                }
            }
        }
    }

    @Test
    fun `property - cross-option highlight projection preserves non-whitespace text across all 32 options`() {
        val rng = Random(99887766L)
        repeat(20) { idx ->
            val seed = rng.nextLong()
            val raw = generateRandomRawText(Random(seed))
            val optsA = all32Options[rng.nextInt(all32Options.size)]
            val optsB = all32Options[rng.nextInt(all32Options.size)]

            val resA = cleaner.cleanWithMapping(raw, optsA)
            val resB = cleaner.cleanWithMapping(raw, optsB)
            if (resA.text.isEmpty() || resB.text.isEmpty()) return@repeat

            repeat(15) {
                val p1 = rng.nextInt(0, resA.text.length + 1)
                val p2 = rng.nextInt(0, resA.text.length + 1)
                val dA = TextRange(minOf(p1, p2), maxOf(p1, p2))
                if (dA.isEmpty) return@repeat

                val srcRange = resA.mapping.displayRangeToSource(dA.start, dA.endExclusive)
                if (srcRange.isEmpty) return@repeat

                val dB = resB.mapping.sourceRangeToDisplay(srcRange.start, srcRange.endExclusive)
                val normAStart = if (TextOffsetMapping.isInsideSurrogatePair(resA.text, dA.start)) dA.start - 1 else dA.start
                val normAEnd = if (TextOffsetMapping.isInsideSurrogatePair(resA.text, dA.endExclusive)) dA.endExclusive + 1 else dA.endExclusive
                val nonWsA = resA.text.substring(normAStart, normAEnd).filter { !it.isWhitespace() && it != '\uFEFF' }
                val nonWsB = resB.text.substring(dB.start, dB.endExclusive).filter { !it.isWhitespace() && it != '\uFEFF' }

                assertEquals(
                    "seed=$seed idx=$idx optsA=$optsA optsB=$optsB dA=$dA src=$srcRange dB=$dB",
                    nonWsA,
                    nonWsB
                )
            }
        }
    }

    @Test
    fun `property - random two-stage and three-stage compose matches independent token-tagged oracle`() {
        val masterRng = Random(424242L)
        repeat(150) { trial ->
            val seed = masterRng.nextLong()
            val rng = Random(seed)
            val lenA = rng.nextInt(0, 14)
            val tokensA = TokenTaggedOracle.initialTokens(lenA)

            val ops1 = generateRandomOps(lenA, rng)
            val (tokensB, m1) = TokenTaggedOracle.applyStage(tokensA, ops1)

            val ops2 = generateRandomOps(tokensB.size, rng)
            val (tokensC, m2) = TokenTaggedOracle.applyStage(tokensB, ops2)

            val m12 = m1.compose(m2)
            TokenTaggedOracle.assertMatchesOracle(
                sourceLen = lenA,
                finalTokens = tokensC,
                mapping = m12,
                contextMsg = "2-stage seed=$seed trial=$trial ops1=$ops1 ops2=$ops2"
            )

            val ops3 = generateRandomOps(tokensC.size, rng)
            val (tokensD, m3) = TokenTaggedOracle.applyStage(tokensC, ops3)
            val leftAssoc = m12.compose(m3)

            // Left-associative composition always matches the independent Token-Tagged Oracle
            TokenTaggedOracle.assertMatchesOracle(
                sourceLen = lenA,
                finalTokens = tokensD,
                mapping = leftAssoc,
                contextMsg = "3-stage-left seed=$seed trial=$trial"
            )

            // Strict associativity (m1 ∘ m2) ∘ m3 == m1 ∘ (m2 ∘ m3) holds whenever
            // Stage 3 does not merge an M1-synthetic char across an M2-deleted real char.
            val ops3NoMerge = generateRandomOps(tokensC.size, Random(seed xor 0x55AA), allowMerge = false)
            val (tokensDNoMerge, m3NoMerge) = TokenTaggedOracle.applyStage(tokensC, ops3NoMerge)
            val leftNoMerge = m12.compose(m3NoMerge)
            val rightNoMerge = m1.compose(m2.compose(m3NoMerge))
            TokenTaggedOracle.assertMatchesOracle(
                sourceLen = lenA,
                finalTokens = tokensDNoMerge,
                mapping = leftNoMerge,
                contextMsg = "3-stage-assoc-left seed=$seed trial=$trial"
            )
            TokenTaggedOracle.assertMatchesOracle(
                sourceLen = lenA,
                finalTokens = tokensDNoMerge,
                mapping = rightNoMerge,
                contextMsg = "3-stage-assoc-right seed=$seed trial=$trial"
            )
        }
    }

    private fun generateRandomOps(
        inputLen: Int,
        rng: Random,
        allowMerge: Boolean = true
    ): List<OracleEditOp> {
        val ops = ArrayList<OracleEditOp>()
        var remaining = inputLen
        while (remaining > 0) {
            if (rng.nextInt(5) == 0) {
                ops += OracleEditOp.InsertSynthetic(rng.nextInt(1, 3))
            }
            val choice = if (allowMerge) rng.nextInt(3) else rng.nextInt(2)
            when (choice) {
                0 -> {
                    val count = rng.nextInt(1, minOf(3, remaining) + 1)
                    ops += OracleEditOp.Keep(count)
                    remaining -= count
                }
                1 -> {
                    val count = rng.nextInt(1, minOf(3, remaining) + 1)
                    ops += OracleEditOp.Delete(count)
                    remaining -= count
                }
                else -> {
                    val count = rng.nextInt(1, minOf(3, remaining) + 1)
                    ops += OracleEditOp.Merge(count)
                    remaining -= count
                }
            }
        }
        if (rng.nextInt(4) == 0) {
            ops += OracleEditOp.InsertSynthetic(rng.nextInt(1, 3))
        }
        return ops
    }

    private fun generateRandomRawText(rng: Random): String {
        val fragments = listOf(
            "第一章 启程",
            "少年推开木窗，只见",
            "远处山峦银装素裹。",
            "我用Kotlin写Android2026",
            "broken",
            "English",
            "word.",
            "😀🚀",
            "𠮷野家50MB",
            "“对话开头”",
            "---",
            "   ",
            "\u3000\u3000缩进正文",
            "  空格缩进",
            "\t制表缩进",
            ""
        )
        val lineEndings = listOf("\n", "\r\n", "\r", "\n\n\n", "\r\n  \r\n")
        val sb = StringBuilder()
        if (rng.nextBoolean()) {
            sb.append('\uFEFF')
        }
        val lineCount = rng.nextInt(1, 10)
        repeat(lineCount) { idx ->
            sb.append(fragments[rng.nextInt(fragments.size)])
            if (rng.nextInt(3) == 0) {
                sb.append(" ".repeat(rng.nextInt(1, 4)))
            }
            if (idx + 1 < lineCount) {
                sb.append(lineEndings[rng.nextInt(lineEndings.size)])
            }
        }
        return sb.toString()
    }

    private fun buildDebugContext(
        seed: Long,
        sampleIdx: Int,
        raw: String,
        opts: TextCleanerOptions,
        mapping: TextOffsetMapping
    ): String {
        val escapedRaw = raw.replace("\r", "\\r").replace("\n", "\\n").replace("\uFEFF", "\\uFEFF")
        val spans = (0 until mapping.displayLength).joinToString(",") { d ->
            val sp = mapping.sourceSpanOfDisplayChar(d)
            "[${sp.start},${sp.endExclusive})"
        }
        return "[seed=$seed sample=$sampleIdx opts=$opts raw=\"$escapedRaw\" spans=$spans]"
    }
}
