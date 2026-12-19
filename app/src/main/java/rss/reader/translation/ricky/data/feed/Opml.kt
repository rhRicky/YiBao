package rss.reader.translation.ricky.data.feed

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import rss.reader.translation.ricky.data.db.FeedEntity
import java.io.IOException

/** OPML 导入导出（订阅备份/迁移）。 */
object Opml {

    fun export(context: Context, uri: Uri, feeds: List<FeedEntity>): Boolean {
        return try {
            val sb = StringBuilder()
            sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            sb.append("<opml version=\"2.0\">\n<head><title>译报订阅导出</title></head>\n<body>\n")
            for (f in feeds) {
                sb.append("<outline text=\"").append(escapeXml(f.title))
                    .append("\" title=\"").append(escapeXml(f.title))
                    .append("\" type=\"rss\" xmlUrl=\"").append(escapeXml(f.url))
                    .append("\" htmlUrl=\"").append(escapeXml(f.siteUrl.orEmpty()))
                    .append("\"/>\n")
            }
            sb.append("</body>\n</opml>")
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(sb.toString().toByteArray(Charsets.UTF_8))
            } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    /** 导入 OPML：收集所有带 xmlUrl 的 outline（任意层级），逐个添加。返回成功数。 */
    suspend fun import(context: Context, uri: Uri, onAdd: suspend (String) -> Unit): Int =
        withContext(Dispatchers.IO) {
            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            } ?: throw IOException("无法读取文件")
            val doc = Jsoup.parse(text, "", Parser.xmlParser())
            val urls = doc.getAllElements().mapNotNull { el ->
                el.attr("xmlUrl").ifBlank { null }
            }.distinct()
            var added = 0
            for (url in urls) {
                runCatching { onAdd(url) }.onSuccess { added++ }
            }
            added
        }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
