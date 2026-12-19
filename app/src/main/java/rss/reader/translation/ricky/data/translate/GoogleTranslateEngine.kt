package rss.reader.translation.ricky.data.translate

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import rss.reader.translation.ricky.data.feed.UaProfiles
import java.io.IOException
import java.net.URLEncoder

/**
 * Google 翻译（网页版接口，无需 API key）。
 *
 * 注意：非官方接口，随时可能失效或限流，v1.0 定位为"零配置尝鲜"引擎。
 * 逐段请求以保证段落对齐（并发上限 4），单段失败自动重试一次。
 */
class GoogleTranslateEngine(private val http: OkHttpClient) : TranslateEngine {

    override val id = "google"
    override val displayName = "Google 翻译（网页接口）"

    private val semaphore = Semaphore(4)

    override suspend fun translateBatch(
        texts: List<String>,
        context: String?
    ): List<Result<String>> = coroutineScope {
        texts.map { text -> async { translateOne(text) } }.map { it.await() }
    }

    private suspend fun translateOne(text: String): Result<String> {
        if (text.isBlank()) return Result.failure(IOException("空段落"))
        if (text.length > 4800) {
            return Result.failure(IOException("段落过长（超过 4800 字符），已跳过"))
        }
        return semaphore.withPermit {
            var lastError: Exception? = null
            repeat(2) { attempt ->
                try {
                    return@withPermit Result.success(request(text))
                } catch (e: Exception) {
                    lastError = e
                    if (attempt == 0) delay(600)
                }
            }
            Result.failure(lastError ?: IOException("翻译失败"))
        }
    }

    private fun request(text: String): String {
        val q = URLEncoder.encode(text, "UTF-8")
        val url = "https://translate.googleapis.com/translate_a/single" +
            "?client=gtx&sl=auto&tl=zh-CN&dt=t&q=$q"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UaProfiles.BROWSER)
            .build()
        http.newCall(request).execute().use { resp ->
            val body = resp.body?.string() ?: throw IOException("空响应")
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return parse(body)
        }
    }

    /** 响应结构：[[["译文","原文",…],["译文2","原文2",…]], …]，拼接所有片段的第 0 列。 */
    private fun parse(body: String): String {
        val outer = JSONArray(body)
        val segments = outer.optJSONArray(0) ?: throw IOException("响应格式异常")
        val sb = StringBuilder()
        for (i in 0 until segments.length()) {
            val seg = segments.optJSONArray(i) ?: continue
            if (seg.length() > 0) sb.append(seg.optString(0))
        }
        val result = sb.toString().trim()
        if (result.isEmpty()) throw IOException("空译文")
        return result
    }
}
