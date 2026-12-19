package rss.reader.translation.ricky.data.feed

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/** 正文提取产出（尚未入库的段落）。type: PARAGRAPH / HEADING / LIST / QUOTE / CODE / IMAGE。 */
data class ParagraphInput(val type: String, val text: String)

/**
 * 正文抓取与段落切割。
 * 策略：feed 自带 contentHtml 文本量足够（≥400 字符）则直接用，否则抓原文网页；
 * 全部失败时退回 summary/标题，保证阅读页永远有内容。
 *
 * v1.4：按文档顺序遍历，除文字块外还提取 <img> 为 IMAGE 块（保持原位置）：
 * - src → data-src → data-original 依次取（兼容懒加载站点）
 * - 相对地址按文章 URL 解析为绝对地址（Jsoup baseUri）
 * - 过滤 data: 内联图与 1×1 追踪像素，同图去重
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
            return@withContext splitParagraphs(feedSummary ?: feedContent ?: articleTitle, link)
        }
        splitParagraphs(html, link)
    }

    private fun splitParagraphs(html: String, baseUri: String): List<ParagraphInput> {
        // baseUri 用于把 <img src="相对路径"> 解析为绝对地址
        val doc = Jsoup.parse(html, baseUri)
        doc.select(
            "script, style, noscript, iframe, form, nav, aside, footer, header, button, svg, link, meta"
        ).remove()

        // 正文容器启发式：文本量最大的候选元素（article/main/常见 class）
        val candidates = doc.select(
            "article, main, [class*=article], [class*=post], [class*=entry], " +
                "[class*=content], [id*=article], [id*=content]"
        )
        val root: Element = candidates.maxByOrNull { it.text().length } ?: (doc.body() ?: doc)

        val out = mutableListOf<ParagraphInput>()
        val seenImages = mutableSetOf<String>()
        collectBlocks(root, out, seenImages)

        if (out.isEmpty()) {
            val all = (doc.body()?.text() ?: "").trim()
            if (all.length >= 2) {
                out.add(ParagraphInput("PARAGRAPH", all.replace(Regex("\\s+"), " ")))
            }
        }
        return out
    }

    /**
     * 文档顺序遍历：块级标签出文字块（内部再递归拾取 <img>），
     * img 出图片块，容器标签（div/section/figure…）递归下钻。
     */
    private fun collectBlocks(
        el: Element,
        out: MutableList<ParagraphInput>,
        seenImages: MutableSet<String>
    ) {
        if (out.size >= 400) return // 超长文保护
        for (child in el.children()) {
            if (out.size >= 400) return
            when (child.tagName()) {
                "img" -> addImageBlock(child, out, seenImages)

                "p", "h1", "h2", "h3", "h4", "h5", "h6", "li", "blockquote", "pre" -> {
                    val type = when (child.tagName()) {
                        "h1", "h2", "h3", "h4", "h5", "h6" -> "HEADING"
                        "li" -> "LIST"
                        "blockquote" -> "QUOTE"
                        "pre" -> "CODE"
                        else -> "PARAGRAPH"
                    }
                    val text = if (type == "CODE") {
                        child.wholeText().trim()
                    } else {
                        child.text().trim().replace(Regex("\\s+"), " ")
                    }
                    if (text.length >= 2) out.add(ParagraphInput(type, text))
                    // <p> 等块内可能夹带 <img>：递归拾取
                    collectBlocks(child, out, seenImages)
                }

                "picture", "source", "video", "audio" -> Unit

                else -> collectBlocks(child, out, seenImages)
            }
        }
    }

    private fun addImageBlock(
        img: Element,
        out: MutableList<ParagraphInput>,
        seenImages: MutableSet<String>
    ) {
        var url = img.absUrl("src")
        if (url.isBlank() || url.startsWith("data:")) url = img.absUrl("data-src")
        if (url.isBlank() || url.startsWith("data:")) url = img.absUrl("data-original")
        if (url.isBlank() || url.startsWith("data:")) return
        // 过滤追踪像素（显式声明宽或高 ≤ 1px）
        val w = img.attr("width").toIntOrNull() ?: -1
        val h = img.attr("height").toIntOrNull() ?: -1
        if (w in 0..1 || h in 0..1) return
        if (!seenImages.add(url)) return // 同图去重
        out.add(ParagraphInput("IMAGE", url))
    }
}
