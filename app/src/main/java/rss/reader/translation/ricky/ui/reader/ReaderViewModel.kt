package rss.reader.translation.ricky.ui.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import rss.reader.translation.ricky.core.ServiceLocator
import rss.reader.translation.ricky.data.db.AiConfigEntity
import rss.reader.translation.ricky.data.db.ParagraphEntity
import rss.reader.translation.ricky.data.feed.FullTextFetcher
import rss.reader.translation.ricky.data.feed.ParagraphInput

enum class ReadMode { ORIGINAL, SIDE_BY_SIDE, TRANSLATED }

class ReaderViewModel(private val articleId: Long) : ViewModel() {

    private val db = ServiceLocator.db
    private val prefs = ServiceLocator.prefs
    private val articleDao = db.articleDao()
    private val paragraphDao = db.paragraphDao()

    val article = articleDao.observeById(articleId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val paragraphs: StateFlow<List<ParagraphEntity>> = paragraphDao.observeByArticle(articleId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val defaultEngineId: StateFlow<String> = prefs.defaultEngineId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val aiConfigs: StateFlow<List<AiConfigEntity>> = db.aiConfigDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 阅读模式（快照状态，界面直接赋值；避免与手写 setter 的 JVM 签名冲突）。 */
    var mode by mutableStateOf(ReadMode.SIDE_BY_SIDE)

    /** 单篇引擎覆盖；null = 跟随全局默认。 */
    var engineOverride by mutableStateOf<String?>(null)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _loadingBody = MutableStateFlow(false)
    val loadingBody: StateFlow<Boolean> = _loadingBody.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() {
        _message.value = null
    }

    init {
        viewModelScope.launch {
            articleDao.markRead(articleId)
            if (paragraphDao.countFor(articleId) == 0) loadBody()
        }
    }

    /** 首次打开：抓正文（feed 内容足够则直接用，否则抓网页）并切段入库。 */
    private suspend fun loadBody() {
        _loadingBody.value = true
        val art = articleDao.getById(articleId)
        if (art == null) {
            _message.value = "文章不存在"
            _loadingBody.value = false
            return
        }
        val feed = db.feedDao().getById(art.feedId)
        val fetcher = FullTextFetcher(ServiceLocator.http)
        runCatching {
            fetcher.paragraphsFor(
                articleTitle = art.title,
                link = art.link,
                feedContent = art.contentHtml,
                feedSummary = art.summaryHtml,
                preferredUa = feed?.workingUa
            )
        }.onSuccess { inputs ->
            // feed 级缩略图兜底：正文没有内联图时，把 media:thumbnail 补为第一个图片块
            val finalInputs = when {
                inputs.none { it.type == "IMAGE" } && !art.imageUrl.isNullOrBlank() ->
                    listOf(ParagraphInput("IMAGE", art.imageUrl)) + inputs
                else -> inputs
            }
            if (finalInputs.isEmpty()) {
                _message.value = "未能从该页面提取正文"
            } else {
                paragraphDao.insertAll(
                    finalInputs.mapIndexed { index, input ->
                        ParagraphEntity(
                            articleId = articleId,
                            idx = index,
                            type = input.type,
                            originalText = input.text
                        )
                    }
                )
                articleDao.markFullTextFetched(articleId)
            }
        }.onFailure { e ->
            _message.value = "正文获取失败：${e.message}"
        }
        _loadingBody.value = false
    }

    fun retryLoadBody() {
        viewModelScope.launch { loadBody() }
    }

    /**
     * 重载正文：重新抓取并切段（用于旧文章补图片块等）。
     * 段落译文会重置，但 translation_cache 保留——再点翻译全部走缓存，零请求。
     */
    fun reloadBody() {
        if (_busy.value || _loadingBody.value) return
        viewModelScope.launch {
            paragraphDao.deleteByArticle(articleId)
            loadBody()
        }
    }

    fun translateAll() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val engineId = engineOverride ?: defaultEngineId.value
            val manager = ServiceLocator.translationManager
            val engine = manager.resolveEngine(engineId)
            if (engine == null) {
                _message.value = "暂无可用翻译引擎：请到「设置 → AI 服务配置」添加 AI 服务"
            } else {
                val pending = manager.pendingFor(articleId)
                if (pending.isEmpty()) {
                    _message.value = "没有待翻译的段落"
                } else {
                    val summary = manager.translateParagraphs(engine, pending)
                    _message.value = summary.message + "（引擎：${engine.displayName}）"
                }
            }
            _busy.value = false
        }
    }

    /**
     * 段落左侧竖线开关：
     * 已有译文 → 收回（缓存保留）；未翻译 → 翻译（缓存命中则秒回、不发请求）。
     */
    fun toggleParagraphTranslation(paragraph: ParagraphEntity) {
        if (_busy.value) return
        if (paragraph.translatedText != null) {
            viewModelScope.launch { paragraphDao.clearTranslated(paragraph.id) }
        } else {
            translateOne(paragraph)
        }
    }

    /** 一键收回本篇全部译文（译文缓存保留，再翻不重复请求）。 */
    fun retractAllTranslations() {
        if (_busy.value) return
        viewModelScope.launch {
            val n = paragraphDao.clearAllForArticle(articleId)
            _message.value = if (n > 0) {
                "已收回 $n 段译文（缓存保留，再翻不重复请求）"
            } else {
                "当前没有可收回的译文"
            }
        }
    }

    fun translateOne(paragraph: ParagraphEntity) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val engineId = engineOverride ?: defaultEngineId.value
            val manager = ServiceLocator.translationManager
            val engine = manager.resolveEngine(engineId)
            if (engine == null) {
                _message.value = "暂无可用翻译引擎：请到「设置 → AI 服务配置」添加 AI 服务"
            } else {
                manager.translateSingle(engine, paragraph)
                    .onFailure { e -> _message.value = "该段翻译失败：${e.message}" }
            }
            _busy.value = false
        }
    }
}

class ReaderViewModelFactory(private val articleId: Long) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        ReaderViewModel(articleId) as T
}
