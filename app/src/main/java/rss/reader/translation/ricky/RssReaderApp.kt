package rss.reader.translation.ricky

import android.app.Application
import rss.reader.translation.ricky.core.ServiceLocator

class RssReaderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
    }
}
