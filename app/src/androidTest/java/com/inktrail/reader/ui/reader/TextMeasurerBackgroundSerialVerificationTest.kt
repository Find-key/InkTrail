package com.inktrail.reader.ui.reader

import android.os.Build
import android.os.Looper
import android.util.Log
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inktrail.reader.domain.model.PageSlice
import com.inktrail.reader.domain.model.ReaderFontFamily
import com.inktrail.reader.engine.paginator.MeasureCallback
import com.inktrail.reader.engine.paginator.PaginationCancelledException
import com.inktrail.reader.engine.paginator.Paginator
import com.inktrail.reader.ui.theme.toComposeFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Executors

/**
 * Stage 3 / Step 3.6-C isolated-instance verification:
 * - Uses TWO completely independent [TextMeasurer] instances (one exclusive to the fixed
 *   single-thread background dispatcher, one exclusive to Dispatchers.Main), both configured
 *   with `cacheSize = 0` (disabling `TextLayoutCache`) and identical `FontFamily.Resolver`,
 *   `Density`, `LayoutDirection`, `TextStyle`, and viewport constraints.
 * - Eliminates cross-run cache contamination so both sides perform full cold measurements.
 * - Records thread ID & name on every `measurePageEnd` invocation to verify strict single-thread
 *   affinity across all rounds and cancel-recovery cycles.
 *
 * NOTE: Passing this test validates strictly SERIAL single-thread background execution on the
 * current Compose BOM and Android runtime; it does NOT claim an official Compose thread-safety
 * guarantee.
 */
@RunWith(AndroidJUnit4::class)
class TextMeasurerBackgroundSerialVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val bgExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "inktrail-bg-text-measurer-serial").apply { isDaemon = true }
    }
    private val bgDispatcher = bgExecutor.asCoroutineDispatcher()
    private val paginator = Paginator()

    @After
    fun tearDown() {
        bgDispatcher.close()
        bgExecutor.shutdownNow()
    }

    private data class ComposeEnv(
        val fontFamilyResolver: FontFamily.Resolver,
        val density: Density,
        val layoutDirection: LayoutDirection
    )

    private fun captureComposeEnv(): ComposeEnv {
        var env: ComposeEnv? = null
        composeRule.setContent {
            env = ComposeEnv(
                fontFamilyResolver = LocalFontFamilyResolver.current,
                density = LocalDensity.current,
                layoutDirection = LocalLayoutDirection.current
            )
        }
        composeRule.waitForIdle()
        return requireNotNull(env)
    }

    /**
     * Creates a fresh [TextMeasurer] with `cacheSize = 0` (public Compose API disables
     * internal `TextLayoutCache` when `cacheSize <= 0`) so every measurement is genuinely cold.
     */
    private fun createUncachedTextMeasurer(env: ComposeEnv): TextMeasurer = TextMeasurer(
        defaultFontFamilyResolver = env.fontFamilyResolver,
        defaultDensity = env.density,
        defaultLayoutDirection = env.layoutDirection,
        cacheSize = 0
    )

    private fun buildTextStyle(
        fontFamily: ReaderFontFamily,
        fontSizeSp: Float = 18f,
        lineHeightMultiplier: Float = 1.6f,
        justified: Boolean = true
    ): TextStyle = TextStyle(
        fontFamily = fontFamily.toComposeFontFamily(),
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * lineHeightMultiplier).sp,
        textAlign = if (justified) TextAlign.Justify else TextAlign.Start,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None
        )
    )

    private fun buildCallback(
        measurer: TextMeasurer,
        density: Density,
        style: TextStyle,
        widthPx: Int = 920,
        heightPx: Int = 1600
    ): ComposeTextMeasureCallback {
        val paragraphSpacingPx = with(density) { 10.dp.toPx() }
        val fontSizePx = with(density) { style.fontSize.toPx() }
        val blankLineHeightPx = ComposeTextMeasureCallback.computeBlankLineHeightPx(
            fontSizePx = fontSizePx,
            lineHeightMultiplier = 1.6f,
            paragraphSpacingPx = paragraphSpacingPx
        )
        return ComposeTextMeasureCallback(
            textMeasurer = measurer,
            bodyTextStyle = style,
            contentWidthPx = widthPx,
            contentHeightPx = heightPx,
            paragraphSpacingPx = paragraphSpacingPx,
            blankLineHeightPx = blankLineHeightPx
        )
    }

    private fun buildRichMixedChapterText(): String = buildString {
        appendLine("　　第一章：墨辙 InkTrail 2026 离线阅读器排版验证（第 1 节）")
        appendLine()
        repeat(18) { idx ->
            appendLine(
                "　　第 ${idx + 1} 段：中英文混排测试 Android 15 / Kotlin 2.2.10，" +
                    "包含标点符号——「引号」、《书名号》、100.5% 数字与公式 a+b=c，" +
                    "以及 Emoji 与扩展字符回退：😀🚀📚✨ 𠮷𠀋 こんにちは 한국어 Café №${idx + 100}。"
            )
        }
        appendLine()
        // Oversized single paragraph (> 3500 chars) to exercise MAX_PARAGRAPH_WINDOW_CHARS slicing
        append("　　超长段落测试：")
        repeat(160) { idx ->
            append("这是一段没有换行符的长文本切片测试，用于验证单段超过三千五百字符时的分页一致性(${idx + 1})。")
        }
        appendLine()
        appendLine()
        repeat(10) { idx ->
            appendLine("　　尾声段落 #${idx + 1}：检验跨页收尾、空行高度与末页字符偏移完全对齐。")
        }
    }

    @Test
    fun verifyIsolatedUncachedInstancesColdParityAcrossAllFontsAndAlignments() {
        val env = captureComposeEnv()
        val chapterText = buildRichMixedChapterText()

        // Two completely independent TextMeasurer instances, both with cacheSize = 0
        val bgMeasurer = createUncachedTextMeasurer(env)
        val mainMeasurer = createUncachedTextMeasurer(env)

        Log.i(
            TAG,
            "Env: API=${Build.VERSION.SDK_INT} model=${Build.MODEL} density=${env.density.density} fontScale=${env.density.fontScale} layoutDir=${env.layoutDirection} cacheSize=0 textLen=${chapterText.length}"
        )

        val fontsToVerify = listOf(
            ReaderFontFamily.WENKAI,
            ReaderFontFamily.SERIF,
            ReaderFontFamily.SANS,
            ReaderFontFamily.SYSTEM
        )

        val observedBgThreads = linkedSetOf<String>()
        val observedMainThreads = linkedSetOf<String>()
        var totalBgMeasureCalls = 0
        var totalMainMeasureCalls = 0

        runBlocking {
            for (font in fontsToVerify) {
                for (justified in listOf(true, false)) {
                    val style = buildTextStyle(fontFamily = font, justified = justified)
                    val rawBgCallback = buildCallback(bgMeasurer, env.density, style)
                    val rawMainCallback = buildCallback(mainMeasurer, env.density, style)

                    val trackingBgCallback = MeasureCallback { text, start ->
                        val t = Thread.currentThread()
                        observedBgThreads += "${t.name}#${t.id}"
                        totalBgMeasureCalls++
                        assertNotEquals(Looper.getMainLooper(), Looper.myLooper())
                        rawBgCallback.measurePageEnd(text, start)
                    }
                    val trackingMainCallback = MeasureCallback { text, start ->
                        val t = Thread.currentThread()
                        observedMainThreads += "${t.name}#${t.id}"
                        totalMainMeasureCalls++
                        assertEquals(Looper.getMainLooper(), Looper.myLooper())
                        rawMainCallback.measurePageEnd(text, start)
                    }

                    // 1. Cold uncached measurement on dedicated single-thread background dispatcher
                    val bgStartNs = System.nanoTime()
                    val bgPages: List<PageSlice> = withContext(bgDispatcher) {
                        paginator.paginate(chapterText, trackingBgCallback)
                    }
                    val bgElapsedMs = (System.nanoTime() - bgStartNs) / 1_000_000.0

                    // 2. Cold uncached measurement on Main thread using independent mainMeasurer
                    val mainStartNs = System.nanoTime()
                    val mainPages: List<PageSlice> = withContext(Dispatchers.Main) {
                        paginator.paginate(chapterText, trackingMainCallback)
                    }
                    val mainElapsedMs = (System.nanoTime() - mainStartNs) / 1_000_000.0

                    assertTrue("Expected multi-page result for $font", mainPages.size > 3)
                    assertEquals("Page count mismatch for $font (justified=$justified)", mainPages.size, bgPages.size)

                    for (i in mainPages.indices) {
                        assertEquals(
                            "Page $i startCharOffset mismatch for $font (justified=$justified)",
                            mainPages[i].startCharOffset,
                            bgPages[i].startCharOffset
                        )
                        assertEquals(
                            "Page $i endCharOffset mismatch for $font (justified=$justified)",
                            mainPages[i].endCharOffset,
                            bgPages[i].endCharOffset
                        )
                        assertEquals(
                            "Page $i text mismatch for $font (justified=$justified)",
                            mainPages[i].text,
                            bgPages[i].text
                        )
                    }

                    // 3. Direct TextLayoutResult comparison on mixed snippet with both uncached instances
                    val sampleSnippet = "　　中英混排 Kotlin 2.2.10 😀𠮷 こんにちは 한국어 12345，标点「测试」！"
                    val constraints = Constraints(maxWidth = 920)
                    val bgLayout = withContext(bgDispatcher) {
                        bgMeasurer.measure(text = sampleSnippet, style = style, constraints = constraints)
                    }
                    val mainLayout = withContext(Dispatchers.Main) {
                        mainMeasurer.measure(text = sampleSnippet, style = style, constraints = constraints)
                    }
                    assertEquals(mainLayout.lineCount, bgLayout.lineCount)
                    assertEquals(mainLayout.size, bgLayout.size)
                    for (line in 0 until mainLayout.lineCount) {
                        assertEquals(mainLayout.getLineEnd(line, false), bgLayout.getLineEnd(line, false))
                        assertEquals(mainLayout.getLineTop(line), bgLayout.getLineTop(line), 0.001f)
                        assertEquals(mainLayout.getLineBottom(line), bgLayout.getLineBottom(line), 0.001f)
                    }

                    Log.i(
                        TAG,
                        "PASS isolated font=$font justified=$justified pages=${mainPages.size} bgColdMs=${"%.1f".format(bgElapsedMs)} mainColdMs=${"%.1f".format(mainElapsedMs)}"
                    )
                }
            }
        }

        // Strict single-thread affinity check across all 8 font/alignment combinations
        assertEquals("Background measurements must stay on exactly one thread", 1, observedBgThreads.size)
        assertEquals("Main measurements must stay on main thread", 1, observedMainThreads.size)
        assertNotEquals(observedBgThreads.first(), observedMainThreads.first())

        Log.i(
            TAG,
            "THREADS bg=${observedBgThreads.first()} (calls=$totalBgMeasureCalls) main=${observedMainThreads.first()} (calls=$totalMainMeasureCalls)"
        )
    }

    @Test
    fun verifyMultiRoundFixedThreadAffinityAndCancelRecoveryWithIsolatedMeasurers() {
        val env = captureComposeEnv()
        val chapterText = buildRichMixedChapterText()

        val bgMeasurer = createUncachedTextMeasurer(env)
        val mainMeasurer = createUncachedTextMeasurer(env)
        val observedBgThreads = linkedSetOf<String>()

        runBlocking {
            val style = buildTextStyle(fontFamily = ReaderFontFamily.WENKAI, fontSizeSp = 20f)
            val bgCallback = buildCallback(bgMeasurer, env.density, style)
            val mainCallback = buildCallback(mainMeasurer, env.density, style)

            val mainBaseline = withContext(Dispatchers.Main) {
                paginator.paginate(chapterText, mainCallback)
            }
            assertTrue(mainBaseline.size >= 5)

            for (round in 1..5) {
                var cancelFlag = false
                var measuredPagesBeforeCancel = 0
                val cancellableCallback = MeasureCallback { text, start ->
                    val t = Thread.currentThread()
                    observedBgThreads += "${t.name}#${t.id}"
                    measuredPagesBeforeCancel++
                    if (measuredPagesBeforeCancel == 2) {
                        cancelFlag = true
                    }
                    bgCallback.measurePageEnd(text, start)
                }

                // Step A: Cancel mid-pagination on fixed background thread
                val cancelled = withContext(bgDispatcher) {
                    try {
                        paginator.paginate(chapterText, cancellableCallback, isCancelled = { cancelFlag })
                        null
                    } catch (e: PaginationCancelledException) {
                        e
                    }
                }
                assertNotNull("Round $round expected PaginationCancelledException", cancelled)
                assertEquals(2, measuredPagesBeforeCancel)

                // Step B: Immediately run full pagination on the same fixed background thread & bgMeasurer
                val recovered = withContext(bgDispatcher) {
                    paginator.paginate(
                        chapterText,
                        MeasureCallback { text, start ->
                            val t = Thread.currentThread()
                            observedBgThreads += "${t.name}#${t.id}"
                            bgCallback.measurePageEnd(text, start)
                        }
                    )
                }
                assertEquals("Round $round page count mismatch", mainBaseline.size, recovered.size)
                assertEquals(
                    "Round $round end offsets mismatch",
                    mainBaseline.map { it.endCharOffset },
                    recovered.map { it.endCharOffset }
                )
            }
        }

        assertEquals("All 5 rounds must stay on the exact same background thread", 1, observedBgThreads.size)
        Log.i(TAG, "PASS multi-round isolated cancel & recovery (5 rounds, bgThread=${observedBgThreads.first()})")
    }

    companion object {
        private const val TAG = "TextMeasurerBgVerify"
    }
}
