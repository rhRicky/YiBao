package rss.reader.translation.ricky.data.feed

import rss.reader.translation.ricky.data.db.FeedEntity

/**
 * 内置默认订阅源（2026-12-18 逐一验证为有效 RSS 2.0，全部英文源）。
 * 只在首次启动播种一次；用户删除后不自动恢复（可在全局设置里手动"恢复默认订阅"）。
 */
object SeedFeeds {

    data class Seed(val title: String, val url: String, val siteUrl: String)

    val DEFAULTS = listOf(
        Seed(
            title = "BBC News",
            url = "https://feeds.bbci.co.uk/news/rss.xml",
            siteUrl = "https://www.bbc.co.uk/news"
        ),
        Seed(
            title = "卫报 · 国际",
            url = "https://www.theguardian.com/international/rss",
            siteUrl = "https://www.theguardian.com/international"
        ),
        Seed(
            title = "RFA 英语",
            url = "https://www.rfa.org/arc/outboundfeeds/english/rss/",
            siteUrl = "https://www.rfa.org"
        )
    )

    fun toEntities(): List<FeedEntity> = DEFAULTS.mapIndexed { index, seed ->
        FeedEntity(
            url = seed.url,
            title = seed.title,
            siteUrl = seed.siteUrl,
            isBuiltin = true,
            sortOrder = index
        )
    }
}
