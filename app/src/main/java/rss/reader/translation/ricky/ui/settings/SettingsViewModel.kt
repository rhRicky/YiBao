package rss.reader.translation.ricky.ui.settings

import android.net.Uri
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
import rss.reader.translation.ricky.data.feed.Opml
import rss.reader.translation.ricky.data.translate.AiTranslateEngine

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
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "google")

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
                if (config.protocol == AiTranslateEngine.PROTOCOL_GOOGLE_V2) {
                    // Google 官方接口：只需 API Key，Base URL 与模型名留空
                    require(config.apiKey.isNotBlank()) { "请填写 Google API Key" }
                } else {
                    require(config.baseUrl.isNotBlank()) { "请填写 Base URL" }
                    require(config.model.isNotBlank()) { "请填写模型名" }
                }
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

    fun restoreDefaults() {
        viewModelScope.launch {
            _busy.value = true
            val n = repo.restoreDefaults()
            _message.value = if (n > 0) "已恢复 $n 个默认订阅" else "默认订阅均已存在"
            _busy.value = false
        }
    }

    // ---------------- OPML ----------------

    fun exportOpml(uri: Uri) {
        viewModelScope.launch {
            val ok = Opml.export(ServiceLocator.appContext, uri, db.feedDao().getAll())
            _message.value = if (ok) "导出成功" else "导出失败"
        }
    }

    fun importOpml(uri: Uri) {
        viewModelScope.launch {
            _busy.value = true
            runCatching {
                Opml.import(ServiceLocator.appContext, uri) { url -> repo.addFeedByUrl(url) }
            }.onSuccess { added -> _message.value = "导入完成：成功添加 $added 个订阅" }
                .onFailure { _message.value = "导入失败：${it.message}" }
            _busy.value = false
        }
    }
}
