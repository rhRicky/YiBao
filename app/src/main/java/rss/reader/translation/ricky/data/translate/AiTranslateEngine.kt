package rss.reader.translation.ricky.data.translate

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import rss.reader.translation.ricky.data.db.AiConfigEntity

/**
 * 自定义 AI 翻译引擎（唯一翻译引擎；无预设模板，baseUrl / key / 模型全部用户自填）。
 *
 * 支持三种协议：
 * - CHAT_COMPLETIONS：OpenAI 兼容 /chat/completions
 *   （DeepSeek、Kimi、智谱 GLM、通义兼容模式、OpenRouter、Ollama 等均适用）
 * - RESPONSES：OpenAI /responses
 * - MESSAGES：Anthropic /messages
 */
class AiTranslateEngine(
    private val config: AiConfigEntity,
    private val http: OkHttpClient
) : TranslateEngine {

    override val id = "ai:${config.id}"
    override val displayName = "AI · ${config.name}"

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    override suspend fun translateBatch(
        texts: List<String>,
        context: String?
    ): List<Result<String>> = withContext(Dispatchers.IO) {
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

    // ---------------- 三种协议 ----------------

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

        val PROTOCOL_LABELS = linkedMapOf(
            PROTOCOL_CHAT to "Chat Completions（OpenAI 兼容）",
            PROTOCOL_RESPONSES to "Responses（OpenAI）",
            PROTOCOL_MESSAGES to "Messages（Anthropic）"
        )

        fun joinUrl(baseUrl: String, path: String): String {
            val base = baseUrl.trim().trimEnd('/')
            require(base.isNotBlank()) { "Base URL 不能为空" }
            return base + path
        }
    }
}
