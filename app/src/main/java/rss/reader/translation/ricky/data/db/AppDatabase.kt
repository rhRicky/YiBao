package rss.reader.translation.ricky.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FeedEntity::class,
        ArticleEntity::class,
        ParagraphEntity::class,
        TranslationCacheEntity::class,
        AiConfigEntity::class
    ],
    version = 2,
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
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }

        /** v2：articles 增加 imageUrl（feed 级缩略图），保留全部已有数据。 */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE articles ADD COLUMN imageUrl TEXT")
            }
        }
    }
}
