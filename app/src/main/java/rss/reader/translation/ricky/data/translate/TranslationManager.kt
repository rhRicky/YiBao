package rss.reader.translation.ricky.data.translate

import okhttp3.OkHttpClient
import rss.reader.translation.ricky.data.db.AppDatabase
import rss.reader.translation.ricky.data.db.ParagraphEntity
import rss.reader.translation.ricky.data.db.TranslationCacheEntity
import rss.reader.translation.ricky.util.Sha

data class TranslateSummary(
    val succeeded: Int,
    val failed: Int,
    val message: String
)

/**
 * 翻译调度：缓存优先 → 按字符预算分批 → 上下文传递 → 逐段回写 Room。
 * UI 通过观察 paragraphs Flow 自动获得逐段上屏效果（无需额外流式通道）。
 */
class TranslationManager(private val db: AppDatabase, private val http: OkHttpClient) {

    private val paragraphDao = db.paragraphDao()
    private val cacheDao = db.translationCacheDao()
    private val aiConfigDao = db.aiConfigDao()

    /**
     * 解析引擎。engineId 为空（未设置默认）时回退到第一个 AI 配置，
     * 保证"添加配置即可翻译"，无需先去设置里显式选默认。
     */
    suspend fun resolveEngine(engineId: String): TranslateEngine? {
        val target = engineId.ifBlank {
            val first = aiConfigDao.getAll().firstOrNull() ?: return null
            "ai:${first.id}"
        }
        val configId = target.removePrefix("ai:").toLongOrNull() ?: return null
        val config = aiConfigDao.getById(configId) ?: return null
        return AiTranslateEngine(config, http)
    }

    suspend fun pendingFor(articleId: Long): List<ParagraphEntity> =
        paragraphDao.getPending(articleId)

    suspend fun translateParagraphs(
        engine: TranslateEngine,
        paragraphs: List<ParagraphEntity>
    ): TranslateSummary {
        if (paragraphs.isEmpty()) return TranslateSummary(0, 0, "没有待翻译的段落")
        var ok = 0
        var failed = 0
        var context: String? = null

        for (batch in chunkByCharBudget(paragraphs, 4500) { it.originalText }) {
            // 1) 缓存命中直接回写
            val pending = mutableListOf<ParagraphEntity>()
            for (p in batch) {
                val cached = cacheDao.get(cacheKey(engine.id, p.originalText))
                if (cached != null) {
                    paragraphDao.setTranslated(p.id, cached)
                    ok++
                } else {
                    pending.add(p)
                }
            }
            context = batch.takeLast(2).joinToString("\n") { it.originalText }
            if (pending.isEmpty()) continue

            // 2) 引擎翻译（整批一次请求，携带上一批尾部作为语境）
            val results = engine.translateBatch(pending.map { it.originalText }, context)
            val cacheWrites = mutableListOf<TranslationCacheEntity>()
            results.forEachIndexed { i, result ->
                val p = pending[i]
                result.onSuccess { text ->
                    paragraphDao.setTranslated(p.id, text)
                    cacheWrites.add(
                        TranslationCacheEntity(
                            cacheKey(engine.id, p.originalText),
                            text,
                            System.currentTimeMillis()
                        )
                    )
                    ok++
                }.onFailure {
                    paragraphDao.markFailed(p.id)
                    failed++
                }
            }
            if (cacheWrites.isNotEmpty()) cacheDao.putAll(cacheWrites)
        }
        return TranslateSummary(ok, failed, "翻译完成：成功 $ok 段，失败 $failed 段")
    }

    /** 单段翻译（阅读页点击未翻译段落）。 */
    suspend fun translateSingle(engine: TranslateEngine, paragraph: ParagraphEntity): Result<String> {
        val key = cacheKey(engine.id, paragraph.originalText)
        cacheDao.get(key)?.let {
            paragraphDao.setTranslated(paragraph.id, it)
            return Result.success(it)
        }
        return engine.translateBatch(listOf(paragraph.originalText), null).first().also { r ->
            r.onSuccess { text ->
                paragraphDao.setTranslated(paragraph.id, text)
                cacheDao.putAll(
                    listOf(TranslationCacheEntity(key, text, System.currentTimeMillis()))
                )
            }.onFailure { paragraphDao.markFailed(paragraph.id) }
        }
    }

    private fun cacheKey(engineId: String, text: String): String =
        Sha.hex256(engineId, "zh-CN", text)

    /** 按字符预算分组：每组总字符数 ≤ budget（超长单段自成一组）。 */
    private fun <T> chunkByCharBudget(
        items: List<T>,
        budget: Int,
        textOf: (T) -> String
    ): List<List<T>> {
        val result = mutableListOf<MutableList<T>>()
        var current = mutableListOf<T>()
        var chars = 0
        for (item in items) {
            val len = textOf(item).length
            if (chars + len > budget && current.isNotEmpty()) {
                result.add(current)
                current = mutableListOf()
                chars = 0
            }
            current.add(item)
            chars += len
        }
        if (current.isNotEmpty()) result.add(current)
        return result
    }
}
