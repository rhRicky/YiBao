package rss.reader.translation.ricky.core

import android.content.Context
import okhttp3.OkHttpClient
import rss.reader.translation.ricky.data.db.AppDatabase
import rss.reader.translation.ricky.data.prefs.PrefsManager
import rss.reader.translation.ricky.data.repo.FeedRepository
import rss.reader.translation.ricky.data.translate.TranslationManager
import java.util.concurrent.TimeUnit

/**
 * 轻量手动 DI（v1.0 不引入 Hilt，减小构建复杂度）。
 * 在 Application.onCreate 中初始化，ViewModel 直接引用。
 */
object ServiceLocator {

    lateinit var appContext: Context
        private set
    lateinit var db: AppDatabase
        private set
    lateinit var prefs: PrefsManager
        private set
    lateinit var http: OkHttpClient
        private set
    lateinit var feedRepo: FeedRepository
        private set
    lateinit var translationManager: TranslationManager
        private set

    fun init(context: Context) {
        if (::db.isInitialized) return
        appContext = context.applicationContext
        db = AppDatabase.getInstance(appContext)
        prefs = PrefsManager(appContext)
        http = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
        feedRepo = FeedRepository(db, http)
        translationManager = TranslationManager(db, http)
    }
}
