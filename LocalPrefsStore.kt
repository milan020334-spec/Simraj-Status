package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.dataStore by preferencesDataStore(name = "gharfalo_prefs")

class LocalPrefsStore(private val context: Context) {
    companion object {
        private val KEY_CUSTOM_EXTRA_TITLES = stringPreferencesKey("custom_extra_titles_v1")
    }

    val customExtraTitlesFlow: Flow<List<String>> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_CUSTOM_EXTRA_TITLES] ?: return@map emptyList()
        runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.length >= 2) add(v)
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun addCustomExtraTitle(title: String) {
        val clean = title.trim()
        if (clean.length < 2) return
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_CUSTOM_EXTRA_TITLES]?.let { raw ->
                runCatching {
                    val arr = JSONArray(raw)
                    List(arr.length()) { i -> arr.optString(i, "").trim() }
                        .filter { it.length >= 2 }
                }.getOrDefault(emptyList())
            } ?: emptyList()

            if (!current.contains(clean)) {
                val updated = JSONArray(current + clean)
                prefs[KEY_CUSTOM_EXTRA_TITLES] = updated.toString()
            }
        }
    }
}
