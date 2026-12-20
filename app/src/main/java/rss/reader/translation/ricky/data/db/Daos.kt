package rss.reader.translation.ricky.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class FeedWithUnread(
    @Embedded val feed: FeedEntity,
    val unread: Int
)

@Dao
interface FeedDao {
    @Query(
        "SELECT f.*, (SELECT COUNT(*) FROM articles a WHERE a.feedId = f.id AND a.isRead = 0) AS unread " +
            "FROM feeds f ORDER BY f.sortOrder ASC, f.id ASC"
    )
    fun observeWithUnread(): Flow<List<FeedWithUnread>>

    @Query("SELECT * FROM feeds ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<FeedEntity>

    @Query("SELECT * FROM feeds WHERE id = :id")
    suspend fun getById(id: Long): FeedEntity?

    @Query("SELECT * FROM feeds WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): FeedEntity?

    @Insert
    suspend fun insert(feed: FeedEntity): Long

    @Update
    suspend fun update(feed: FeedEntity)

    @Delete
    suspend fun delete(feed: FeedEntity)
}

@Dao
interface ArticleDao {
    @Query("SELECT * FROM articles WHERE feedId = :feedId ORDER BY publishedAt DESC, id DESC LIMIT 500")
    fun observeByFeed(feedId: Long): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles ORDER BY publishedAt DESC, id DESC LIMIT 500")
    fun observeAll(): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE id = :id")
    fun observeById(id: Long): Flow<ArticleEntity?>

    @Query("SELECT * FROM articles WHERE id = :id")
    suspend fun getById(id: Long): ArticleEntity?

    @Query("SELECT * FROM articles WHERE feedId = :feedId AND guid = :guid LIMIT 1")
    suspend fun findByGuid(feedId: Long, guid: String): ArticleEntity?

    @Insert
    suspend fun insert(article: ArticleEntity): Long

    @Update
    suspend fun update(article: ArticleEntity)

    @Query("UPDATE articles SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("UPDATE articles SET fullTextFetched = 1 WHERE id = :id")
    suspend fun markFullTextFetched(id: Long)

    @Query("DELETE FROM articles WHERE feedId = :feedId")
    suspend fun deleteByFeed(feedId: Long)

    @Query("SELECT COUNT(*) FROM articles WHERE isRead = 0")
    fun observeTotalUnread(): Flow<Int>

    @Query("SELECT COUNT(*) FROM articles")
    fun observeTotalCount(): Flow<Int>

    /** 清理全部文章，返回删除条数（段落需先行清空，见 ParagraphDao.clearAll）。 */
    @Query("DELETE FROM articles")
    suspend fun clearAll(): Int
}

@Dao
interface ParagraphDao {
    @Query("SELECT * FROM paragraphs WHERE articleId = :articleId ORDER BY idx ASC")
    fun observeByArticle(articleId: Long): Flow<List<ParagraphEntity>>

    @Query(
        "SELECT * FROM paragraphs WHERE articleId = :articleId AND translatedText IS NULL " +
            "AND translateFailed = 0 AND type != 'CODE' AND type != 'IMAGE' ORDER BY idx ASC"
    )
    suspend fun getPending(articleId: Long): List<ParagraphEntity>

    @Query("SELECT * FROM paragraphs WHERE id = :id")
    suspend fun getById(id: Long): ParagraphEntity?

    @Query("SELECT COUNT(*) FROM paragraphs WHERE articleId = :articleId")
    suspend fun countFor(articleId: Long): Int

    @Insert
    suspend fun insertAll(items: List<ParagraphEntity>)

    @Query("UPDATE paragraphs SET translatedText = :text, translateFailed = 0 WHERE id = :id")
    suspend fun setTranslated(id: Long, text: String)

    /** 收回单段译文（仅清段落上的译文；translation_cache 保留，再翻不重复请求）。 */
    @Query("UPDATE paragraphs SET translatedText = NULL WHERE id = :id")
    suspend fun clearTranslated(id: Long)

    /** 收回整篇译文，返回收回段数（缓存同样保留）。 */
    @Query(
        "UPDATE paragraphs SET translatedText = NULL " +
            "WHERE articleId = :articleId AND translatedText IS NOT NULL"
    )
    suspend fun clearAllForArticle(articleId: Long): Int

    @Query("UPDATE paragraphs SET translateFailed = 1 WHERE id = :id")
    suspend fun markFailed(id: Long)

    @Query("DELETE FROM paragraphs WHERE articleId = :articleId")
    suspend fun deleteByArticle(articleId: Long)

    /** 清空全部段落（配合文章清理；translation_cache 译文缓存表不动）。 */
    @Query("DELETE FROM paragraphs")
    suspend fun clearAll()
}

@Dao
interface TranslationCacheDao {
    @Query("SELECT translated FROM translation_cache WHERE cacheKey = :key")
    suspend fun get(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAll(items: List<TranslationCacheEntity>)

    @Query("SELECT COUNT(*) FROM translation_cache")
    fun observeCount(): Flow<Int>

    /** 清空全部译文缓存（配合"清理所有文章"）。 */
    @Query("DELETE FROM translation_cache")
    suspend fun clearAll()
}

@Dao
interface AiConfigDao {
    @Query("SELECT * FROM ai_configs ORDER BY id ASC")
    fun observeAll(): Flow<List<AiConfigEntity>>

    @Query("SELECT * FROM ai_configs ORDER BY id ASC")
    suspend fun getAll(): List<AiConfigEntity>

    @Query("SELECT * FROM ai_configs WHERE id = :id")
    suspend fun getById(id: Long): AiConfigEntity?

    @Insert
    suspend fun insert(config: AiConfigEntity): Long

    @Update
    suspend fun update(config: AiConfigEntity)

    @Delete
    suspend fun delete(config: AiConfigEntity)
}
