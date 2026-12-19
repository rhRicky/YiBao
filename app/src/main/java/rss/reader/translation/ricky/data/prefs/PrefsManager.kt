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
 * - defaultEngineId：默认翻译引擎（"ai:<configId>"；空 = 未设置，回退第一个配置）
 */
class PrefsManager(private val context: Context) {

    val seedsImported: Flow<Boolean> =
        context.dataStore.data.map { it[KEY_SEEDS] ?: false }

    suspend fun setSeedsImported(value: Boolean) {
        context.dataStore.edit { it[KEY_SEEDS] = value }
    }

    val defaultEngineId: Flow<String> = context.dataStore.data.map { raw ->
        val v = raw[KEY_ENGINE].orEmpty()
        // 迁移：旧版默认值 "google" 已移除（Google 翻译整体下线），视为未设置，
        // 由 TranslationManager 回退到第一个 AI 配置。
        if (v == "google") "" else v
    }

    suspend fun setDefaultEngineId(value: String) {
        context.dataStore.edit { it[KEY_ENGINE] = value }
    }

    companion object {
        private val KEY_SEEDS = booleanPreferencesKey("seeds_imported")
        private val KEY_ENGINE = stringPreferencesKey("default_engine_id")
    }
}
