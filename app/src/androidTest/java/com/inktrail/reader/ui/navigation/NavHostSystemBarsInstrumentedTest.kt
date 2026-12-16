package com.inktrail.reader.ui.navigation

import android.app.Application
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.inktrail.reader.domain.model.ReaderTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavHostSystemBarsInstrumentedTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Before
    fun setup() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        NavHostSystemBarTestHarness.install(app)
    }

    @After
    fun tearDown() {
        NavHostSystemBarTestHarness.uninstall()
    }

    @Test
    fun enterReaderTakesOverSystemBarsAndPopBackStackRestoresHostBars() {
        NavHostSystemBarTestHarness.themeByBookId["bookNight"] = ReaderTheme.DEEP_NIGHT
        NavHostSystemBarTestHarness.menuVisibleByBookId["bookNight"] = false

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            composeRule.waitForIdle()
            assertWindowBars(
                scenario = scenario,
                expectLightStatus = true,
                expectLightNav = true,
                expectStatusVisible = true,
                expectContrastEnforced = true
            )

            scenario.onActivity {
                navController().navigate(InkTrailDestinations.reader("bookNight")) {
                    launchSingleTop = true
                }
            }
            composeRule.waitForIdle()
            assertWindowBars(
                scenario = scenario,
                expectLightStatus = false,
                expectLightNav = false,
                expectStatusVisible = false,
                expectContrastEnforced = false
            )

            scenario.onActivity {
                navController().popBackStack()
            }
            composeRule.waitForIdle()
            assertWindowBars(
                scenario = scenario,
                expectLightStatus = true,
                expectLightNav = true,
                expectStatusVisible = true,
                expectContrastEnforced = true
            )
        }
    }

    @Test
    fun togglingGlobalEinkWhileReadingUsesLatestHostThemeOnBackExit() {
        NavHostSystemBarTestHarness.darkTheme = true
        NavHostSystemBarTestHarness.einkMode = false
        NavHostSystemBarTestHarness.themeByBookId["bookNight"] = ReaderTheme.DEEP_NIGHT
        NavHostSystemBarTestHarness.menuVisibleByBookId["bookNight"] = false

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            composeRule.waitForIdle()
            assertWindowBars(
                scenario = scenario,
                expectLightStatus = false,
                expectLightNav = false,
                expectStatusVisible = true,
                expectContrastEnforced = false
            )

            scenario.onActivity {
                navController().navigate(InkTrailDestinations.reader("bookNight")) {
                    launchSingleTop = true
                }
            }
            composeRule.waitForIdle()

            // Enable global E-Ink while reading
            scenario.onActivity {
                NavHostSystemBarTestHarness.einkMode = true
            }
            composeRule.waitForIdle()
            assertWindowBars(
                scenario = scenario,
                expectLightStatus = true,
                expectLightNav = true,
                expectStatusVisible = false,
                expectContrastEnforced = false
            )

            // Record every pre-draw frame across exit -> must NOT flash stale darkTheme (false, false)
            scenario.onActivity {
                NavHostSystemBarTestHarness.recordedPreDrawPolarity.clear()
                NavHostSystemBarTestHarness.recordPreDrawFrames = true
                navController().popBackStack()
            }
            composeRule.waitForIdle()

            assertWindowBars(
                scenario = scenario,
                expectLightStatus = true,
                expectLightNav = true,
                expectStatusVisible = true,
                expectContrastEnforced = false
            )
            val snapshots = NavHostSystemBarTestHarness.recordedPreDrawPolarity.toList()
            assertTrue("Expected drawn frames during pop transition", snapshots.isNotEmpty())
            assertTrue(
                "Pop transition flashed stale pre-Eink dark host bars: $snapshots",
                snapshots.all { it.first && it.second }
            )
        }
    }

    @Test
    fun exitingBookADoesNotOverwriteForegroundBookBSystemBarsOrBrightness() {
        NavHostSystemBarTestHarness.themeByBookId["bookA"] = ReaderTheme.PAPER_WHITE
        NavHostSystemBarTestHarness.menuVisibleByBookId["bookA"] = true
        NavHostSystemBarTestHarness.brightnessByBookId["bookA"] = 0.2f

        NavHostSystemBarTestHarness.themeByBookId["bookB"] = ReaderTheme.DEEP_NIGHT
        NavHostSystemBarTestHarness.menuVisibleByBookId["bookB"] = false
        NavHostSystemBarTestHarness.brightnessByBookId["bookB"] = 0.85f

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            composeRule.waitForIdle()

            scenario.onActivity {
                navController().navigate(InkTrailDestinations.reader("bookA")) {
                    launchSingleTop = true
                }
            }
            composeRule.waitForIdle()
            assertWindowBars(
                scenario = scenario,
                expectLightStatus = true,
                expectLightNav = true,
                expectStatusVisible = true,
                expectContrastEnforced = false,
                expectBrightness = 0.2f
            )

            // Pop Book A (260ms exit animation starts), then interrupt mid-exit to open Book B
            scenario.onActivity {
                navController().popBackStack()
            }
            Thread.sleep(60L)
            scenario.onActivity {
                navController().navigate(InkTrailDestinations.reader("bookB")) {
                    launchSingleTop = true
                }
            }
            composeRule.waitForIdle()

            scenario.onActivity {
                assertEquals(
                    "bookB",
                    navController().currentBackStackEntry?.arguments?.getString("bookId")
                )
            }
            assertWindowBars(
                scenario = scenario,
                expectLightStatus = false,
                expectLightNav = false,
                expectStatusVisible = false,
                expectContrastEnforced = false,
                expectBrightness = 0.85f
            )
        }
    }

    @Test
    fun activityRecreationWhileOnReaderRoutePreservesReaderSystemBarsWithoutHostFlash() {
        NavHostSystemBarTestHarness.darkTheme = false
        NavHostSystemBarTestHarness.themeByBookId["bookB"] = ReaderTheme.DEEP_NIGHT
        NavHostSystemBarTestHarness.menuVisibleByBookId["bookB"] = false
        NavHostSystemBarTestHarness.brightnessByBookId["bookB"] = 0.72f

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            composeRule.waitForIdle()

            scenario.onActivity {
                navController().navigate(InkTrailDestinations.reader("bookB")) {
                    launchSingleTop = true
                }
            }
            composeRule.waitForIdle()
            assertWindowBars(
                scenario = scenario,
                expectLightStatus = false,
                expectLightNav = false,
                expectStatusVisible = false,
                expectContrastEnforced = false,
                expectBrightness = 0.72f
            )

            scenario.onActivity {
                NavHostSystemBarTestHarness.recordedPreDrawPolarity.clear()
                NavHostSystemBarTestHarness.recordPreDrawFrames = true
            }

            scenario.recreate()
            composeRule.waitForIdle()

            scenario.onActivity {
                assertEquals(
                    InkTrailDestinations.READER_ROUTE,
                    navController().currentBackStackEntry?.destination?.route
                )
                assertEquals(
                    "bookB",
                    navController().currentBackStackEntry?.arguments?.getString("bookId")
                )
            }
            assertWindowBars(
                scenario = scenario,
                expectLightStatus = false,
                expectLightNav = false,
                expectStatusVisible = false,
                expectContrastEnforced = false,
                expectBrightness = 0.72f
            )
            val preDrawSnapshots = NavHostSystemBarTestHarness.recordedPreDrawPolarity.toList()
            assertTrue("Expected drawn frames after recreate", preDrawSnapshots.isNotEmpty())
            assertTrue(
                "Recreated activity flashed Light host bars before Reader took ownership: $preDrawSnapshots",
                preDrawSnapshots.none { it.first || it.second }
            )
        }
    }

    @Test
    fun rapidEnterAndExitCyclesLeaveAccurateFinalHostState() {
        NavHostSystemBarTestHarness.darkTheme = false
        NavHostSystemBarTestHarness.themeByBookId["bookA"] = ReaderTheme.DEEP_NIGHT
        NavHostSystemBarTestHarness.menuVisibleByBookId["bookA"] = false
        NavHostSystemBarTestHarness.themeByBookId["bookB"] = ReaderTheme.OLED_BLACK
        NavHostSystemBarTestHarness.menuVisibleByBookId["bookB"] = false

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            composeRule.waitForIdle()

            scenario.onActivity {
                val nav = navController()
                nav.navigate(InkTrailDestinations.reader("bookA")) { launchSingleTop = true }
                nav.popBackStack()
                nav.navigate(InkTrailDestinations.reader("bookB")) { launchSingleTop = true }
                nav.popBackStack()
                nav.navigate(InkTrailDestinations.reader("bookA")) { launchSingleTop = true }
                nav.popBackStack()
            }
            composeRule.waitForIdle()

            scenario.onActivity {
                assertEquals(
                    InkTrailDestinations.BOOKSHELF,
                    navController().currentBackStackEntry?.destination?.route
                )
            }
            assertWindowBars(
                scenario = scenario,
                expectLightStatus = true,
                expectLightNav = true,
                expectStatusVisible = true,
                expectContrastEnforced = true,
                expectBrightness = -1f
            )

            // Second rapid burst across frames leaving bookB active at the end
            scenario.onActivity {
                navController().navigate(InkTrailDestinations.reader("bookA")) { launchSingleTop = true }
            }
            Thread.sleep(30L)
            scenario.onActivity {
                navController().popBackStack()
            }
            Thread.sleep(30L)
            scenario.onActivity {
                navController().navigate(InkTrailDestinations.reader("bookB")) { launchSingleTop = true }
            }
            composeRule.waitForIdle()

            scenario.onActivity {
                assertEquals(
                    "bookB",
                    navController().currentBackStackEntry?.arguments?.getString("bookId")
                )
            }
            assertWindowBars(
                scenario = scenario,
                expectLightStatus = false,
                expectLightNav = false,
                expectStatusVisible = false,
                expectContrastEnforced = false
            )
        }
    }

    private fun navController() = checkNotNull(NavHostSystemBarTestHarness.currentNavController) {
        "NavController not initialized yet"
    }

    private fun assertWindowBars(
        scenario: ActivityScenario<ComponentActivity>,
        expectLightStatus: Boolean,
        expectLightNav: Boolean,
        expectStatusVisible: Boolean,
        expectContrastEnforced: Boolean,
        expectBrightness: Float? = null
    ) {
        composeRule.waitForIdle()
        scenario.onActivity { activity ->
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            assertEquals(
                "Unexpected isAppearanceLightStatusBars",
                expectLightStatus,
                controller.isAppearanceLightStatusBars
            )
            assertEquals(
                "Unexpected isAppearanceLightNavigationBars",
                expectLightNav,
                controller.isAppearanceLightNavigationBars
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                assertEquals(
                    "Unexpected isNavigationBarContrastEnforced",
                    expectContrastEnforced,
                    window.isNavigationBarContrastEnforced
                )
            }
            val rootInsets = window.decorView.rootWindowInsets
            if (rootInsets != null) {
                val compat = WindowInsetsCompat.toWindowInsetsCompat(rootInsets, window.decorView)
                assertEquals(
                    "Unexpected status bar visibility",
                    expectStatusVisible,
                    compat.isVisible(WindowInsetsCompat.Type.statusBars())
                )
            }
            if (expectBrightness != null) {
                assertEquals(
                    "Unexpected window screenBrightness",
                    expectBrightness,
                    window.attributes.screenBrightness,
                    0.001f
                )
            }
        }
    }
}
