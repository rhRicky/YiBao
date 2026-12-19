package rss.reader.translation.ricky.data.translate

import android.util.Log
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
 * 注意：非官方接口、无 SLA，可能限流（HTTP 429）或随时失效。
 * 需要稳定时请在「设置 → AI 服务配置」添加"Google 官方接口（Cloud Translation v2）"。
 *
 * 健壮性设计（v1.0.1）：
 * - 双主机回退：translate.googleapis.com → translate.google.com
 * - 并发限制 3（网页接口对突发并发敏感，代理/机房出口 IP 更易被限流）
 * - 失败重试一次，退避 1.5s
 * - 所有错误携带 HTTP 状态码与响应片段，便于定位真实原因
 */
class GoogleTranslateEngine(private val http: OkHttpClient) : TranslateEngine {

    override val id = "google"
    override val displayName = "Google 翻译（网页接口）"

    private val semaphore = Semaphore(3)

    private fun requestWithHostFallback(text: String): String {
        var lastError: Exception = IOException("请求失败")
        for (host in HOSTS) {
            try {
                return request(host, text)
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError
    }

    private fun request(host: String, text: String): String {
        val q = URLEncoder.encode(text, "UTF-8")
        val url = "$host?client=gtx&sl=auto&tl=zh-CN&dt=t&q=$q"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UaProfiles.BROWSER)
            .build()
        http.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                // 429 = 网页接口限流；403 = 可能被区域策略拦截
                throw IOException("HTTP ${resp.code}" + if (body.isNotBlank()) "：${body.take(160)}" else "")
            }
            return parse(body)
        }
    }

    /** 响应结构：[[["译文","原文",…],["译文2","原文2",…]], …]，拼接所有片段的第 0 列。 */
    private fun parse(body: String): String {
        val outer = try {
            JSONArray(body)
        } catch (_: Exception) {
            throw IOException("响应不是 JSON：${body.take(120)}")
        }
        val segments = outer.optJSONArray(0)
            ?: throw IOException("响应缺少译文数据（可能被限流）：${body.take(120)}")
        val sb = StringBuilder()
        for (i in 0 until segments.length()) {
            val seg = segments.optJSONArray(i) ?: continue
            if (seg.length() > 0) sb.append(seg.optString(0))
        }
        val result = sb.toString().trim()
        if (result.isEmpty()) throw IOException("译文为空：${body.take(120)}")
        return result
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
                    return@withPermit Result.success(requestWithHostFallback(text))
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "Google 网页接口第 ${attempt + 1} 次翻译失败", e)
                    if (attempt == 0) delay(1500)
                }
            }
            Result.failure(lastError ?: IOException("翻译失败"))
        }
    }

    override suspend fun translateBatch(
        texts: List<String>,
        context: String?
    ): List<Result<String>> = coroutineScope {
        texts.map { text -> async { translateOne(text) } }.map { it.await() }
    }

    private companion object {
        const val TAG = "GoogleTranslate"
        val HOSTS = listOf(
            "https://translate.googleapis.com/translate_a/single",
            "https://translate.google.com/translate_a/single"
        )
    }
}
