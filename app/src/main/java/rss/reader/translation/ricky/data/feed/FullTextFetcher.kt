package rss.reader.translation.ricky.data.feed

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/** 正文提取产出（尚未入库的段落）。type 与 ParagraphEntity.type 一致。 */
data class ParagraphInput(val type: String, val text: String)

/**
 * 正文抓取与段落切割。
 * 策略：feed 自带 contentHtml 文本量足够（≥400 字符）则直接用，否则抓原文网页；
 * 全部失败时退回 summary/标题，保证阅读页永远有内容。
 */
class FullTextFetcher(private val http: OkHttpClient) {

    private val siteFetcher = SiteFetcher(http)

    suspend fun paragraphsFor(
        articleTitle: String,
        link: String,
        feedContent: String?,
        feedSummary: String?,
        preferredUa: String?
    ): List<ParagraphInput> = withContext(Dispatchers.IO) {
        var html: String? = null
        if (!feedContent.isNullOrBlank() && Jsoup.parse(feedContent).text().length >= 400) {
            html = feedContent
        }
        if (html == null && link.isNotBlank()) {
            html = try {
                siteFetcher.fetch(link, SiteFetcher.ACCEPT_HTML, preferredUa).body
            } catch (_: Exception) {
                null
            }
        }
        if (html.isNullOrBlank()) {
            return@withContext splitParagraphs(feedSummary ?: feedContent ?: articleTitle)
        }
        splitParagraphs(html)
    }

    private fun splitParagraphs(html: String): List<ParagraphInput> {
        val doc = Jsoup.parse(html)
        doc.select(
            "script, style, noscript, iframe, form, nav, aside, footer, header, button, svg, link, meta"
        ).remove()

        // 正文容器启发式：文本量最大的候选元素（article/main/常见 class）
        val candidates = doc.select(
            "article, main, [class*=article], [class*=post], [class*=entry], " +
                "[class*=content], [id*=article], [id*=content]"
        )
        // Jsoup 的 Document 本身就是根元素（相当于 <html>），无 documentElement()
        val root: Element = candidates.maxByOrNull { it.text().length } ?: (doc.body() ?: doc)

        val blocks = root.select("p, h1, h2, h3, h4, h5, h6, li, blockquote, pre")
        val out = mutableListOf<ParagraphInput>()
        for (el in blocks) {
            if (out.size >= 400) break // 超长文保护
            val type = when (el.tagName()) {
                "h1", "h2", "h3", "h4", "h5", "h6" -> "HEADING"
                "li" -> "LIST"
                "blockquote" -> "QUOTE"
                "pre" -> "CODE"
                else -> "PARAGRAPH"
            }
            val text = if (type == "CODE") {
                el.wholeText().trim()
            } else {
                el.text().trim().replace(Regex("\\s+"), " ")
            }
            if (text.length < 2) continue
            out.add(ParagraphInput(type, text))
        }

        if (out.isEmpty()) {
            val all = (doc.body()?.text() ?: "").trim()
            if (all.length >= 2) {
                out.add(ParagraphInput("PARAGRAPH", all.replace(Regex("\\s+"), " ")))
            }
        }
        return out
    }
}
