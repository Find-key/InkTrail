package com.inktrail.reader.ui.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.inktrail.reader.ui.bookshelf.BookshelfRoute
import com.inktrail.reader.ui.reader.ReaderRoute

object InkTrailDestinations {
    const val BOOKSHELF = "bookshelf"
    const val READER_ROUTE = "reader/{bookId}"

    fun reader(bookId: String): String = "reader/${Uri.encode(bookId)}"
}

@Composable
fun InkTrailNavHost(
    einkMode: Boolean = false
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = InkTrailDestinations.BOOKSHELF,
        enterTransition = {
            if (einkMode) {
                EnterTransition.None
            } else {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = tween(260)
                ) + fadeIn(animationSpec = tween(220))
            }
        },
        exitTransition = {
            if (einkMode) ExitTransition.None else fadeOut(animationSpec = tween(200))
        },
        popEnterTransition = {
            if (einkMode) EnterTransition.None else fadeIn(animationSpec = tween(220))
        },
        popExitTransition = {
            if (einkMode) {
                ExitTransition.None
            } else {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(260)
                ) + fadeOut(animationSpec = tween(200))
            }
        }
    ) {
        composable(route = InkTrailDestinations.BOOKSHELF) {
            BookshelfRoute(
                onOpenBook = { bookId ->
                    navController.navigate(InkTrailDestinations.reader(bookId)) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(
            route = InkTrailDestinations.READER_ROUTE,
            arguments = listOf(navArgument("bookId") { type = NavType.StringType })
        ) {
            ReaderRoute(
                onBack = {
                    navController.popBackStack()
                }
            )
        }
    }
}
