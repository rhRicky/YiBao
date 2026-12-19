package rss.reader.translation.ricky.ui.articles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import rss.reader.translation.ricky.core.ServiceLocator
import rss.reader.translation.ricky.data.db.ArticleEntity

class ArticleListViewModel(private val feedId: Long) : ViewModel() {

    private val repo = ServiceLocator.feedRepo
    private val articleDao = ServiceLocator.db.articleDao()
    private val feedDao = ServiceLocator.db.feedDao()

    /** feedId < 0 表示"全部文章"。 */
    val articles: StateFlow<List<ArticleEntity>> =
        (if (feedId < 0) articleDao.observeAll() else articleDao.observeByFeed(feedId))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val feedTitle: StateFlow<String> = repo.feeds
        .map { list ->
            if (feedId < 0) "全部文章"
            else list.firstOrNull { it.feed.id == feedId }?.feed?.title ?: "全部文章"
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "全部文章")

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() {
        _message.value = null
    }

    fun refresh() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            if (feedId < 0) {
                val (ok, added) = repo.refreshAll()
                _message.value = "已更新 $ok 个源，新增 $added 篇"
            } else {
                val feed = feedDao.getById(feedId)
                if (feed != null) {
                    val r = repo.refreshFeed(feed)
                    _message.value = r.error?.let { "更新失败：$it" }
                        ?: "「${r.feedTitle}」新增 ${r.added} 篇"
                }
            }
            _busy.value = false
        }
    }

    fun markRead(id: Long) {
        viewModelScope.launch { articleDao.markRead(id) }
    }
}

class ArticleListViewModelFactory(private val feedId: Long) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        ArticleListViewModel(feedId) as T
}
