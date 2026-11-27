package com.sureapp.android.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Local JSON-backed persistence for categories, app settings, active session, and session history.
 */
class SureRepository internal constructor(
    private val prefs: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    private val lock = Any()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _categories = MutableStateFlow(loadCategories())
    val categories: StateFlow<List<PurposeCategory>> = _categories.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<SessionRecord>> = _history.asStateFlow()

    fun upsertCategory(category: PurposeCategory) {
        synchronized(lock) {
            val current = _categories.value.toMutableList()
            val idx = current.indexOfFirst { it.id == category.id }
            if (idx >= 0) {
                current[idx] = category
            } else {
                current.add(category)
            }
            saveCategoriesLocked(current)
        }
    }

    fun deleteCategory(categoryId: String) {
        synchronized(lock) {
            val current = _categories.value.filterNot { it.id == categoryId }
            if (current.isNotEmpty()) {
                saveCategoriesLocked(current)
            }
        }
    }

    fun resetDefaultCategories() {
        synchronized(lock) {
            saveCategoriesLocked(DefaultCategories.defaults())
            prefs.edit().putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION).apply()
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        synchronized(lock) {
            val updated = transform(_settings.value)
            _settings.value = updated
            prefs.edit().putString(KEY_SETTINGS, json.encodeToString(updated)).apply()
        }
    }

    fun resetDefaultSettings() {
        updateSettings { AppSettings() }
    }

    fun setPausedUntil(epochMs: Long, nowEpochMs: Long = System.currentTimeMillis()) {
        val clamped = if (epochMs <= 0L) {
            0L
        } else {
            epochMs.coerceIn(nowEpochMs, nowEpochMs + MAX_PAUSE_MILLIS)
        }
        updateSettings { it.copy(pausedUntilEpochMs = clamped) }
    }

    fun pauseForMinutes(minutes: Int, nowEpochMs: Long = System.currentTimeMillis()) {
        val clampedMinutes = minutes.coerceIn(1, MAX_PAUSE_MINUTES)
        setPausedUntil(nowEpochMs + clampedMinutes * 60_000L, nowEpochMs)
    }

    fun clearPause() {
        updateSettings { it.copy(pausedUntilEpochMs = 0L) }
    }

    fun saveActiveSession(session: ActiveSession?) {
        synchronized(lock) {
            if (session == null) {
                prefs.edit().remove(KEY_ACTIVE_SESSION).apply()
            } else {
                prefs.edit().putString(KEY_ACTIVE_SESSION, json.encodeToString(session)).apply()
            }
        }
    }

    fun loadActiveSession(): ActiveSession? {
        val raw = prefs.getString(KEY_ACTIVE_SESSION, null) ?: return null
        return runCatching { json.decodeFromString<ActiveSession>(raw) }.getOrNull()
    }

    fun addHistoryRecord(record: SessionRecord) {
        synchronized(lock) {
            val updated = (listOf(record) + _history.value).take(MAX_HISTORY_RECORDS)
            _history.value = updated
            prefs.edit().putString(KEY_HISTORY, json.encodeToString(updated)).apply()
        }
    }

    fun clearHistory() {
        synchronized(lock) {
            _history.value = emptyList()
            prefs.edit().remove(KEY_HISTORY).apply()
        }
    }

    private fun saveCategoriesLocked(list: List<PurposeCategory>) {
        _categories.value = list
        prefs.edit().putString(KEY_CATEGORIES, json.encodeToString(list)).apply()
    }

    private fun loadCategories(): List<PurposeCategory> {
        val storedVersion = prefs.getInt(KEY_DEFAULTS_VERSION, 1)
        val raw = prefs.getString(KEY_CATEGORIES, null)
        if (raw == null) {
            if (storedVersion < CURRENT_DEFAULTS_VERSION) {
                prefs.edit().putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION).apply()
            }
            return DefaultCategories.defaults()
        }

        val parsed = runCatching {
            json.decodeFromString<List<PurposeCategory>>(raw)
        }.getOrNull()

        if (parsed.isNullOrEmpty()) {
            if (storedVersion < CURRENT_DEFAULTS_VERSION) {
                prefs.edit().putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION).apply()
            }
            return DefaultCategories.defaults()
        }

        if (storedVersion < CURRENT_DEFAULTS_VERSION) {
            val parsedIds = parsed.map { it.id }.toSet()
            return if (parsedIds == V1_DEFAULT_IDS) {
                val migrated = DefaultCategories.defaults()
                prefs.edit()
                    .putString(KEY_CATEGORIES, json.encodeToString(migrated))
                    .putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION)
                    .apply()
                migrated
            } else {
                prefs.edit().putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION).apply()
                parsed
            }
        }

        return parsed
    }

    private fun loadSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching { json.decodeFromString<AppSettings>(raw) }
            .getOrElse { AppSettings() }
    }

    private fun loadHistory(): List<SessionRecord> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<SessionRecord>>(raw) }
            .getOrElse { emptyList() }
    }

    companion object {
        private const val PREFS_NAME = "sure_app_prefs"
        private const val KEY_CATEGORIES = "categories_json"
        private const val KEY_DEFAULTS_VERSION = "defaults_version"
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_HISTORY = "history_json"
        private const val KEY_ACTIVE_SESSION = "active_session_json"
        const val CURRENT_DEFAULTS_VERSION = 2
        private val V1_DEFAULT_IDS = setOf(
            "quick_check",
            "messaging",
            "study_work",
            "youtube",
            "scrolling",
            "time_pass",
            "custom",
        )
        const val MAX_HISTORY_RECORDS = 500
        const val MAX_PAUSE_MINUTES = 60
        private const val MAX_PAUSE_MILLIS = MAX_PAUSE_MINUTES * 60_000L

        @Volatile
        private var instance: SureRepository? = null

        fun getInstance(context: Context): SureRepository {
            return instance ?: synchronized(this) {
                instance ?: SureRepository(context).also { instance = it }
            }
        }
    }
}
