@file:OptIn(ExperimentalMaterial3Api::class)

package rss.reader.translation.ricky.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import rss.reader.translation.ricky.BuildConfig
import rss.reader.translation.ricky.data.db.AiConfigEntity
import rss.reader.translation.ricky.data.db.FeedWithUnread
import rss.reader.translation.ricky.data.translate.AiTranslateEngine
import rss.reader.translation.ricky.ui.components.Hairline
import rss.reader.translation.ricky.ui.components.PickerRow
import rss.reader.translation.ricky.ui.components.SectionTitle

/** 设置页：默认引擎 / AI 服务配置 / 订阅管理（含链接批量导入与复制）/ 关于。 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val vm: SettingsViewModel = viewModel()
    val configs by vm.configs.collectAsStateWithLifecycle()
    val feeds by vm.feeds.collectAsStateWithLifecycle()
    val defaultEngineId by vm.defaultEngineId.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showConfigDialog by remember { mutableStateOf(false) }
    var editingConfig by remember { mutableStateOf<AiConfigEntity?>(null) }
    var feedToEdit by remember { mutableStateOf<FeedWithUnread?>(null) }
    var feedToDelete by remember { mutableStateOf<FeedWithUnread?>(null) }
    var showAddFeedDialog by remember { mutableStateOf(false) }

    var showImportDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) { Text("← 返回") }
                Text(
                    "设置",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            Hairline()

            // ---------- 默认翻译引擎 ----------
            SectionTitle("默认翻译引擎")
            if (configs.isEmpty()) {
                HintText("尚未配置 AI 服务。在下方「AI 服务配置」添加后即自动可用为翻译引擎（未选默认时使用第一个配置）。")
            } else {
                configs.forEach { config ->
                    PickerRow(
                        selected = defaultEngineId == "ai:${config.id}",
                        label = "AI · ${config.name}"
                    ) { vm.setDefaultEngine("ai:${config.id}") }
                }
                if (defaultEngineId.isBlank()) {
                    HintText("未选择默认引擎：将使用第一个配置。")
                }
            }

            // ---------- AI 服务配置 ----------
            SectionTitle("AI 服务配置")
            if (configs.isEmpty()) {
                HintText("尚未配置 AI 服务。添加后可获得更稳定的段落翻译质量。无预设模板，全部信息自行填写。")
            }
            configs.forEach { config ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            config.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            AiTranslateEngine.PROTOCOL_LABELS[config.protocol] ?: config.protocol,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "模型：${config.model}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            config.baseUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column {
                        TextButton(onClick = {
                            editingConfig = config
                            showConfigDialog = true
                        }) { Text("编辑") }
                        TextButton(onClick = { vm.deleteConfig(config) }) {
                            Text("删除", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Hairline()
            }
            TextButton(
                onClick = {
                    editingConfig = null
                    showConfigDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) { Text("＋ 添加 AI 配置") }

            // ---------- 订阅源管理（首页只读；增删改与排序集中在这里） ----------
            SectionTitle("订阅源管理")
            HintText("新增、删除、编辑、排序都在本页进行，排序即时应用到首页。")
            feeds.forEachIndexed { index, fw ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            fw.feed.title + if (fw.feed.isBuiltin) "（内置）" else "",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            fw.feed.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = { vm.moveFeed(fw.feed.id, -1) },
                        enabled = index > 0 && !busy
                    ) { Text("↑") }
                    TextButton(
                        onClick = { vm.moveFeed(fw.feed.id, 1) },
                        enabled = index < feeds.size - 1 && !busy
                    ) { Text("↓") }
                    TextButton(onClick = { feedToEdit = fw }) { Text("编辑") }
                    TextButton(onClick = { feedToDelete = fw }) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                Hairline()
            }
            Row(Modifier.fillMaxWidth()) {
                TextButton(onClick = { showAddFeedDialog = true }) { Text("＋ 添加订阅") }
                TextButton(onClick = vm::restoreDefaults) { Text("恢复默认订阅") }
            }
            Row(Modifier.fillMaxWidth()) {
                TextButton(onClick = {
                    if (feeds.isEmpty()) {
                        scope.launch { snackbarHostState.showSnackbar("暂无可复制的订阅") }
                    } else {
                        clipboard.setText(
                            AnnotatedString(feeds.joinToString("\n") { it.feed.url })
                        )
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "已复制 ${feeds.size} 条订阅链接到剪贴板"
                            )
                        }
                    }
                }) { Text("批量复制链接") }
                TextButton(onClick = { showImportDialog = true }) { Text("导入链接") }
            }

            // ---------- 关于 ----------
            SectionTitle("关于")
            HintText("译报 v${BuildConfig.VERSION_NAME}（Debug 构建）· 包名 rss.reader.translation.ricky")
            HintText("开源协议 GPL-3.0。交互设计参考 Feeder（spacecowboy）与 Capy Reader（jocmp），二者均为 GPL-3.0 开源项目。")
            HintText("翻译引擎：用户自配置 AI 服务（Chat Completions / Responses / Messages 三协议）。无预设模板，Key 仅保存在本机。")
            HintText("内置订阅源：BBC News、卫报国际版、RFA 英语，可随时删除、新增、修改。")
            HintText("本应用仅供个人学习使用。")
            Spacer(Modifier.height(40.dp))
        }
    }

    // ---------- 对话框 ----------

    if (showConfigDialog) {
        AiConfigDialog(
            initial = editingConfig,
            onDismiss = { showConfigDialog = false },
            onSave = { config, reportError ->
                vm.saveConfig(config) { ok, err ->
                    if (ok) showConfigDialog = false else reportError(err)
                }
            }
        )
    }

    feedToEdit?.let { fw ->
        var newUrl by remember(fw.feed.id) { mutableStateOf(fw.feed.url) }
        AlertDialog(
            onDismissRequest = { feedToEdit = null },
            title = { Text("编辑订阅") },
            text = {
                Column {
                    OutlinedTextField(
                        value = newUrl,
                        onValueChange = { newUrl = it },
                        label = { Text("Feed 地址") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "保存后将重新抓取该地址并更新订阅信息，已有文章保留。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newUrl.isNotBlank() && newUrl.trim() != fw.feed.url && !busy,
                    onClick = {
                        vm.updateFeedUrl(fw.feed.id, newUrl.trim())
                        feedToEdit = null
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { feedToEdit = null }) { Text("取消") }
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

    if (showImportDialog) {
        ImportLinksDialog(
            busy = busy,
            onDismiss = { showImportDialog = false },
            onConfirm = { text ->
                showImportDialog = false
                vm.importLinks(text)
            }
        )
    }

    if (showAddFeedDialog) {
        AddFeedDialog(
            busy = busy,
            onDismiss = { showAddFeedDialog = false },
            onConfirm = { url ->
                vm.addFeed(url) { ok -> if (ok) showAddFeedDialog = false }
            }
        )
    }
}

/** 添加订阅（从首页迁移而来，设置页为唯一管理入口）。 */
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

/** 批量导入订阅链接：粘贴文本，按行/分号/空白切分后逐个添加。 */
@Composable
private fun ImportLinksDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("导入订阅链接") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("粘贴订阅链接") },
                    placeholder = {
                        Text("每行一个链接，例如：\nhttps://feeds.bbci.co.uk/news/rss.xml\nhttps://example.com/feed.xml")
                    },
                    minLines = 5,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "将逐个添加；已订阅的地址自动跳过，抓取失败的会跳过并在完成后提示原因。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank() && !busy
            ) {
                Text(if (busy) "添加中…" else "添加")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") }
        }
    )
}

@Composable
private fun AiConfigDialog(
    initial: AiConfigEntity?,
    onDismiss: () -> Unit,
    onSave: (AiConfigEntity, (String?) -> Unit) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var protocol by remember { mutableStateOf(initial?.protocol ?: AiTranslateEngine.PROTOCOL_CHAT) }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl.orEmpty()) }
    var apiKey by remember { mutableStateOf(initial?.apiKey.orEmpty()) }
    var model by remember { mutableStateOf(initial?.model.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    val placeholderUrl = when (protocol) {
        AiTranslateEngine.PROTOCOL_RESPONSES -> "https://api.openai.com/v1"
        AiTranslateEngine.PROTOCOL_MESSAGES -> "https://api.anthropic.com/v1"
        else -> "https://api.deepseek.com/v1"
    }
    val placeholderModel = when (protocol) {
        AiTranslateEngine.PROTOCOL_RESPONSES -> "gpt-4o-mini"
        AiTranslateEngine.PROTOCOL_MESSAGES -> "claude-3-5-haiku-20241022"
        else -> "deepseek-chat"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加 AI 配置" else "编辑 AI 配置") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称（如：DeepSeek）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "协议",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AiTranslateEngine.PROTOCOL_LABELS.forEach { (key, label) ->
                    PickerRow(selected = protocol == key, label = label) { protocol = key }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    placeholder = { Text(placeholderUrl) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "OpenAI 兼容服务填到 /v1 为止，App 自动追加接口路径。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    placeholder = { Text("仅保存在本机") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("模型名") },
                    placeholder = { Text(placeholderModel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    AiConfigEntity(
                        id = initial?.id ?: 0L,
                        name = name.trim(),
                        protocol = protocol,
                        baseUrl = baseUrl.trim(),
                        apiKey = apiKey.trim(),
                        model = model.trim()
                    )
                ) { err -> error = err }
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun HintText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
}
