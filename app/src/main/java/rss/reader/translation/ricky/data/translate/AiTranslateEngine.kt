package rss.reader.translation.ricky.data.translate

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import rss.reader.translation.ricky.data.db.AiConfigEntity
import java.net.URLEncoder

/**
 * 自定义 AI 翻译引擎（无预设模板，baseUrl / key / 模型全部用户自填）。
 *
 * 支持四种协议：
 * - CHAT_COMPLETIONS：OpenAI 兼容 /chat/completions
 *   （DeepSeek、Kimi、智谱 GLM、通义兼容模式、OpenRouter、Ollama 等均适用）
 * - RESPONSES：OpenAI /responses
 * - MESSAGES：Anthropic /messages
 * - GOOGLE_V2：Google Cloud Translation v2 官方接口
 *   （需用户自备 Google API Key；不受网页接口限流影响，逐段请求保证对齐）
 */
class AiTranslateEngine(
    private val config: AiConfigEntity,
    private val http: OkHttpClient
) : TranslateEngine {

    override val id = "ai:${config.id}"
    override val displayName = "AI · ${config.name}"

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val googleV2Semaphore = Semaphore(3)

    override suspend fun translateBatch(
        texts: List<String>,
        context: String?
    ): List<Result<String>> = withContext(Dispatchers.IO) {
        // Google 官方接口：逐段请求，不走提示词/JSON 数组流程
        if (config.protocol == PROTOCOL_GOOGLE_V2) {
            return@withContext coroutineScope {
                texts.map { text ->
                    async {
                        when {
                            text.isBlank() -> Result.failure<String>(Exception("空段落"))
                            text.length > 4800 ->
                                Result.failure<String>(Exception("段落过长，已跳过"))
                            else -> googleV2Semaphore.withPermit {
                                runCatching { googleV2One(text) }
                            }
                        }
                    }
                }.map { it.await() }
            }
        }

        val userPrompt = TranslationPrompts.user(context, texts)
        val content = try {
            when (config.protocol) {
                PROTOCOL_CHAT -> chatCompletions(userPrompt)
                PROTOCOL_RESPONSES -> responses(userPrompt)
                PROTOCOL_MESSAGES -> messages(userPrompt)
                else -> throw IllegalStateException("未知协议：${config.protocol}")
            }
        } catch (e: Exception) {
            return@withContext texts.map { Result.failure<String>(e) }
        }
        val parsed = TranslationPrompts.extractStringArray(content)
            ?: return@withContext texts.map {
                Result.failure<String>(Exception("无法从模型输出中解析 JSON 数组"))
            }
        if (parsed.size != texts.size) {
            return@withContext texts.map {
                Result.failure<String>(
                    Exception("译文数量（${parsed.size}）与段落数（${texts.size}）不符")
                )
            }
        }
        parsed.map { Result.success(it) }
    }

    // ---------------- Google Cloud Translation v2 ----------------

    /**
     * 官方接口：POST https://translation.googleapis.com/language/translate/v2?key=...
     * 请求体 {"q": "...", "target": "zh-CN", "format": "text"}（单段，保证对齐）。
     */
    private fun googleV2One(text: String): String {
        val body = JSONObject()
            .put("q", text)
            .put("target", "zh-CN")
            .put("format", "text")
        val url = "https://translation.googleapis.com/language/translate/v2" +
            "?key=" + URLEncoder.encode(config.apiKey, "UTF-8")
        val request = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        http.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw Exception("HTTP ${resp.code}：${raw.take(200)}")
            }
            return try {
                JSONObject(raw)
                    .getJSONObject("data")
                    .getJSONArray("translations")
                    .getJSONObject(0)
                    .getString("translatedText")
            } catch (e: Exception) {
                throw Exception("响应解析失败：${raw.take(160)}")
            }
        }
    }

    // ---------------- 三种 AI 协议 ----------------

    private fun chatCompletions(userPrompt: String): String {
        val body = JSONObject()
            .put("model", config.model)
            .put("temperature", 0.3)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", TranslationPrompts.system()))
                    .put(JSONObject().put("role", "user").put("content", userPrompt))
            )
        val request = Request.Builder()
            .url(joinUrl(config.baseUrl, "/chat/completions"))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer ${config.apiKey}")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        val resp = JSONObject(execute(request))
        val choices = resp.getJSONArray("choices")
        return choices.getJSONObject(0).getJSONObject("message").getString("content")
    }

    private fun responses(userPrompt: String): String {
        val body = JSONObject()
            .put("model", config.model)
            .put("instructions", TranslationPrompts.system())
            .put("input", userPrompt)
        val request = Request.Builder()
            .url(joinUrl(config.baseUrl, "/responses"))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer ${config.apiKey}")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        val resp = JSONObject(execute(request))
        // output: [ { "type":"message", "content":[ {"type":"output_text","text":"…"} ] } ]
        val output = resp.optJSONArray("output") ?: throw Exception("响应缺少 output 字段")
        for (i in 0 until output.length()) {
            val item = output.optJSONObject(i) ?: continue
            val contentArr = item.optJSONArray("content") ?: continue
            for (j in 0 until contentArr.length()) {
                val block = contentArr.optJSONObject(j) ?: continue
                val text = block.optString("text")
                if (text.isNotBlank()) return text
            }
        }
        throw Exception("无法从响应中提取文本")
    }

    private fun messages(userPrompt: String): String {
        val body = JSONObject()
            .put("model", config.model)
            .put("max_tokens", 8192)
            .put("system", TranslationPrompts.system())
            .put(
                "messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", userPrompt))
            )
        val request = Request.Builder()
            .url(joinUrl(config.baseUrl, "/messages"))
            .header("Content-Type", "application/json")
            .header("x-api-key", config.apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        val resp = JSONObject(execute(request))
        val contentArr = resp.optJSONArray("content") ?: throw Exception("响应缺少 content 字段")
        for (i in 0 until contentArr.length()) {
            val block = contentArr.optJSONObject(i) ?: continue
            val text = block.optString("text")
            if (text.isNotBlank()) return text
        }
        throw Exception("无法从响应中提取文本")
    }

    private fun execute(request: Request): String {
        http.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw Exception("HTTP ${resp.code}：${body.take(300)}")
            }
            return body
        }
    }

    companion object {
        const val PROTOCOL_CHAT = "CHAT_COMPLETIONS"
        const val PROTOCOL_RESPONSES = "RESPONSES"
        const val PROTOCOL_MESSAGES = "MESSAGES"
        const val PROTOCOL_GOOGLE_V2 = "GOOGLE_V2"

        val PROTOCOL_LABELS = linkedMapOf(
            PROTOCOL_CHAT to "Chat Completions（OpenAI 兼容）",
            PROTOCOL_RESPONSES to "Responses（OpenAI）",
            PROTOCOL_MESSAGES to "Messages（Anthropic）",
            PROTOCOL_GOOGLE_V2 to "Google 官方接口（Cloud Translation v2）"
        )

        fun joinUrl(baseUrl: String, path: String): String {
            val base = baseUrl.trim().trimEnd('/')
            require(base.isNotBlank()) { "Base URL 不能为空" }
            return base + path
        }
    }
}
