@file:OptIn(ExperimentalMaterial3Api::class)

package rss.reader.translation.ricky.ui.reader

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import rss.reader.translation.ricky.data.db.AiConfigEntity
import rss.reader.translation.ricky.data.db.ParagraphEntity
import rss.reader.translation.ricky.ui.components.EmptyState
import rss.reader.translation.ricky.ui.components.Hairline
import rss.reader.translation.ricky.ui.components.PickerRow
import rss.reader.translation.ricky.util.DateUtil

/** 阅读页：段落展示 + 三种模式（原文/对照/译文）+ 引擎选择 + 逐段/整篇翻译。 */
@Composable
fun ReaderScreen(
    articleId: Long,
    onBack: () -> Unit
) {
    val vm: ReaderViewModel = viewModel(factory = ReaderViewModelFactory(articleId))
    val article by vm.article.collectAsStateWithLifecycle()
    val paragraphs by vm.paragraphs.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val loadingBody by vm.loadingBody.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val defaultEngineId by vm.defaultEngineId.collectAsStateWithLifecycle()
    val aiConfigs by vm.aiConfigs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showEnginePicker by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    val engineLabel = remember(vm.engineOverride, defaultEngineId, aiConfigs) {
        val id = vm.engineOverride ?: defaultEngineId
        val name = when {
            id == "google" -> "Google"
            id.startsWith("ai:") -> aiConfigs.find { "ai:${it.id}" == id }?.name ?: "AI"
            else -> "默认"
        }
        "引擎 · $name ▾"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (paragraphs.isNotEmpty()) {
                Column {
                    Hairline()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ModeButton("原文", vm.mode == ReadMode.ORIGINAL) {
                            vm.mode = ReadMode.ORIGINAL
                        }
                        ModeButton("对照", vm.mode == ReadMode.SIDE_BY_SIDE) {
                            vm.mode = ReadMode.SIDE_BY_SIDE
                        }
                        ModeButton("译文", vm.mode == ReadMode.TRANSLATED) {
                            vm.mode = ReadMode.TRANSLATED
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = vm::translateAll, enabled = !busy) {
                            Text(if (busy) "翻译中…" else "✦ 翻译全文")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) { Text("← 返回") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showEnginePicker = true }) {
                    Text(
                        engineLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Hairline()

            val art = article
            if (art != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        art.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            buildString {
                                art.author?.takeIf { it.isNotBlank() }?.let { append(it).append(" · ") }
                                append(DateUtil.format(art.publishedAt))
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { openLink(context, art.link) }) {
                            Text("阅读原文", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Hairline()
            }

            when {
                loadingBody -> {
                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Text(
                                "正在提取正文…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 12.dp)
                            )
                        }
                    }
                }

                paragraphs.isEmpty() -> {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        EmptyState("未能提取正文\n可重试，或点「阅读原文」直接查看网页")
                        TextButton(onClick = vm::retryLoadBody) { Text("重试提取正文") }
                    }
                }

                else -> {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 32.dp)
                    ) {
                        items(paragraphs, key = { it.id }) { paragraph ->
                            ParagraphBlock(
                                paragraph = paragraph,
                                mode = vm.mode,
                                onTranslate = { vm.translateOne(paragraph) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEnginePicker) {
        EnginePickerDialog(
            defaultEngineId = defaultEngineId,
            configs = aiConfigs,
            current = vm.engineOverride,
            onPick = { id ->
                vm.engineOverride = id
                showEnginePicker = false
            },
            onDismiss = { showEnginePicker = false }
        )
    }
}

@Composable
private fun ModeButton(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun ParagraphBlock(
    paragraph: ParagraphEntity,
    mode: ReadMode,
    onTranslate: () -> Unit
) {
    val isCode = paragraph.type == "CODE"
    val isHeading = paragraph.type == "HEADING"
    val originalStyle = when {
        isHeading -> MaterialTheme.typography.titleLarge
        isCode -> MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
        else -> MaterialTheme.typography.bodyLarge
    }
    val translatedStyle = when {
        isHeading -> MaterialTheme.typography.titleLarge
        isCode -> MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
        else -> MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.SansSerif)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = if (isHeading) 12.dp else 7.dp,
                bottom = if (isHeading) 4.dp else 7.dp
            )
    ) {
        if (mode != ReadMode.TRANSLATED) {
            Text(
                paragraph.originalText,
                style = originalStyle,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        if (mode != ReadMode.ORIGINAL) {
            val translated = paragraph.translatedText
            when {
                translated != null -> Text(
                    translated,
                    style = translatedStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 6.dp)
                )

                paragraph.translateFailed -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        "翻译失败",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onTranslate) { Text("重试", style = MaterialTheme.typography.bodySmall) }
                }

                isCode -> Text(
                    "（代码段不翻译）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )

                else -> Text(
                    "⋯ 点击翻译此段",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clickable(onClick = onTranslate)
                )
            }
        }
    }
}

@Composable
private fun EnginePickerDialog(
    defaultEngineId: String,
    configs: List<AiConfigEntity>,
    current: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultLabel = remember(defaultEngineId, configs) {
        if (defaultEngineId == "google") {
            "Google 翻译"
        } else {
            configs.find { "ai:${it.id}" == defaultEngineId }?.name ?: "Google 翻译"
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("翻译引擎（仅本篇）") },
        text = {
            Column {
                PickerRow(
                    selected = current == null,
                    label = "跟随全局默认（$defaultLabel）"
                ) { onPick(null) }
                PickerRow(
                    selected = current == "google",
                    label = "Google 翻译（网页接口，免配置）"
                ) { onPick("google") }
                configs.forEach { config ->
                    PickerRow(
                        selected = current == "ai:${config.id}",
                        label = "AI · ${config.name}（${config.model}）"
                    ) { onPick("ai:${config.id}") }
                }
                if (configs.isEmpty()) {
                    Text(
                        "尚未配置 AI 服务，可到「设置 → AI 服务配置」添加",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

private fun openLink(context: Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
