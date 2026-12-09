package com.inktrail.reader.engine.cleaner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TextOffsetMappingTest {

    private val cleaner = TextCleaner()

    @Test
    fun `case A hard-wrapped cjk deletion maps all boundary cases accurately`() {
        val raw = "只见\n远处"
        val opts = TextCleanerOptions(
            enabled = true,
            mergeBlankLines = false,
            fixHardLineBreaks = true,
            addCjkSpacing = false,
            normalizeParagraphIndent = false
        )
        val res = cleaner.cleanWithMapping(raw, opts)
        assertEquals("只见远处", res.text)
        val m = res.mapping

        // First real char
        assertEquals(TextRange(0, 1), m.displayRangeToSource(0, 1))
        // Last real char
        assertEquals(TextRange(4, 5), m.displayRangeToSource(3, 4))
        // Full text spanning deleted '\n'
        assertEquals(TextRange(0, 5), m.displayRangeToSource(0, 4))
        assertEquals(TextRange(0, 4), m.sourceRangeToDisplay(0, 5))
        // Deleted-only source interval [2, 3) ('\n') must return empty
        val deletedDisp = m.sourceRangeToDisplay(2, 3)
        assertTrue("Expected empty range for deleted newline, got $deletedDisp", deletedDisp.isEmpty)
        assertEquals(2, deletedDisp.start)
        // Spanning deletion [1, 4) ("见\n远") -> "见远" [1, 3)
        assertEquals(TextRange(1, 3), m.sourceRangeToDisplay(1, 4))
    }

    @Test
    fun `case B trailing spaces deletion never falsely highlights adjacent chars`() {
        val raw = "A   \nB"
        val opts = TextCleanerOptions(
            enabled = true,
            mergeBlankLines = false,
            fixHardLineBreaks = false,
            addCjkSpacing = false,
            normalizeParagraphIndent = false
        )
        val res = cleaner.cleanWithMapping(raw, opts)
        assertEquals("A\nB", res.text)
        val m = res.mapping

        // First real char 'A'
        assertEquals(TextRange(0, 1), m.displayRangeToSource(0, 1))
        // Newline '\n'
        assertEquals(TextRange(4, 5), m.displayRangeToSource(1, 2))
        // Last real char 'B'
        assertEquals(TextRange(5, 6), m.displayRangeToSource(2, 3))
        // Full text
        assertEquals(TextRange(0, 6), m.displayRangeToSource(0, 3))
        // Pure deleted source spaces [1, 4) -> empty display range at index 1
        val deleted = m.sourceRangeToDisplay(1, 4)
        assertTrue(deleted.isEmpty)
        assertEquals(1, deleted.start)
        // Spanning deletion [0, 5) ("A   \n") -> [0, 2) ("A\n")
        assertEquals(TextRange(0, 2), m.sourceRangeToDisplay(0, 5))
        assertEquals(TextRange(0, 5), m.displayRangeToSource(0, 2))

        // Point mapping directional semantics at deletion boundary d = 1
        assertEquals(4, m.displayOffsetToSource(1, MappingBias.START))
        assertEquals(1, m.displayOffsetToSource(1, MappingBias.END))
    }

    @Test
    fun `case C synthetic cjk-latin space ownership and bridging semantics`() {
        val raw = "我用Kotlin"
        val opts = TextCleanerOptions(
            enabled = true,
            mergeBlankLines = false,
            fixHardLineBreaks = false,
            addCjkSpacing = true,
            normalizeParagraphIndent = false
        )
        val res = cleaner.cleanWithMapping(raw, opts)
        assertEquals("我用 Kotlin", res.text)
        val m = res.mapping

        assertTrue(m.isSyntheticDisplayChar(2))
        assertFalse(m.isSyntheticDisplayChar(1))
        assertFalse(m.isSyntheticDisplayChar(3))

        // First / last real char
        assertEquals(TextRange(0, 1), m.displayRangeToSource(0, 1))
        assertEquals(TextRange(7, 8), m.displayRangeToSource(8, 9))

        // Only "我用" -> excludes synthetic space
        assertEquals(TextRange(0, 2), m.displayRangeToSource(0, 2))
        assertEquals(TextRange(0, 2), m.sourceRangeToDisplay(0, 2))

        // Only "Kotlin" -> excludes synthetic space
        assertEquals(TextRange(2, 8), m.displayRangeToSource(3, 9))
        assertEquals(TextRange(3, 9), m.sourceRangeToDisplay(2, 8))

        // Full sentence -> includes bridged synthetic space continuously
        assertEquals(TextRange(0, 8), m.displayRangeToSource(0, 9))
        assertEquals(TextRange(0, 9), m.sourceRangeToDisplay(0, 8))

        // Spanning synthetic space "用 K" [1, 4) <-> "用K" [1, 3)
        assertEquals(TextRange(1, 3), m.displayRangeToSource(1, 4))
        assertEquals(TextRange(1, 4), m.sourceRangeToDisplay(1, 3))

        // Selecting ONLY synthetic space [2, 3) -> empty source range
        val onlySpace = m.displayRangeToSource(2, 3)
        assertTrue(onlySpace.isEmpty)
        assertEquals(2, onlySpace.start)

        // Display selection trailing/leading onto synthetic space trims to real hull
        assertEquals(TextRange(0, 2), m.displayRangeToSource(0, 3))
        assertEquals(TextRange(2, 8), m.displayRangeToSource(2, 9))

        // Point mapping at synthetic boundary
        assertEquals(3, m.sourceOffsetToDisplay(2, MappingBias.START))
        assertEquals(2, m.sourceOffsetToDisplay(2, MappingBias.END))
    }

    @Test
    fun `case D paragraph indent replaces old spaces with synthetic fullwidth indent`() {
        val raw = "  天亮"
        val opts = TextCleanerOptions(
            enabled = true,
            mergeBlankLines = false,
            fixHardLineBreaks = false,
            addCjkSpacing = false,
            normalizeParagraphIndent = true
        )
        val res = cleaner.cleanWithMapping(raw, opts)
        assertEquals("\u3000\u3000天亮", res.text)
        val m = res.mapping

        assertTrue(m.isSyntheticDisplayChar(0))
        assertTrue(m.isSyntheticDisplayChar(1))
        assertFalse(m.isSyntheticDisplayChar(2))

        // First / last real char
        assertEquals(TextRange(2, 3), m.displayRangeToSource(2, 3))
        assertEquals(TextRange(3, 4), m.displayRangeToSource(3, 4))

        // Full display text -> real hull [2, 4) ("天亮")
        assertEquals(TextRange(2, 4), m.displayRangeToSource(0, 4))

        // Only synthetic indent -> empty source range
        val onlyIndent = m.displayRangeToSource(0, 2)
        assertTrue(onlyIndent.isEmpty)
        assertEquals(2, onlyIndent.start)

        // Deleted old spaces [0, 2) -> empty display range
        val deletedIndent = m.sourceRangeToDisplay(0, 2)
        assertTrue(deletedIndent.isEmpty)
        assertEquals(2, deletedIndent.start)

        // Source spanning deleted indent [0, 3) ("  天") -> Display [2, 3) ("天", excludes synthetic indent)
        assertEquals(TextRange(2, 3), m.sourceRangeToDisplay(0, 3))
    }

    @Test
    fun `crlf merge and ascii hard-wrap replacement preserve exact provenance`() {
        val raw = "\uFEFFbroken\r\nEnglish\r\n\r\n\r\nend"
        val opts = TextCleanerOptions(
            enabled = true,
            mergeBlankLines = true,
            fixHardLineBreaks = true,
            addCjkSpacing = false,
            normalizeParagraphIndent = false
        )
        val res = cleaner.cleanWithMapping(raw, opts)
        assertEquals("broken English\n\nend", res.text)
        assertEquals(cleaner.clean(raw, opts), res.text)

        val m = res.mapping
        // "broken" -> raw [1, 7)
        assertEquals(TextRange(1, 7), m.displayRangeToSource(0, 6))
        // Replacement space at d=6 replaces raw "\r\n" [7, 9)
        assertFalse(m.isSyntheticDisplayChar(6))
        assertEquals(TextRange(7, 9), m.sourceSpanOfDisplayChar(6))
        // "English" -> raw [9, 16)
        assertEquals(TextRange(9, 16), m.displayRangeToSource(7, 14))
        // Deleted extra blank line "\r\n" at raw [20, 22) -> empty display range
        assertTrue(m.sourceRangeToDisplay(20, 22).isEmpty)
        // "end" -> raw [22, 25)
        assertEquals(TextRange(22, 25), m.displayRangeToSource(16, 19))
        assertEquals(TextRange(16, 19), m.sourceRangeToDisplay(22, 25))
    }

    @Test
    fun `utf16 surrogate pairs are never split by any public point or range api on source or display side`() {
        // raw: "😀中1𠮷\r\n  🚀"
        // indices in raw: 0..1=😀, 2=中, 3=1, 4..5=𠮷, 6..7=\r\n, 8..9="  ", 10..11=🚀
        val raw = "😀中1𠮷\r\n  🚀"
        val opts = TextCleanerOptions(
            enabled = true,
            mergeBlankLines = true,
            fixHardLineBreaks = false,
            addCjkSpacing = true,
            normalizeParagraphIndent = true
        )
        val res = cleaner.cleanWithMapping(raw, opts)
        val display = res.text
        val m = res.mapping
        assertEquals(cleaner.clean(raw, opts), display)

        // Source-side interior surrogate indices: 1 (inside 😀), 5 (inside 𠮷), 11 (inside 🚀)
        for (srcOffset in listOf(1, 5, 11)) {
            assertTrue(TextOffsetMapping.isInsideSurrogatePair(raw, srcOffset))
            val dStart = m.sourceOffsetToDisplay(srcOffset, MappingBias.START)
            val dEnd = m.sourceOffsetToDisplay(srcOffset, MappingBias.END)
            assertFalse("sourceOffsetToDisplay($srcOffset, START) split display surrogate at $dStart", TextOffsetMapping.isInsideSurrogatePair(display, dStart))
            assertFalse("sourceOffsetToDisplay($srcOffset, END) split display surrogate at $dEnd", TextOffsetMapping.isInsideSurrogatePair(display, dEnd))

            val rangeFromInside = m.sourceRangeToDisplay(srcOffset, (srcOffset + 1).coerceAtMost(raw.length))
            assertFalse(TextOffsetMapping.isInsideSurrogatePair(display, rangeFromInside.start))
            assertFalse(TextOffsetMapping.isInsideSurrogatePair(display, rangeFromInside.endExclusive))
        }

        // Display-side interior surrogate indices
        val dispInteriorIndices = (1 until display.length).filter { TextOffsetMapping.isInsideSurrogatePair(display, it) }
        assertEquals(3, dispInteriorIndices.size)
        for (dispOffset in dispInteriorIndices) {
            val sStart = m.displayOffsetToSource(dispOffset, MappingBias.START)
            val sEnd = m.displayOffsetToSource(dispOffset, MappingBias.END)
            assertFalse("displayOffsetToSource($dispOffset, START) split source surrogate at $sStart", TextOffsetMapping.isInsideSurrogatePair(raw, sStart))
            assertFalse("displayOffsetToSource($dispOffset, END) split source surrogate at $sEnd", TextOffsetMapping.isInsideSurrogatePair(raw, sEnd))

            val rangeFromInside = m.displayRangeToSource(dispOffset, (dispOffset + 1).coerceAtMost(display.length))
            assertFalse(TextOffsetMapping.isInsideSurrogatePair(raw, rangeFromInside.start))
            assertFalse(TextOffsetMapping.isInsideSurrogatePair(raw, rangeFromInside.endExclusive))
        }

        // Identity mapping also protects surrogate pairs when cleaner is disabled
        val disabled = cleaner.cleanWithMapping(raw, TextCleanerOptions(enabled = false))
        assertTrue(disabled.mapping.isIdentity)
        assertEquals(0, disabled.mapping.sourceOffsetToDisplay(1, MappingBias.START))
        assertEquals(2, disabled.mapping.sourceOffsetToDisplay(1, MappingBias.END))
        assertEquals(TextRange(0, 2), disabled.mapping.sourceRangeToDisplay(1, 2))
        assertEquals(TextRange(0, 2), disabled.mapping.displayRangeToSource(0, 1))
    }

    @Test
    fun `compose satisfies identity laws, right-anchor insertion, synthetic preservation, and independent oracle`() {
        // Stage 1 (A len=6 -> B len=4): Keep 1 ([0,1)), Delete 2 ([1,3)), InsertSynthetic 1 (at 3), Merge 2 ([3,5)), Keep 1 ([5,6))
        val stage1Ops = listOf(
            OracleEditOp.Keep(1),
            OracleEditOp.Delete(2),
            OracleEditOp.InsertSynthetic(1),
            OracleEditOp.Merge(2),
            OracleEditOp.Keep(1)
        )
        // Stage 2 (B len=4 -> C len=4): Keep 1 (b0), Keep 1 (b1=synthetic), InsertSynthetic 1 (at b2), Merge 2 (b2,b3)
        val stage2Ops = listOf(
            OracleEditOp.Keep(1),
            OracleEditOp.Keep(1),
            OracleEditOp.InsertSynthetic(1),
            OracleEditOp.Merge(2)
        )
        // Stage 3 (C len=4 -> D len=3): Delete 1 (c0), Keep 1 (c1=synthetic from stage1), Keep 1 (c2=synthetic from stage2), Keep 1 (c3)
        val stage3Ops = listOf(
            OracleEditOp.Delete(1),
            OracleEditOp.Keep(1),
            OracleEditOp.Keep(1),
            OracleEditOp.Keep(1)
        )

        val (bTokens, m1) = TokenTaggedOracle.applyStage(TokenTaggedOracle.initialTokens(6), stage1Ops)
        val (cTokens, m2) = TokenTaggedOracle.applyStage(bTokens, stage2Ops)
        val (dTokens, m3) = TokenTaggedOracle.applyStage(cTokens, stage3Ops)

        // Left & right identity laws
        val idA = TextOffsetMapping.identity(6)
        val idB = TextOffsetMapping.identity(4)
        assertMappingsEqual(m1, idA.compose(m1))
        assertMappingsEqual(m1, m1.compose(idB))

        // 2-stage compose vs independent token-tagged oracle
        val m12 = m1.compose(m2)
        assertTrue(m12.isSyntheticDisplayChar(1)) // synthetic from stage 1 stays synthetic
        assertTrue(m12.isSyntheticDisplayChar(2)) // synthetic from stage 2 stays synthetic
        assertEquals(TextRange(3, 6), m12.sourceSpanOfDisplayChar(3)) // merged [3,5) + [5,6) -> [3,6)
        assertEquals(TextRange(3, 3), m12.sourceSpanOfDisplayChar(1)) // RIGHT anchor across deletion [1,3) -> 3
        TokenTaggedOracle.assertMatchesOracle(sourceLen = 6, finalTokens = cTokens, mapping = m12)

        // Left-fold matches the independent Token-Tagged Oracle; right-fold coincides in this
        // specific case only because stage3Ops contains no Merge across a deleted real char.
        val leftAssoc = m1.compose(m2).compose(m3)
        val rightAssoc = m1.compose(m2.compose(m3))
        assertMappingsEqual(leftAssoc, rightAssoc)
        TokenTaggedOracle.assertMatchesOracle(sourceLen = 6, finalTokens = dTokens, mapping = leftAssoc)
    }

    @Test
    fun `compose minimal non-associativity counterexample - left fold matches oracle while right fold diverges`() {
        // Minimal 3-stage counterexample on A = "ab" (len = 2):
        // M1 (A -> B="Xab"): InsertSynthetic(1), Keep(2) -> srcStart1=[0,0,1], srcEnd1=[0,1,2]
        // M2 (B -> C="Xb"):  Keep(1), Delete(1), Keep(1) -> srcStart2=[0,2], srcEnd2=[1,3]
        // M3 (C -> D="Y"):   Merge(2)                    -> srcStart3=[0], srcEnd3=[2]
        val (bTokens, m1) = TokenTaggedOracle.applyStage(
            TokenTaggedOracle.initialTokens(2),
            listOf(OracleEditOp.InsertSynthetic(1), OracleEditOp.Keep(2))
        )
        val (cTokens, m2) = TokenTaggedOracle.applyStage(
            bTokens,
            listOf(OracleEditOp.Keep(1), OracleEditOp.Delete(1), OracleEditOp.Keep(1))
        )
        val (dTokens, m3) = TokenTaggedOracle.applyStage(
            cTokens,
            listOf(OracleEditOp.Merge(2))
        )

        val leftFold = m1.compose(m2).compose(m3)
        val rightFold = m1.compose(m2.compose(m3))

        // Left-fold equals Oracle: d0 originates solely from source index 1 -> [1, 2)
        assertEquals(TextRange(1, 2), leftFold.sourceSpanOfDisplayChar(0))
        TokenTaggedOracle.assertMatchesOracle(sourceLen = 2, finalTokens = dTokens, mapping = leftFold)

        // Right-fold swallows deleted b1 inside M2∘M3 convex hull [0, 3) and resurrects source index 0 -> [0, 2)
        assertEquals(TextRange(0, 2), rightFold.sourceSpanOfDisplayChar(0))
        assertNotEquals(leftFold.sourceSpanOfDisplayChar(0), rightFold.sourceSpanOfDisplayChar(0))
    }

    @Test
    fun `fromSpans defensively copies input arrays so external mutation cannot corrupt mapping`() {
        val starts = intArrayOf(0, 1, 2)
        val ends = intArrayOf(1, 2, 3)
        val mapping = TextOffsetMapping.fromSpans(
            sourceLength = 3,
            srcStart = starts,
            srcEnd = ends,
            sourceText = "abc",
            displayText = "abc"
        )

        // Mutate caller arrays aggressively after construction
        starts[0] = 99
        starts[1] = -5
        ends[2] = 0

        assertEquals(TextRange(0, 1), mapping.sourceSpanOfDisplayChar(0))
        assertEquals(TextRange(1, 2), mapping.sourceSpanOfDisplayChar(1))
        assertEquals(TextRange(2, 3), mapping.sourceSpanOfDisplayChar(2))
        assertEquals(TextRange(0, 3), mapping.displayRangeToSource(0, 3))
        assertEquals(TextRange(0, 3), mapping.sourceRangeToDisplay(0, 3))
    }

    @Test
    fun `step 1 clean lf-only text returns identity fast path while dirty inputs normalize accurately`() {
        val opts = TextCleanerOptions(
            enabled = true,
            mergeBlankLines = false,
            fixHardLineBreaks = false,
            addCjkSpacing = false,
            normalizeParagraphIndent = false
        )
        val cleanText = "第一行\n\n第二行\t内容"
        val cleanRes = cleaner.cleanWithMapping(cleanText, opts)
        assertEquals(cleanText, cleanRes.text)
        assertEquals(cleaner.clean(cleanText, opts), cleanRes.text)
        assertTrue("Clean LF-only text should take identity fast path", cleanRes.mapping.isIdentity)

        // Dirty inputs that must NOT take identity fast path
        for (dirty in listOf("\uFEFF正文", "行一\r\n行二", "行一\r行二", "行尾空格 \n下", "末尾空格 ")) {
            val res = cleaner.cleanWithMapping(dirty, opts)
            assertEquals(cleaner.clean(dirty, opts), res.text)
            assertFalse("Dirty text should not be identity: $dirty", res.mapping.isIdentity)
        }
    }

    @Test
    fun `step 2 mergeHardWrappedLines rollback updates prevLineEnd on untrimmed left line`() {
        // Precondition: in the standard cleanWithMapping() pipeline, Step 1 already trims
        // trailing whitespace on every line. This test directly invokes Step 2 on untrimmed
        // input (single leading space on line 2 so hasLeadingIndent() does not block joining)
        // to verify the defensive rollback updates prevLineEnd so the ASCII replacement
        // space covers [6, 11) ("   \n ") without leaving an unaccounted gap.
        val steps = TextCleanerMappingSteps(cleaner)

        val asciiRaw = "broken   \n English"
        val asciiRes = steps.mergeHardWrappedLines(
            CleanedTextResult(asciiRaw, TextOffsetMapping.identity(asciiRaw))
        )
        assertEquals("broken English", asciiRes.text)
        assertFalse(asciiRes.mapping.isSyntheticDisplayChar(6))
        assertEquals(TextRange(0, 6), asciiRes.mapping.displayRangeToSource(0, 6))
        assertEquals(TextRange(6, 11), asciiRes.mapping.sourceSpanOfDisplayChar(6))
        assertEquals(TextRange(11, 18), asciiRes.mapping.displayRangeToSource(7, 14))

        val cjkRaw = "只见   \n 远处"
        val cjkRes = steps.mergeHardWrappedLines(
            CleanedTextResult(cjkRaw, TextOffsetMapping.identity(cjkRaw))
        )
        assertEquals("只见远处", cjkRes.text)
        assertEquals(TextRange(0, 2), cjkRes.mapping.displayRangeToSource(0, 2))
        assertEquals(TextRange(7, 9), cjkRes.mapping.displayRangeToSource(2, 4))
        assertTrue(cjkRes.mapping.sourceRangeToDisplay(2, 7).isEmpty)
    }

    @Test
    fun `boundary - empty string, bom-only, whitespace-only, and all-synthetic mappings`() {
        val allOn = TextCleanerOptions(
            enabled = true,
            mergeBlankLines = true,
            fixHardLineBreaks = true,
            addCjkSpacing = true,
            normalizeParagraphIndent = true
        )

        // 1. Empty string
        val emptyRes = cleaner.cleanWithMapping("", allOn)
        assertEquals("", emptyRes.text)
        assertTrue(emptyRes.mapping.isIdentity)
        assertEquals(0, emptyRes.mapping.displayOffsetToSource(0, MappingBias.START))
        assertEquals(0, emptyRes.mapping.displayOffsetToSource(0, MappingBias.END))
        assertEquals(0, emptyRes.mapping.sourceOffsetToDisplay(0, MappingBias.START))
        assertEquals(0, emptyRes.mapping.sourceOffsetToDisplay(0, MappingBias.END))
        assertEquals(TextRange(0, 0), emptyRes.mapping.displayRangeToSource(0, 0))
        assertEquals(TextRange(0, 0), emptyRes.mapping.sourceRangeToDisplay(0, 0))

        // 2. BOM-only
        val bomRes = cleaner.cleanWithMapping("\uFEFF", allOn)
        assertEquals("", bomRes.text)
        assertEquals(cleaner.clean("\uFEFF", allOn), bomRes.text)
        assertEquals(1, bomRes.mapping.sourceLength)
        assertEquals(0, bomRes.mapping.displayLength)
        assertEquals(1, bomRes.mapping.displayOffsetToSource(0, MappingBias.START))
        assertEquals(0, bomRes.mapping.displayOffsetToSource(0, MappingBias.END))
        assertEquals(0, bomRes.mapping.sourceOffsetToDisplay(0, MappingBias.START))
        assertEquals(0, bomRes.mapping.sourceOffsetToDisplay(1, MappingBias.END))
        assertEquals(TextRange(0, 0), bomRes.mapping.sourceRangeToDisplay(0, 1))

        // 3. Whitespace-only collapsing to empty display
        val wsRaw = "   \r\n\t\r\n  "
        val wsRes = cleaner.cleanWithMapping(wsRaw, allOn)
        assertEquals("", wsRes.text)
        assertEquals(cleaner.clean(wsRaw, allOn), wsRes.text)
        assertEquals(wsRaw.length, wsRes.mapping.sourceLength)
        assertEquals(0, wsRes.mapping.displayLength)
        assertEquals(wsRaw.length, wsRes.mapping.displayOffsetToSource(0, MappingBias.START))
        assertEquals(0, wsRes.mapping.displayOffsetToSource(0, MappingBias.END))
        assertTrue(wsRes.mapping.sourceRangeToDisplay(0, wsRaw.length).isEmpty)

        // 4. All-synthetic mapping
        val allSyn = TextOffsetMapping.fromSpans(
            sourceLength = 4,
            srcStart = intArrayOf(4, 4),
            srcEnd = intArrayOf(4, 4)
        )
        assertTrue(allSyn.isSyntheticDisplayChar(0))
        assertTrue(allSyn.isSyntheticDisplayChar(1))
        assertEquals(4, allSyn.displayOffsetToSource(0, MappingBias.START))
        assertEquals(0, allSyn.displayOffsetToSource(2, MappingBias.END))
        assertEquals(TextRange(4, 4), allSyn.displayRangeToSource(0, 2))
        assertEquals(TextRange(2, 2), allSyn.sourceRangeToDisplay(0, 4))
    }

    @Test
    fun `boundary - negative offsets, out-of-bounds offsets, and reversed ranges are strictly rejected`() {
        val res = cleaner.cleanWithMapping("我用Kotlin", TextCleanerOptions(addCjkSpacing = true))
        val m = res.mapping

        // Negative point offsets -> IllegalArgumentException
        assertThrows(IllegalArgumentException::class.java) { m.displayOffsetToSource(-1, MappingBias.START) }
        assertThrows(IllegalArgumentException::class.java) { m.displayOffsetToSource(Int.MIN_VALUE, MappingBias.END) }
        assertThrows(IllegalArgumentException::class.java) { m.sourceOffsetToDisplay(-1, MappingBias.START) }
        assertThrows(IllegalArgumentException::class.java) { m.sourceOffsetToDisplay(-10, MappingBias.END) }

        // Out-of-bounds point offsets -> IllegalArgumentException
        assertThrows(IllegalArgumentException::class.java) { m.displayOffsetToSource(m.displayLength + 1, MappingBias.START) }
        assertThrows(IllegalArgumentException::class.java) { m.displayOffsetToSource(Int.MAX_VALUE, MappingBias.END) }
        assertThrows(IllegalArgumentException::class.java) { m.sourceOffsetToDisplay(m.sourceLength + 1, MappingBias.START) }
        assertThrows(IllegalArgumentException::class.java) { m.sourceOffsetToDisplay(Int.MAX_VALUE, MappingBias.END) }

        // Negative / out-of-bounds / reversed range bounds -> IllegalArgumentException
        assertThrows(IllegalArgumentException::class.java) { m.displayRangeToSource(-1, 2) }
        assertThrows(IllegalArgumentException::class.java) { m.displayRangeToSource(0, m.displayLength + 1) }
        assertThrows(IllegalArgumentException::class.java) { m.displayRangeToSource(5, 2) }
        assertThrows(IllegalArgumentException::class.java) { m.sourceRangeToDisplay(-1, 2) }
        assertThrows(IllegalArgumentException::class.java) { m.sourceRangeToDisplay(0, m.sourceLength + 1) }
        assertThrows(IllegalArgumentException::class.java) { m.sourceRangeToDisplay(6, 1) }

        // Index accessors also follow the same fail-fast contract
        assertThrows(IllegalArgumentException::class.java) { m.isSyntheticDisplayChar(-1) }
        assertThrows(IllegalArgumentException::class.java) { m.isSyntheticDisplayChar(m.displayLength) }
        assertThrows(IllegalArgumentException::class.java) { m.sourceSpanOfDisplayChar(-1) }
        assertThrows(IllegalArgumentException::class.java) { m.sourceSpanOfDisplayChar(m.displayLength) }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `textRange rejects reversed bounds`() {
        TextRange(5, 2)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `fromSpans rejects non-monotonic srcStart`() {
        TextOffsetMapping.fromSpans(
            sourceLength = 5,
            srcStart = intArrayOf(2, 1),
            srcEnd = intArrayOf(3, 4)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `fromSpans rejects non-monotonic srcEnd`() {
        TextOffsetMapping.fromSpans(
            sourceLength = 5,
            srcStart = intArrayOf(1, 2),
            srcEnd = intArrayOf(4, 3)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `fromSpans rejects mismatched srcStart and srcEnd lengths`() {
        TextOffsetMapping.fromSpans(
            sourceLength = 5,
            srcStart = intArrayOf(0, 1),
            srcEnd = intArrayOf(1)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `fromSpans rejects start greater than end`() {
        TextOffsetMapping.fromSpans(
            sourceLength = 5,
            srcStart = intArrayOf(3),
            srcEnd = intArrayOf(2)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `fromTrustedSpans enforces same validation constraints`() {
        TextOffsetMapping.fromTrustedSpans(
            sourceLength = 3,
            srcStart = intArrayOf(0, 2),
            srcEnd = intArrayOf(1, 4) // out of bounds > 3
        )
    }

    @Test
    fun `compose identity without text does not inherit next sourceText`() {
        // next has a UTF-16 surrogate pair in its sourceText ("😀", len 2) and ASCII displayText ("ab", len 2).
        val next = TextOffsetMapping.fromSpans(
            sourceLength = 2,
            srcStart = intArrayOf(0, 1),
            srcEnd = intArrayOf(1, 2),
            sourceText = "😀",
            displayText = "ab"
        )

        // identity(2) has sourceText == null; composed must keep sourceText == null rather than
        // wrongly inheriting next.sourceText ("😀") and snapping source offset 1 across a surrogate pair.
        val composedFromLengthId = TextOffsetMapping.identity(2).compose(next)
        assertEquals(1, composedFromLengthId.displayOffsetToSource(1, MappingBias.START))
        assertEquals(1, composedFromLengthId.displayOffsetToSource(1, MappingBias.END))

        // Contrast: identity("😀") explicitly carries sourceText == "😀", so surrogate protection applies.
        val composedFromTextId = TextOffsetMapping.identity("😀").compose(next)
        assertEquals(0, composedFromTextId.displayOffsetToSource(1, MappingBias.START))
        assertEquals(2, composedFromTextId.displayOffsetToSource(1, MappingBias.END))
    }

    @Test
    fun `compose rejects same-length mismatched intermediate texts`() {
        val m1 = TextOffsetMapping.fromSpans(
            sourceLength = 2,
            srcStart = intArrayOf(0, 1),
            srcEnd = intArrayOf(1, 2),
            sourceText = "ab",
            displayText = "ab"
        )
        val m2 = TextOffsetMapping.fromSpans(
            sourceLength = 2,
            srcStart = intArrayOf(0, 1),
            srcEnd = intArrayOf(1, 2),
            sourceText = "xy",
            displayText = "xy"
        )
        assertThrows(IllegalArgumentException::class.java) { m1.compose(m2) }

        // Also rejected on the identity shortcut path when displayText != next.sourceText
        val idMismatch = TextOffsetMapping.identity("ab")
        assertThrows(IllegalArgumentException::class.java) { idMismatch.compose(m2) }
    }

    private fun assertMappingsEqual(expected: TextOffsetMapping, actual: TextOffsetMapping) {
        assertEquals(expected.sourceLength, actual.sourceLength)
        assertEquals(expected.displayLength, actual.displayLength)
        for (d in 0 until expected.displayLength) {
            assertEquals(expected.sourceSpanOfDisplayChar(d), actual.sourceSpanOfDisplayChar(d))
        }
        for (d in 0..expected.displayLength) {
            assertEquals(
                expected.displayOffsetToSource(d, MappingBias.START),
                actual.displayOffsetToSource(d, MappingBias.START)
            )
            assertEquals(
                expected.displayOffsetToSource(d, MappingBias.END),
                actual.displayOffsetToSource(d, MappingBias.END)
            )
        }
        for (s in 0..expected.sourceLength) {
            assertEquals(
                expected.sourceOffsetToDisplay(s, MappingBias.START),
                actual.sourceOffsetToDisplay(s, MappingBias.START)
            )
            assertEquals(
                expected.sourceOffsetToDisplay(s, MappingBias.END),
                actual.sourceOffsetToDisplay(s, MappingBias.END)
            )
        }
    }
}

/**
 * Independent token-tagged simulation oracle for verifying [TextOffsetMapping.compose]
 * without sharing any array-composition logic.
 */
internal sealed interface OracleEditOp {
    data class Keep(val count: Int) : OracleEditOp
    data class Delete(val count: Int) : OracleEditOp
    data class Merge(val count: Int) : OracleEditOp
    data class InsertSynthetic(val count: Int) : OracleEditOp
}

internal data class TaggedToken(val originSourceIndices: Set<Int>) {
    val isReal: Boolean get() = originSourceIndices.isNotEmpty()
    val minOrigin: Int get() = originSourceIndices.min()
    val maxOriginExclusive: Int get() = originSourceIndices.max() + 1
}

internal object TokenTaggedOracle {

    fun initialTokens(length: Int): List<TaggedToken> =
        (0 until length).map { TaggedToken(setOf(it)) }

    fun applyStage(
        input: List<TaggedToken>,
        ops: List<OracleEditOp>
    ): Pair<List<TaggedToken>, TextOffsetMapping> {
        val outTokens = ArrayList<TaggedToken>()
        val srcStarts = ArrayList<Int>()
        val srcEnds = ArrayList<Int>()
        var cursor = 0

        for (op in ops) {
            when (op) {
                is OracleEditOp.Keep -> {
                    repeat(op.count) {
                        outTokens += input[cursor]
                        srcStarts += cursor
                        srcEnds += cursor + 1
                        cursor++
                    }
                }
                is OracleEditOp.Delete -> {
                    cursor += op.count
                }
                is OracleEditOp.Merge -> {
                    val mergedOrigins = LinkedHashSet<Int>()
                    val spanStart = cursor
                    repeat(op.count) {
                        mergedOrigins.addAll(input[cursor].originSourceIndices)
                        cursor++
                    }
                    outTokens += TaggedToken(mergedOrigins)
                    srcStarts += spanStart
                    srcEnds += cursor
                }
                is OracleEditOp.InsertSynthetic -> {
                    repeat(op.count) {
                        outTokens += TaggedToken(emptySet())
                        srcStarts += cursor
                        srcEnds += cursor
                    }
                }
            }
        }
        require(cursor == input.size) { "Stage ops consumed $cursor tokens, expected ${input.size}" }

        val mapping = TextOffsetMapping.fromSpans(
            sourceLength = input.size,
            srcStart = srcStarts.toIntArray(),
            srcEnd = srcEnds.toIntArray()
        )
        return outTokens to mapping
    }

    fun assertMatchesOracle(
        sourceLen: Int,
        finalTokens: List<TaggedToken>,
        mapping: TextOffsetMapping,
        contextMsg: String = ""
    ) {
        assertEquals(contextMsg, sourceLen, mapping.sourceLength)
        assertEquals(contextMsg, finalTokens.size, mapping.displayLength)

        // Check every point mapping
        for (d in 0..finalTokens.size) {
            val expectedStart = finalTokens.drop(d).firstOrNull { it.isReal }?.minOrigin ?: sourceLen
            val expectedEnd = finalTokens.take(d).lastOrNull { it.isReal }?.maxOriginExclusive ?: 0
            assertEquals("$contextMsg displayOffsetToSource($d, START)", expectedStart, mapping.displayOffsetToSource(d, MappingBias.START))
            assertEquals("$contextMsg displayOffsetToSource($d, END)", expectedEnd, mapping.displayOffsetToSource(d, MappingBias.END))
        }
        for (s in 0..sourceLen) {
            val expectedStart = finalTokens.indexOfFirst { it.isReal && it.maxOriginExclusive > s }
                .let { if (it < 0) finalTokens.size else it }
            val expectedEnd = finalTokens.indexOfLast { it.isReal && it.minOrigin < s }
                .let { if (it < 0) 0 else it + 1 }
            assertEquals("$contextMsg sourceOffsetToDisplay($s, START)", expectedStart, mapping.sourceOffsetToDisplay(s, MappingBias.START))
            assertEquals("$contextMsg sourceOffsetToDisplay($s, END)", expectedEnd, mapping.sourceOffsetToDisplay(s, MappingBias.END))
        }

        // Check every range mapping (for small lengths)
        for (d1 in 0..finalTokens.size) {
            for (d2 in d1..finalTokens.size) {
                val reals = (d1 until d2).filter { finalTokens[it].isReal }
                val expected = if (reals.isEmpty()) {
                    val anchor = finalTokens.drop(d1).firstOrNull { it.isReal }?.minOrigin ?: sourceLen
                    TextRange(anchor, anchor)
                } else {
                    TextRange(finalTokens[reals.first()].minOrigin, finalTokens[reals.last()].maxOriginExclusive)
                }
                assertEquals("$contextMsg displayRangeToSource($d1, $d2)", expected, mapping.displayRangeToSource(d1, d2))
            }
        }
        for (s1 in 0..sourceLen) {
            for (s2 in s1..sourceLen) {
                val covered = if (s1 == s2) emptyList() else finalTokens.indices.filter { d ->
                    val t = finalTokens[d]
                    t.isReal && t.maxOriginExclusive > s1 && t.minOrigin < s2
                }
                val expected = if (covered.isEmpty()) {
                    val pos = finalTokens.indexOfFirst { it.isReal && it.maxOriginExclusive > s1 }
                        .let { if (it < 0) finalTokens.size else it }
                    TextRange(pos, pos)
                } else {
                    TextRange(covered.first(), covered.last() + 1)
                }
                assertEquals("$contextMsg sourceRangeToDisplay($s1, $s2)", expected, mapping.sourceRangeToDisplay(s1, s2))
            }
        }
    }
}
