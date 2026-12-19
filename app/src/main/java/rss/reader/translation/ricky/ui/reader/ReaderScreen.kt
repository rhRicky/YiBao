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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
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
            id.startsWith("ai:") -> aiConfigs.find { "ai:${it.id}" == id }?.name ?: "AI"
            id.isBlank() && aiConfigs.isNotEmpty() -> aiConfigs.first().name
            id.isBlank() -> "未配置"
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
                        TextButton(onClick = vm::retractAllTranslations, enabled = !busy) {
                            Text("收回翻译")
                        }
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
                        TextButton(onClick = vm::reloadBody) {
                            Text("重载正文", style = MaterialTheme.typography.labelMedium)
                        }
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
                                onToggle = { vm.toggleParagraphTranslation(paragraph) }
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

/**
 * 段落块（报纸排版）：左侧一条粗竖线作为"翻译开关"。
 * - 淡色线 = 未翻译，点按 → 翻译（译文缓存命中则秒回、不发请求）
 * - 红色线 = 已有译文，点按 → 收回（缓存保留，再点不重复请求）
 * - 代码段无线不翻译；原文模式下不显示线。
 */
@Composable
private fun ParagraphBlock(
    paragraph: ParagraphEntity,
    mode: ReadMode,
    onToggle: () -> Unit
) {
    // 图片块：无竖线、不参与翻译；Coil 异步加载——文字段落即时渲染，
    // 图片慢（如代理线路差）时先显示淡色占位框，加载完成淡入，UI 全程不阻塞。
    if (paragraph.type == "IMAGE") {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(paragraph.originalText)
                    .crossfade(200)
                    .build(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 360.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Fit
            )
        }
        return
    }

    val isCode = paragraph.type == "CODE"
    val isHeading = paragraph.type == "HEADING"
    val showTranslationZone = mode != ReadMode.ORIGINAL
    val hasTranslation = paragraph.translatedText != null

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

    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(
                start = 10.dp,
                end = 16.dp,
                top = if (isHeading) 12.dp else 7.dp,
                bottom = if (isHeading) 4.dp else 7.dp
            )
    ) {
        if (showTranslationZone && !isCode) {
            // 翻译开关竖线（18dp 点击区，中央 4dp 粗线）
            Box(
                Modifier
                    .width(18.dp)
                    .fillMaxHeight()
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .width(4.dp)
                        .fillMaxHeight(0.92f)
                        .background(
                            if (hasTranslation) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            RoundedCornerShape(2.dp)
                        )
                )
            }
        } else {
            // 等宽占位，保证正文左缘对齐
            Box(Modifier.width(18.dp))
        }

        Column(
            Modifier
                .weight(1f)
                .padding(start = 10.dp)
        ) {
            if (mode != ReadMode.TRANSLATED) {
                Text(
                    paragraph.originalText,
                    style = originalStyle,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            if (showTranslationZone) {
                val translated = paragraph.translatedText
                when {
                    translated != null -> Text(
                        translated,
                        style = translatedStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 6.dp)
                    )

                    paragraph.translateFailed -> Text(
                        "翻译失败，点左侧竖线重试",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp)
                    )

                    isCode -> Text(
                        "（代码段不翻译）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )

                    // 纯译文模式且未翻译：占位保证竖线可见、可点
                    mode == ReadMode.TRANSLATED -> Spacer(Modifier.height(22.dp))

                    // 未翻译：不再显示占位文字，淡色竖线即"点按翻译"的暗示
                    else -> Unit
                }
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
        if (defaultEngineId.isNotBlank()) {
            configs.find { "ai:${it.id}" == defaultEngineId }?.name ?: "AI"
        } else {
            configs.firstOrNull()?.name ?: "未配置"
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
