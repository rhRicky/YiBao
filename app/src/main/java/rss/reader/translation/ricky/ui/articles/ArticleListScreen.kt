@file:OptIn(ExperimentalMaterial3Api::class)

package rss.reader.translation.ricky.ui.articles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.jsoup.Jsoup
import rss.reader.translation.ricky.data.db.ArticleEntity
import rss.reader.translation.ricky.ui.components.EmptyState
import rss.reader.translation.ricky.ui.components.Hairline
import rss.reader.translation.ricky.util.DateUtil

/** 文章列表页（某订阅源或"全部文章"）。 */
@Composable
fun ArticleListScreen(
    feedId: Long,
    onBack: () -> Unit,
    onOpenArticle: (Long) -> Unit
) {
    val vm: ArticleListViewModel = viewModel(factory = ArticleListViewModelFactory(feedId))
    val articles by vm.articles.collectAsStateWithLifecycle()
    val feedTitle by vm.feedTitle.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) { Text("← 返回") }
                Text(
                    feedTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
                TextButton(onClick = vm::refresh, enabled = !busy) {
                    Text(if (busy) "更新中…" else "刷新")
                }
            }
            Hairline()
            Text(
                "共 ${articles.size} 篇",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            if (articles.isEmpty()) {
                EmptyState(
                    if (busy) "加载中…" else "暂无文章\n点右上角「刷新」拉取最新内容"
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(articles, key = { it.id }) { article ->
                    ArticleItem(article) {
                        vm.markRead(article.id)
                        onOpenArticle(article.id)
                    }
                    Hairline()
                }
            }
        }
    }
}

@Composable
private fun ArticleItem(article: ArticleEntity, onClick: () -> Unit) {
    val summary = remember(article.id, article.summaryHtml) {
        article.summaryHtml?.let { Jsoup.parse(it).text() }?.take(140).orEmpty()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!article.isRead) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    article.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (summary.isNotEmpty()) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Text(
                buildString {
                    article.author?.takeIf { it.isNotBlank() }?.let { append(it).append(" · ") }
                    append(DateUtil.formatRelative(article.publishedAt))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}
