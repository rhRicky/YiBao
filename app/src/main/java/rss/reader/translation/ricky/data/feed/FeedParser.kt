package rss.reader.translation.ricky.data.feed

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import rss.reader.translation.ricky.util.DateUtil

/**
 * Feed 解析：RSS 2.0 / Atom（Jsoup XML 模式）+ JSON Feed（org.json）。
 * 不引入 Rome 依赖，三种格式统一产出 ParsedFeed。
 */
object FeedParser {

    fun parse(body: String): ParsedFeed {
        val trimmed = body.trimStart()
        return if (trimmed.startsWith("{")) parseJsonFeed(trimmed) else parseXmlFeed(body)
    }

    // ---------------- RSS 2.0 / Atom ----------------

    private fun parseXmlFeed(body: String): ParsedFeed {
        val doc = Jsoup.parse(body, "", Parser.xmlParser())

        val rssItems = doc.getElementsByTag("item")
        if (rssItems.isNotEmpty()) {
            val channel = doc.getElementsByTag("channel").firstOrNull() ?: doc
            val title = channel.firstText("title")
            val siteUrl = channel.firstText("link").orNullIfBlank()
            val description = channel.firstText("description").orNullIfBlank()
            val items = rssItems.mapNotNull { el ->
                runCatching {
                    val guid = el.firstText("guid").ifBlank { el.firstText("link") }
                    val link = el.firstText("link")
                    val title = el.firstText("title").ifBlank { "（无标题）" }
                    if (link.isBlank() && guid.isBlank()) return@runCatching null
                    val encoded = el.getElementsByTag("content:encoded").firstOrNull()
                        ?.text()?.trim().orNullIfBlank()
                    val desc = el.firstText("description").orNullIfBlank()
                    FeedItem(
                        guid = guid.ifBlank { "hash:${title.hashCode()}" },
                        title = title,
                        link = link.ifBlank { guid },
                        author = el.firstText("author").orNullIfBlank(),
                        summaryHtml = desc,
                        contentHtml = encoded ?: desc,
                        publishedAt = DateUtil.parse(
                            el.firstText("pubDate").ifBlank { el.firstText("date") }.orNullIfBlank()
                        ),
                        imageUrl = el.rssItemImageUrl()
                    )
                }.getOrNull()
            }
            return ParsedFeed(
                title = title.ifBlank { "未命名源" },
                siteUrl = siteUrl,
                description = description,
                items = items
            )
        }

        val entries = doc.getElementsByTag("entry")
        if (entries.isNotEmpty()) {
            val feedTitle = doc.firstText("title")
            val siteUrl = doc.getElementsByTag("link")
                .firstOrNull { it.attr("rel") != "self" && it.attr("rel") != "replies" }
                ?.attr("href").orNullIfBlank()
            val items = entries.mapNotNull { el ->
                runCatching {
                    val id = el.firstText("id")
                    val link = el.getElementsByTag("link")
                        .firstOrNull { it.attr("rel") != "self" && it.attr("rel") != "replies" }
                        ?.attr("href").orEmpty()
                    if (id.isBlank() && link.isBlank()) return@runCatching null
                    val content = el.firstText("content").orNullIfBlank()
                    val summary = el.firstText("summary").orNullIfBlank()
                    FeedItem(
                        guid = id.ifBlank { link },
                        title = el.firstText("title").ifBlank { "（无标题）" },
                        link = link.ifBlank { id },
                        author = el.firstText("author").orNullIfBlank(),
                        summaryHtml = summary,
                        contentHtml = content ?: summary,
                        publishedAt = DateUtil.parse(
                            el.firstText("published").ifBlank { el.firstText("updated") }.orNullIfBlank()
                        ),
                        imageUrl = el.atomEntryImageUrl()
                    )
                }.getOrNull()
            }
            return ParsedFeed(
                title = feedTitle.ifBlank { "未命名源" },
                siteUrl = siteUrl,
                description = null,
                items = items
            )
        }

        throw IllegalArgumentException("不是可识别的 RSS / Atom feed")
    }

    // ---------------- JSON Feed ----------------

    private fun parseJsonFeed(body: String): ParsedFeed {
        val obj = JSONObject(body)
        val title = obj.optString("title").ifBlank { "未命名源" }
        val siteUrl = obj.optString("home_page").orNullIfBlank()
        val description = obj.optString("description").orNullIfBlank()
        val arr: JSONArray = obj.optJSONArray("items") ?: JSONArray()
        val items = mutableListOf<FeedItem>()
        for (i in 0 until arr.length()) {
            val it = arr.optJSONObject(i) ?: continue
            val id = it.optString("id")
            val url = it.optString("url")
            if (id.isBlank() && url.isBlank()) continue
            val contentHtmlRaw = it.optString("content_html")
            val contentTextRaw = it.optString("content_text")
            val contentHtml = when {
                contentHtmlRaw.isNotBlank() -> contentHtmlRaw
                contentTextRaw.isNotBlank() -> contentTextRaw
                else -> null
            }
            val authorName = it.optJSONObject("author")?.optString("name").orNullIfBlank()
            items.add(
                FeedItem(
                    guid = id.ifBlank { url },
                    title = it.optString("title").ifBlank { "（无标题）" },
                    link = url.ifBlank { id },
                    author = authorName,
                    summaryHtml = it.optString("summary").orNullIfBlank(),
                    contentHtml = contentHtml,
                    publishedAt = DateUtil.parse(
                        it.optString("date_published").ifBlank { it.optString("date_modified") }.orNullIfBlank()
                    )
                )
            )
        }
        return ParsedFeed(title, siteUrl, description, items)
    }

    // ---------------- 工具 ----------------

    private fun Element.firstText(tag: String): String =
        getElementsByTag(tag).firstOrNull()?.text()?.trim().orEmpty()

    private fun String?.orNullIfBlank(): String? = this?.trim()?.ifEmpty { null }

    /** RSS item 级图片：media:thumbnail → media:content(图片) → enclosure(图片)。 */
    private fun Element.rssItemImageUrl(): String? {
        getElementsByTag("media:thumbnail").firstOrNull()
            ?.attr("url")?.takeIf { it.isNotBlank() }?.let { return it }
        getElementsByTag("media:content").firstOrNull()?.let { c ->
            val type = c.attr("type")
            if (type.isBlank() || type.startsWith("image/")) {
                c.attr("url").takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        getElementsByTag("enclosure").firstOrNull()?.let { e ->
            if (e.attr("type").startsWith("image/")) {
                e.attr("url").takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return null
    }

    // Atom entry 级图片：media:thumbnail → link[rel=enclosure]（图片类型）
    // 注意：此处不能用 KDoc——注释文本里的 "image/*" 含 /* 会触发 Kotlin 块注释嵌套
    private fun Element.atomEntryImageUrl(): String? {
        getElementsByTag("media:thumbnail").firstOrNull()
            ?.attr("url")?.takeIf { it.isNotBlank() }?.let { return it }
        getElementsByTag("link").firstOrNull {
            it.attr("rel") == "enclosure" && it.attr("type").startsWith("image/")
        }?.attr("href")?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }
}
