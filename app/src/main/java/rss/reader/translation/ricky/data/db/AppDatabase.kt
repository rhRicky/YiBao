package rss.reader.translation.ricky.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FeedEntity::class,
        ArticleEntity::class,
        ParagraphEntity::class,
        TranslationCacheEntity::class,
        AiConfigEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun feedDao(): FeedDao
    abstract fun articleDao(): ArticleDao
    abstract fun paragraphDao(): ParagraphDao
    abstract fun translationCacheDao(): TranslationCacheDao
    abstract fun aiConfigDao(): AiConfigDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "rss_translate.db"
                ).build().also { INSTANCE = it }
            }
    }
}
