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

    /** 全部文章总数（清理确认对话框用）。 */
    val totalArticles: StateFlow<Int> =
        ServiceLocator.db.articleDao().observeTotalCount()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** 译文缓存条数：文章为 0 但缓存有残留时，清理按钮仍可用。 */
    val cacheCount: StateFlow<Int> =
        ServiceLocator.db.translationCacheDao().observeCount()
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

    /** 清理全部阅读数据：文章、段落、译文缓存；订阅源与 AI 配置保留。 */
    fun clearAllReadingData() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val n = repo.clearAllReadingData()
            _message.value = if (n > 0) {
                "已清理 $n 篇文章及全部译文结果（订阅源与 AI 配置保留）"
            } else {
                "已清理全部译文结果（订阅源与 AI 配置保留）"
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

}
