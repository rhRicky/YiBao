package rss.reader.translation.ricky.data.translate

/**
 * 翻译引擎抽象。translateBatch 必须返回与输入 texts 等长、同顺序的结果列表。
 * 目标语言 v1.0 固定简体中文（见 TranslationPrompts.TARGET_LANGUAGE）。
 */
interface TranslateEngine {
    /** 唯一标识："google" 或 "ai:<configId>"（同时用作缓存键的一部分）。 */
    val id: String
    val displayName: String
    suspend fun translateBatch(texts: List<String>, context: String?): List<Result<String>>
}
