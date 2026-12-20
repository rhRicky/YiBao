@file:OptIn(ExperimentalMaterial3Api::class)

package rss.reader.translation.ricky.ui.feeds

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import rss.reader.translation.ricky.ui.components.Hairline

/** 首页：订阅栏目列表（报纸"版面"风格）。 */
@Composable
fun FeedListScreen(
    onOpenFeed: (Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val vm: FeedListViewModel = viewModel()
    val feeds by vm.feeds.collectAsStateWithLifecycle()
    val totalArticles by vm.totalArticles.collectAsStateWithLifecycle()
    val cacheCount by vm.cacheCount.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // 首页对订阅源只读：增删改与排序集中在设置页
    var showClearDialog by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            // 报纸报名：左上角宋体"译报"，右侧操作按钮（无横幅、无栏目标签）
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "译报",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = vm::refreshAll, enabled = !busy) {
                    Text(if (busy) "更新中…" else "刷新全部")
                }
                TextButton(onClick = onOpenSettings) { Text("设置") }
                TextButton(
                    onClick = { showClearDialog = true },
                    // 文章或译文缓存任一存在即可清理（覆盖"文章已清空但缓存残留"场景）
                    enabled = !busy && (totalArticles > 0 || cacheCount > 0)
                ) {
                    Text("清理所有文章")
                }
            }
            Hairline()

            val totalUnread = feeds.sumOf { it.unread }
            ColumnEntry(
                title = "全部文章",
                subtitle = if (totalUnread > 0) "$totalUnread 篇未读" else "暂无未读",
                unread = totalUnread,
                onClick = { onOpenFeed(-1L) }
            )
            Hairline()

            LazyColumn(Modifier.fillMaxSize()) {
                items(feeds, key = { it.feed.id }) { fw ->
                    FeedEntry(
                        title = fw.feed.title,
                        subtitle = buildString {
                            if (fw.unread > 0) append("${fw.unread} 篇未读")
                            if (fw.feed.isBuiltin) {
                                if (isNotEmpty()) append(" · ")
                                append("内置")
                            }
                            if (isEmpty()) append("暂无文章")
                        },
                        unread = fw.unread,
                        onClick = { onOpenFeed(fw.feed.id) }
                    )
                    Hairline()
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清理所有文章") },
            text = {
                Text(
                    if (totalArticles > 0) {
                        "确定删除全部 $totalArticles 篇文章及所有翻译结果？\n\n" +
                            "删除：文章、段落、译文缓存。\n" +
                            "保留：订阅源、AI 配置。\n" +
                            "此操作不可恢复。"
                    } else {
                        "确定删除所有翻译结果？\n\n" +
                            "保留：订阅源、AI 配置。\n" +
                            "此操作不可恢复。"
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearAllReadingData()
                    showClearDialog = false
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ColumnEntry(
    title: String,
    subtitle: String,
    unread: Int,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            TitleWithBadge(title, unread)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "›",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FeedEntry(
    title: String,
    subtitle: String,
    unread: Int,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            TitleWithBadge(title, unread, maxLines = 1)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TitleWithBadge(
    title: String,
    unread: Int,
    maxLines: Int = 2
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
        if (unread > 0) {
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            ) {
                Text(
                    "$unread",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}


