package rss.reader.translation.ricky.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/**
 * 偏好设置。v1.0 目标语言固定中文，故不存语言项，只存：
 * - seedsImported：内置订阅源是否已播种（只播种一次，删除后不恢复）
 * - defaultEngineId：默认翻译引擎（"google" 或 "ai:<configId>"）
 */
class PrefsManager(private val context: Context) {

    val seedsImported: Flow<Boolean> =
        context.dataStore.data.map { it[KEY_SEEDS] ?: false }

    suspend fun setSeedsImported(value: Boolean) {
        context.dataStore.edit { it[KEY_SEEDS] = value }
    }

    val defaultEngineId: Flow<String> =
        context.dataStore.data.map { it[KEY_ENGINE] ?: ENGINE_GOOGLE }

    suspend fun setDefaultEngineId(value: String) {
        context.dataStore.edit { it[KEY_ENGINE] = value }
    }

    companion object {
        const val ENGINE_GOOGLE = "google"
        private val KEY_SEEDS = booleanPreferencesKey("seeds_imported")
        private val KEY_ENGINE = stringPreferencesKey("default_engine_id")
    }
}
