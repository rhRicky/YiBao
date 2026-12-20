package rss.reader.translation.ricky.data.repo

import kotlinx.coroutines.flow.Flow
import okhttp3.OkHttpClient
import rss.reader.translation.ricky.data.db.AppDatabase
import rss.reader.translation.ricky.data.db.ArticleEntity
import rss.reader.translation.ricky.data.db.FeedEntity
import rss.reader.translation.ricky.data.db.FeedWithUnread
import rss.reader.translation.ricky.data.feed.FeedItem
import rss.reader.translation.ricky.data.feed.FeedParser
import rss.reader.translation.ricky.data.feed.SeedFeeds
import rss.reader.translation.ricky.data.feed.SiteFetcher

class FeedRepository(private val db: AppDatabase, http: OkHttpClient) {

    private val feedDao = db.feedDao()
    private val articleDao = db.articleDao()
    private val paragraphDao = db.paragraphDao()
    private val cacheDao = db.translationCacheDao()
    private val siteFetcher = SiteFetcher(http)

    val feeds: Flow<List<FeedWithUnread>> = feedDao.observeWithUnread()

    data class RefreshResult(
        val feedTitle: String,
        val added: Int,
        val error: String? = null
    )

    /** 添加订阅：抓取 → 解析 → 入库。地址已存在时直接返回现有订阅。 */
    suspend fun addFeedByUrl(rawUrl: String, isBuiltin: Boolean = false): FeedEntity {
        val url = normalizeUrl(rawUrl)
        feedDao.getByUrl(url)?.let { return it }
        val result = siteFetcher.fetch(url, SiteFetcher.ACCEPT_FEED)
        val parsed = FeedParser.parse(result.body)
        val id = feedDao.insert(
            FeedEntity(
                url = url,
                title = parsed.title,
                siteUrl = parsed.siteUrl,
                description = parsed.description,
                isBuiltin = isBuiltin,
                workingUa = result.usedUa
            )
        )
        return checkNotNull(feedDao.getById(id))
    }

    /** 修改订阅地址：重新抓取并更新元数据（保留已有文章）。 */
    suspend fun updateFeedUrl(feedId: Long, rawUrl: String): FeedEntity {
        val feed = checkNotNull(feedDao.getById(feedId)) { "订阅不存在" }
        val url = normalizeUrl(rawUrl)
        val existing = feedDao.getByUrl(url)
        if (existing != null && existing.id != feedId) {
            throw IllegalArgumentException("该地址已订阅")
        }
        val result = siteFetcher.fetch(url, SiteFetcher.ACCEPT_FEED)
        val parsed = FeedParser.parse(result.body)
        val updated = feed.copy(
            url = url,
            title = if (feed.isBuiltin) feed.title else parsed.title.ifBlank { feed.title },
            siteUrl = parsed.siteUrl ?: feed.siteUrl,
            workingUa = result.usedUa,
            lastFetchedAt = System.currentTimeMillis()
        )
        feedDao.update(updated)
        return updated
    }

    private fun normalizeUrl(raw: String): String {
        val u = raw.trim()
        require(u.isNotBlank()) { "订阅地址不能为空" }
        return if (u.startsWith("http://") || u.startsWith("https://")) u else "https://$u"
    }

    suspend fun refreshFeed(feed: FeedEntity): RefreshResult = try {
        val result = siteFetcher.fetch(feed.url, SiteFetcher.ACCEPT_FEED, feed.workingUa)
        val parsed = FeedParser.parse(result.body)
        val added = upsertItems(feed.id, parsed.items)
        val updated = feed.copy(
            // 内置源保留中文种子名，不被源返回的英文标题覆盖
            title = if (feed.isBuiltin || parsed.title.isBlank()) feed.title else parsed.title,
            siteUrl = parsed.siteUrl ?: feed.siteUrl,
            lastFetchedAt = System.currentTimeMillis(),
            workingUa = result.usedUa
        )
        feedDao.update(updated)
        RefreshResult(updated.title, added)
    } catch (e: Exception) {
        RefreshResult(feed.title, 0, error = e.message ?: "抓取失败")
    }

    /** 逐个刷新全部订阅（顺序执行，对源站友好）。返回 (成功源数, 新增文章数)。 */
    suspend fun refreshAll(onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): Pair<Int, Int> {
        val all = feedDao.getAll()
        var ok = 0
        var addedTotal = 0
        all.forEachIndexed { index, feed ->
            val r = refreshFeed(feed)
            if (r.error == null) ok++
            addedTotal += r.added
            onProgress(index + 1, all.size)
        }
        return ok to addedTotal
    }

    private suspend fun upsertItems(feedId: Long, items: List<FeedItem>): Int {
        var added = 0
        val now = System.currentTimeMillis()
        for (item in items) {
            val existing = articleDao.findByGuid(feedId, item.guid)
            if (existing == null) {
                articleDao.insert(
                    ArticleEntity(
                        feedId = feedId,
                        guid = item.guid,
                        title = item.title,
                        author = item.author,
                        link = item.link,
                        summaryHtml = item.summaryHtml,
                        contentHtml = item.contentHtml,
                        publishedAt = item.publishedAt,
                        fetchedAt = now,
                        imageUrl = item.imageUrl
                    )
                )
                added++
            }
            // 已存在的文章不覆盖（保留已读状态与已抓取的全文进度）
        }
        return added
    }

    suspend fun deleteFeed(feedId: Long) {
        val feed = feedDao.getById(feedId) ?: return
        articleDao.deleteByFeed(feedId)
        feedDao.delete(feed)
    }

    /**
     * 清理全部阅读数据：文章、段落、译文缓存（translation_cache）一并删除。
     * 仅保留订阅源（feeds）与 AI 配置（ai_configs）。返回删除的文章数。
     */
    suspend fun clearAllReadingData(): Int {
        paragraphDao.clearAll()
        val n = articleDao.clearAll()
        cacheDao.clearAll()
        return n
    }

    /**
     * 上移(-1)/下移(+1)订阅源：按当前展示顺序交换位置后，
     * 将 sortOrder 重排为 0..n-1 持久化。首页按 ORDER BY sortOrder 查询，即时生效；
     * 重排同时消除了新增源（sortOrder 默认 0）与种子源的排序冲突。
     */
    suspend fun moveFeed(feedId: Long, delta: Int) {
        val list = feedDao.getAll().toMutableList()
        val idx = list.indexOfFirst { it.id == feedId }
        val target = idx + delta
        if (idx < 0 || target < 0 || target >= list.size) return
        val moved = list.removeAt(idx)
        list.add(target, moved)
        list.forEachIndexed { i, f ->
            if (f.sortOrder != i) feedDao.update(f.copy(sortOrder = i))
        }
    }

    /** 仅在用户显式点击"恢复默认订阅"时调用：只补齐缺失的内置源。 */
    suspend fun restoreDefaults(): Int {
        var restored = 0
        for (seed in SeedFeeds.toEntities()) {
            if (feedDao.getByUrl(seed.url) == null) {
                feedDao.insert(seed)
                restored++
            }
        }
        return restored
    }
}
