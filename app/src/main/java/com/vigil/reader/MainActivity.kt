package com.vigil.reader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vigil.reader.data.ListFilter
import com.vigil.reader.sync.Notifier
import com.vigil.reader.ui.add.AddFeedScreen
import com.vigil.reader.ui.add.OnboardingScreen
import com.vigil.reader.ui.add.StarterScreen
import com.vigil.reader.ui.export.ExportScreen
import com.vigil.reader.ui.home.HomeScreen
import com.vigil.reader.ui.reader.ReaderScreen
import com.vigil.reader.ui.settings.SettingsScreen
import com.vigil.reader.ui.theme.VigilTheme
import com.vigil.reader.ui.watch.WatchlistScreen
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val pendingArticle = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        val app = application as VigilApp
        setContent {
            val s by app.prefs.flow.collectAsStateWithLifecycle(initialValue = null)
            val settings = s ?: return@setContent
            VigilTheme(settings.theme, settings.dynamicColor) {
                val nav = rememberNavController()
                val article by pendingArticle.collectAsState()
                LaunchedEffect(article) {
                    article?.let { nav.navigate("reader/$it") { launchSingleTop = true }; pendingArticle.value = null }
                }
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    NavHost(
                        nav, startDestination = if (settings.onboarded) "home" else "onboarding",
                        enterTransition = { fadeIn() }, exitTransition = { fadeOut() },
                    ) {
                        composable("onboarding") { OnboardingScreen(nav) }
                        composable("home") { HomeScreen(nav) }
                        composable("reader/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { ReaderScreen(nav) }
                        composable("add") { AddFeedScreen(nav) }
                        composable("starter") { StarterScreen(nav) }
                        composable("watch") { WatchlistScreen(nav) }
                        composable("export") { ExportScreen(nav) }
                        composable("settings") { SettingsScreen(nav) }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        val app = application as VigilApp
        val feedId = intent.getLongExtra(Notifier.EXTRA_FEED, -1)
        if (feedId > 0) app.currentFilter.value = ListFilter(feedId = feedId)
        val articleId = intent.getLongExtra(Notifier.EXTRA_ARTICLE, -1)
        if (articleId > 0) pendingArticle.value = articleId
        when (intent.action) {
            "com.vigil.reader.UNREAD" -> app.currentFilter.value = ListFilter(mode = com.vigil.reader.data.Mode.UNREAD)
            "com.vigil.reader.WATCH" -> app.currentFilter.value = ListFilter(mode = com.vigil.reader.data.Mode.WATCH)
        }
        intent.removeExtra(Notifier.EXTRA_ARTICLE)
        intent.removeExtra(Notifier.EXTRA_FEED)
    }
}
