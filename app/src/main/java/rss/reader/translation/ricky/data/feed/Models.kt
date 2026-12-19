package rss.reader.translation.ricky.data.feed

/** 解析后的 feed 元数据与条目（RSS 2.0 / Atom / JSON Feed 统一模型）。 */
data class ParsedFeed(
    val title: String,
    val siteUrl: String?,
    val description: String?,
    val items: List<FeedItem>
)

data class FeedItem(
    val guid: String,
    val title: String,
    val link: String,
    val author: String?,
    val summaryHtml: String?,
    val contentHtml: String?,
    val publishedAt: Long,
    /** feed 级图片（media:thumbnail / media:content / enclosure 图片类型）。 */
    val imageUrl: String? = null
)
