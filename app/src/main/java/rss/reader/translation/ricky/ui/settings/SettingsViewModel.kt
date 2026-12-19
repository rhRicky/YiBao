package rss.reader.translation.ricky.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import rss.reader.translation.ricky.core.ServiceLocator
import rss.reader.translation.ricky.data.db.AiConfigEntity
import rss.reader.translation.ricky.data.db.FeedWithUnread

class SettingsViewModel : ViewModel() {

    private val db = ServiceLocator.db
    private val repo = ServiceLocator.feedRepo
    private val prefs = ServiceLocator.prefs
    private val aiConfigDao = db.aiConfigDao()

    val configs: StateFlow<List<AiConfigEntity>> = aiConfigDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val feeds: StateFlow<List<FeedWithUnread>> = repo.feeds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val defaultEngineId: StateFlow<String> = prefs.defaultEngineId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() {
        _message.value = null
    }

    fun setDefaultEngine(engineId: String) {
        viewModelScope.launch { prefs.setDefaultEngineId(engineId) }
    }

    // ---------------- AI 配置 ----------------

    fun saveConfig(config: AiConfigEntity, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            runCatching {
                require(config.name.isNotBlank()) { "请填写名称" }
                require(config.baseUrl.isNotBlank()) { "请填写 Base URL" }
                require(config.model.isNotBlank()) { "请填写模型名" }
                if (config.id == 0L) aiConfigDao.insert(config) else aiConfigDao.update(config)
            }.onSuccess { onDone(true, null) }
                .onFailure { onDone(false, it.message) }
            _busy.value = false
        }
    }

    fun deleteConfig(config: AiConfigEntity) {
        viewModelScope.launch { aiConfigDao.delete(config) }
    }

    // ---------------- 订阅管理 ----------------

    fun deleteFeed(feedId: Long) {
        viewModelScope.launch { repo.deleteFeed(feedId) }
    }

    fun updateFeedUrl(feedId: Long, url: String) {
        viewModelScope.launch {
            _busy.value = true
            runCatching { repo.updateFeedUrl(feedId, url) }
                .onSuccess { _message.value = "已更新为「${it.title}」" }
                .onFailure { _message.value = "更新失败：${it.message}" }
            _busy.value = false
        }
    }

    /** 新增订阅（设置页专用入口；添加后立即拉取一次文章）。 */
    fun addFeed(url: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            runCatching { repo.addFeedByUrl(url) }
                .onSuccess { feed ->
                    runCatching { repo.refreshFeed(feed) }
                    _message.value = "已订阅「${feed.title}」"
                    onDone(true)
                }
                .onFailure { e ->
                    _message.value = "订阅失败：${e.message}"
                    onDone(false)
                }
            _busy.value = false
        }
    }

    /** 上移(-1)/下移(+1)订阅源；新顺序持久化到 sortOrder，首页即时生效。 */
    fun moveFeed(feedId: Long, delta: Int) {
        viewModelScope.launch { repo.moveFeed(feedId, delta) }
    }

    fun restoreDefaults() {
        viewModelScope.launch {
            _busy.value = true
            val n = repo.restoreDefaults()
            _message.value = if (n > 0) "已恢复 $n 个默认订阅" else "默认订阅均已存在"
            _busy.value = false
        }
    }

    // ---------------- 订阅链接批量导入 ----------------

    /**
     * 批量导入订阅链接：按换行/分号/空白切分，逐个添加。
     * 已订阅的地址视为成功（addFeedByUrl 幂等）；失败聚合展示前 2 条原因。
     */
    fun importLinks(raw: String) {
        viewModelScope.launch {
            _busy.value = true
            val urls = raw.split(Regex("[;\\s]+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            if (urls.isEmpty()) {
                _message.value = "未发现有效链接"
            } else {
                var ok = 0
                val failures = mutableListOf<String>()
                for (url in urls) {
                    runCatching { repo.addFeedByUrl(url) }
                        .onSuccess { ok++ }
                        .onFailure { e ->
                            failures.add("${url.take(56)} → ${e.message ?: "失败"}")
                        }
                }
                _message.value = buildString {
                    append("导入完成：成功 $ok 个")
                    if (failures.isNotEmpty()) {
                        append("，失败 ${failures.size} 个：")
                        failures.take(2).forEach { append("\n· $it") }
                        if (failures.size > 2) append("\n…另有 ${failures.size - 2} 个")
                    }
                }
            }
            _busy.value = false
        }
    }
}
