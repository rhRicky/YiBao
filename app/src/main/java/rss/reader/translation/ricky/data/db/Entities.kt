package rss.reader.translation.ricky.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 订阅源。workingUa 记录上次抓取成功的 User-Agent（UA 回退链的记忆）。 */
@Entity(tableName = "feeds")
data class FeedEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val siteUrl: String? = null,
    val description: String? = null,
    val isBuiltin: Boolean = false,
    val sortOrder: Int = 0,
    val lastFetchedAt: Long = 0,
    val workingUa: String? = null
)

/** 文章。guid 在源内唯一，用于去重 upsert。 */
@Entity(
    tableName = "articles",
    indices = [Index(value = ["feedId", "guid"], unique = true), Index("feedId")]
)
data class ArticleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val feedId: Long,
    val guid: String,
    val title: String,
    val author: String? = null,
    val link: String,
    val summaryHtml: String? = null,
    val contentHtml: String? = null,
    val publishedAt: Long = 0,
    val fetchedAt: Long = 0,
    val isRead: Boolean = false,
    val fullTextFetched: Boolean = false,
    /** feed 级缩略图（media:thumbnail / enclosure 等）；正文无内联图时兜底展示。 */
    val imageUrl: String? = null
)

/**
 * 段落。v1.0 只存纯文本（originalText），不存段内 HTML——
 * 译文回填与段内链接对齐复杂度高，链接通过阅读页"阅读原文"按钮兜底。
 * type: PARAGRAPH / HEADING / LIST / QUOTE / CODE（CODE 不送翻译）。
 */
@Entity(tableName = "paragraphs", indices = [Index("articleId")])
data class ParagraphEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val articleId: Long,
    val idx: Int,
    val type: String,
    val originalText: String,
    val translatedText: String? = null,
    val translateFailed: Boolean = false
)

/** 译文缓存：同一段落二次翻译零成本。key = sha256(引擎|目标语言|原文)。 */
@Entity(tableName = "translation_cache")
data class TranslationCacheEntity(
    @PrimaryKey val cacheKey: String,
    val translated: String,
    val createdAt: Long
)

/** 用户自定义 AI 翻译服务配置（无预设模板，全部用户自填）。 */
@Entity(tableName = "ai_configs")
data class AiConfigEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** CHAT_COMPLETIONS / RESPONSES / MESSAGES */
    val protocol: String,
    val baseUrl: String,
    val apiKey: String,
    val model: String
)
