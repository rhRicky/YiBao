package rss.reader.translation.ricky

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import rss.reader.translation.ricky.ui.articles.ArticleListScreen
import rss.reader.translation.ricky.ui.feeds.FeedListScreen
import rss.reader.translation.ricky.ui.reader.ReaderScreen
import rss.reader.translation.ricky.ui.settings.SettingsScreen
import rss.reader.translation.ricky.ui.theme.RssTranslationReaderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RssTranslationReaderTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    NavHost(
                        navController = navController,
                        startDestination = "feeds"
                    ) {
                        composable("feeds") {
                            FeedListScreen(
                                onOpenFeed = { feedId ->
                                    navController.navigate("articles/$feedId")
                                },
                                onOpenSettings = { navController.navigate("settings") }
                            )
                        }
                        composable("articles/{feedId}") { entry ->
                            val feedId =
                                entry.arguments?.getString("feedId")?.toLongOrNull() ?: -1L
                            ArticleListScreen(
                                feedId = feedId,
                                onBack = { navController.popBackStack() },
                                onOpenArticle = { articleId ->
                                    navController.navigate("reader/$articleId")
                                }
                            )
                        }
                        composable("reader/{articleId}") { entry ->
                            val articleId =
                                entry.arguments?.getString("articleId")?.toLongOrNull() ?: 0L
                            ReaderScreen(
                                articleId = articleId,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("settings") {
                            SettingsScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }
}
