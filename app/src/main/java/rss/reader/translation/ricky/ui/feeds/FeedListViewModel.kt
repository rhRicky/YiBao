package rss.reader.translation.ricky.ui.feeds

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import rss.reader.translation.ricky.core.ServiceLocator
import rss.reader.translation.ricky.data.db.FeedWithUnread
import rss.reader.translation.ricky.data.feed.SeedFeeds

class FeedListViewModel : ViewModel() {

    private val repo = ServiceLocator.feedRepo
    private val prefs = ServiceLocator.prefs

    val feeds: StateFlow<List<FeedWithUnread>> = repo.feeds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 全部文章总数（清理确认对话框与按钮可用性用）。 */
    val totalArticles: StateFlow<Int> =
        ServiceLocator.db.articleDao().observeTotalCount()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() {
        _message.value = null
    }

    init {
        seedIfNeeded()
    }

    /** 首次启动播种内置源（只播一次，之后删除不恢复）。 */
    private fun seedIfNeeded() {
        viewModelScope.launch {
            if (!prefs.seedsImported.first()) {
                _busy.value = true
                for (seed in SeedFeeds.toEntities()) {
                    runCatching { repo.addFeedByUrl(seed.url, isBuiltin = true) }
                }
                prefs.setSeedsImported(true)
                _busy.value = false
            }
        }
    }

    fun deleteFeed(feedId: Long) {
        viewModelScope.launch { repo.deleteFeed(feedId) }
    }

    /** 清理所有文章（订阅与译文缓存保留）。 */
    fun clearAllArticles() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val n = repo.clearAllArticles()
            _message.value = if (n > 0) {
                "已清理 $n 篇文章（订阅与译文缓存保留）"
            } else {
                "没有可清理的文章"
            }
            _busy.value = false
        }
    }

    fun refreshAll() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val (ok, added) = repo.refreshAll()
            _message.value = "更新完成：$ok 个源成功，新增 $added 篇文章"
            _busy.value = false
        }
    }

    fun addFeed(url: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            runCatching { repo.addFeedByUrl(url) }
                .onSuccess { feed ->
                    _message.value = "已订阅「${feed.title}」，正在拉取文章…"
                    runCatching { repo.refreshFeed(feed) }
                    onDone(true)
                }
                .onFailure { e ->
                    _message.value = "订阅失败：${e.message}"
                    onDone(false)
                }
            _busy.value = false
        }
    }
}
