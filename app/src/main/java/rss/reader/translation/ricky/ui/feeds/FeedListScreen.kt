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
import androidx.compose.material3.OutlinedTextField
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
import rss.reader.translation.ricky.data.db.FeedWithUnread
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
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showAddDialog by remember { mutableStateOf(false) }
    var feedToDelete by remember { mutableStateOf<FeedWithUnread?>(null) }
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
                    enabled = !busy && totalArticles > 0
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
                        onClick = { onOpenFeed(fw.feed.id) },
                        onDelete = { feedToDelete = fw }
                    )
                    Hairline()
                }
                item {
                    TextButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Text("＋ 添加订阅")
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddFeedDialog(
            busy = busy,
            onDismiss = { showAddDialog = false },
            onConfirm = { url ->
                vm.addFeed(url) { ok -> if (ok) showAddDialog = false }
            }
        )
    }

    feedToDelete?.let { fw ->
        AlertDialog(
            onDismissRequest = { feedToDelete = null },
            title = { Text("删除订阅") },
            text = { Text("确定删除「${fw.feed.title}」及其全部文章？此操作不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteFeed(fw.feed.id)
                    feedToDelete = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { feedToDelete = null }) { Text("取消") }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清理所有文章") },
            text = {
                Text(
                    "确定删除全部 $totalArticles 篇文章？\n\n" +
                        "订阅源保留；译文缓存保留（重新抓取后翻译零请求）。\n" +
                        "此操作不可恢复。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearAllArticles()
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
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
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
        TextButton(onClick = onDelete) {
            Text(
                "删除",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun AddFeedDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("添加订阅") },
        text = {
            Column {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Feed 地址") },
                    placeholder = { Text("https://example.com/feed.xml") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "支持 RSS 2.0 / Atom / JSON Feed。访问境外源请确保网络可用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(url.trim()) },
                enabled = url.isNotBlank() && !busy
            ) {
                Text(if (busy) "订阅中…" else "添加")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") }
        }
    )
}
