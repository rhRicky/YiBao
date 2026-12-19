package rss.reader.translation.ricky.data.feed

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

object UaProfiles {
    /**
     * 中性 UA。2026-12-18 实测：卫报 feed 对浏览器 UA 返回 403（机房/VPN 出口 +
     * 浏览器 UA 触发 bot 检测），对 curl 系 UA 稳定 200；BBC/RFA 两者皆可。
     */
    const val NEUTRAL = "curl/8.5.0"

    /** 浏览器 UA：作为回退，覆盖只放行浏览器流量的站点。 */
    const val BROWSER =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
}

/**
 * 带 UA 回退链的抓取器。
 *
 * 候选顺序：该源上次成功的 UA → 中性 UA → 浏览器 UA。
 * 任何失败（HTTP 错误或网络异常）都记录并尝试下一个候选；全部失败抛出最后一个错误。
 * 成功时返回实际使用的 UA，调用方应持久化（feeds.workingUa）以便下次直连。
 */
class SiteFetcher(private val http: OkHttpClient) {

    data class Result(val body: String, val usedUa: String)

    suspend fun fetch(url: String, accept: String, preferredUa: String? = null): Result =
        withContext(Dispatchers.IO) {
            val candidates = buildList {
                if (!preferredUa.isNullOrBlank()) add(preferredUa)
                add(UaProfiles.NEUTRAL)
                add(UaProfiles.BROWSER)
            }.distinct()

            var lastError: Exception = IOException("请求失败：$url")
            for (ua in candidates) {
                try {
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", ua)
                        .header("Accept", accept)
                        .header("Accept-Language", "en-US,en;q=0.9,zh-CN;q=0.8")
                        .build()
                    http.newCall(request).execute().use { resp ->
                        val body = resp.body?.string()
                        if (resp.isSuccessful && !body.isNullOrBlank()) {
                            return@withContext Result(body, ua)
                        }
                        lastError = IOException("HTTP ${resp.code}")
                    }
                } catch (e: Exception) {
                    lastError = e
                }
            }
            throw lastError
        }

    companion object {
        const val ACCEPT_FEED =
            "application/rss+xml, application/atom+xml, application/xml, text/xml, */*;q=0.8"
        const val ACCEPT_HTML =
            "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
    }
}
