package com.sureapp.android.data

import android.content.SharedPreferences
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SureRepositoryTest {

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            data[key] as? MutableSet<String> ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = values
            }
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = null
            }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearAll) data.clear()
                for ((k, v) in pending) {
                    if (v == null) data.remove(k) else data[k] = v
                }
            }
        }
    }

    @Test
    fun `corrupted JSON falls back cleanly to defaults`() {
        val prefs = InMemorySharedPreferences()
        prefs.edit()
            .putString("categories_json", "{not valid json")
            .putString("settings_json", "[corrupt")
            .putString("history_json", "bad")
            .apply()

        val repo = SureRepository(prefs)
        assertEquals(DefaultCategories.defaults().size, repo.categories.value.size)
        assertEquals(AppSettings(), repo.settings.value)
        assertTrue(repo.history.value.isEmpty())
    }

    @Test
    fun `upsertCategory and deleteCategory guard against removing last category`() {
        val prefs = InMemorySharedPreferences()
        val repo = SureRepository(prefs)

        val newCat = PurposeCategory(
            id = "reading",
            name = "Reading",
            emoji = "📖",
            defaultMinutes = 15,
            presetMinutes = listOf(10, 15, 30),
        )
        repo.upsertCategory(newCat)
        assertTrue(repo.categories.value.any { it.id == "reading" })

        repo.upsertCategory(newCat.copy(defaultMinutes = 25))
        assertEquals(25, repo.categories.value.first { it.id == "reading" }.defaultMinutes)

        // Attempt to delete every category -> last remaining one must stay
        repo.categories.value.map { it.id }.forEach { repo.deleteCategory(it) }
        assertEquals(1, repo.categories.value.size)

        repo.resetDefaultCategories()
        assertEquals(DefaultCategories.defaults().size, repo.categories.value.size)
    }

    @Test
    fun `history is capped at 500 newest entries and persists across reload`() {
        val prefs = InMemorySharedPreferences()
        val repo = SureRepository(prefs)

        repeat(520) { i ->
            repo.addHistoryRecord(
                SessionRecord(
                    id = "rec-$i",
                    startedAtEpochMs = i.toLong(),
                    endedAtEpochMs = i.toLong() + 10,
                    categoryName = "Quick Check",
                    emoji = "⚡",
                    plannedSeconds = 60,
                    outcome = SessionOutcome.COMPLETED,
                ),
            )
        }
        assertEquals(SureRepository.MAX_HISTORY_RECORDS, repo.history.value.size)
        assertEquals("rec-519", repo.history.value.first().id)

        val reloaded = SureRepository(prefs)
        assertEquals(SureRepository.MAX_HISTORY_RECORDS, reloaded.history.value.size)
        assertEquals("rec-519", reloaded.history.value.first().id)
    }

    @Test
    fun `SessionRecord effectiveUsedSeconds handles all outcomes and monotonic override cleanly`() {
        val resisted = SessionRecord(
            id = "1",
            startedAtEpochMs = 10_000L,
            endedAtEpochMs = 10_000L,
            categoryName = "Resisted",
            emoji = "🛡️",
            plannedSeconds = 0,
            outcome = SessionOutcome.LOCKED_IMMEDIATELY,
        )
        assertEquals(0, resisted.effectiveUsedSeconds)

        val endedEarly = SessionRecord(
            id = "2",
            startedAtEpochMs = 10_000L,
            endedAtEpochMs = 20_000L,
            categoryName = "Study",
            emoji = "📚",
            plannedSeconds = 2700,
            outcome = SessionOutcome.ENDED_EARLY,
        )
        assertEquals(10, endedEarly.effectiveUsedSeconds)

        val endedEarlyMonotonic = endedEarly.copy(
            endedAtEpochMs = 5_000L, // backward NTP jump would otherwise yield 0
            usedElapsedSeconds = 42,
        )
        assertEquals(42, endedEarlyMonotonic.effectiveUsedSeconds)

        val endedEarlyClamped = endedEarly.copy(endedAtEpochMs = 5_000_000L)
        assertEquals(2700, endedEarlyClamped.effectiveUsedSeconds)

        val extended = SessionRecord(
            id = "3",
            startedAtEpochMs = 10_000L,
            endedAtEpochMs = 430_000L,
            categoryName = "Scrolling",
            emoji = "📱",
            plannedSeconds = 300,
            extendedSeconds = 120,
            extensionsCount = 1,
            outcome = SessionOutcome.EXTENDED_THEN_LOCKED,
        )
        assertEquals(420, extended.effectiveUsedSeconds)
    }

    @Test
    fun `activeSession persists across repository reload and pause delta is clamped`() {
        val prefs = InMemorySharedPreferences()
        val repo = SureRepository(prefs)

        val session = ActiveSession(
            id = "sess-1",
            categoryId = "youtube",
            categoryName = "YouTube",
            emoji = "▶️",
            customReason = "Watch lecture",
            startedAtEpochMs = 100_000L,
            startElapsedMs = 5_000L,
            endElapsedMs = 605_000L,
            plannedSeconds = 600,
            friction = FrictionConfig(waitSeconds = 20),
            requireFrictionOnExtend = true,
        )
        repo.saveActiveSession(session)

        val reloaded = SureRepository(prefs)
        val restored = reloaded.loadActiveSession()
        assertEquals(session, restored)

        reloaded.saveActiveSession(null)
        assertNull(SureRepository(prefs).loadActiveSession())

        // Pause delta clamping prevents multi-day locks from wall-clock anomalies
        repo.setPausedUntil(nowEpochMs = 1_000_000L, epochMs = 999_000_000L)
        assertEquals(1_000_000L + 60 * 60_000L, repo.settings.value.pausedUntilEpochMs)

        repo.pauseForMinutes(120, nowEpochMs = 2_000_000L)
        assertEquals(2_000_000L + 60 * 60_000L, repo.settings.value.pausedUntilEpochMs)
    }

    @Test
    fun `v2 defaults expose 6 categories and migrate untouched v1 defaults automatically`() {
        val defaults = DefaultCategories.defaults()
        assertEquals(
            listOf("quick_look", "reply", "study", "youtube", "just_bored", "something_else"),
            defaults.map { it.id },
        )
        assertEquals("Study", defaults.first { it.id == "study" }.name)
        assertEquals("YouTube", defaults.first { it.id == "youtube" }.name)
        assertEquals(5, defaults.first { it.id == "quick_look" }.friction.waitSeconds)
        assertEquals(20, defaults.first { it.id == "youtube" }.friction.waitSeconds)
        assertEquals(35, defaults.first { it.id == "just_bored" }.friction.waitSeconds)
        assertEquals(8, defaults.first { it.id == "just_bored" }.friction.gibberishLength)
        assertEquals(15, defaults.first { it.id == "something_else" }.friction.minReasonChars)

        val v1Categories = listOf(
            "quick_check" to "Quick Check",
            "messaging" to "Messaging",
            "study_work" to "Study / Work",
            "youtube" to "YouTube",
            "scrolling" to "Scrolling / Social",
            "time_pass" to "Time Pass (No Target)",
            "custom" to "Custom Purpose",
        ).map { (id, name) ->
            PurposeCategory(
                id = id,
                name = name,
                emoji = "⚡",
                defaultMinutes = 5,
                presetMinutes = listOf(2, 5, 10),
            )
        }

        val prefsUntouchedV1 = InMemorySharedPreferences()
        prefsUntouchedV1.edit()
            .putString("categories_json", Json.encodeToString(v1Categories))
            .apply()

        val migratedRepo = SureRepository(prefsUntouchedV1)
        assertEquals(6, migratedRepo.categories.value.size)
        assertEquals(defaults, migratedRepo.categories.value)
        assertEquals(SureRepository.CURRENT_DEFAULTS_VERSION, prefsUntouchedV1.getInt("defaults_version", 0))

        // Customized v1 set must be preserved untouched while updating defaults_version
        val customizedV1 = v1Categories.dropLast(1) + PurposeCategory(
            id = "my_custom_reading",
            name = "Deep Reading",
            emoji = "📖",
            defaultMinutes = 30,
            presetMinutes = listOf(15, 30, 45),
        )
        val prefsCustomV1 = InMemorySharedPreferences()
        prefsCustomV1.edit()
            .putString("categories_json", Json.encodeToString(customizedV1))
            .apply()

        val preservedRepo = SureRepository(prefsCustomV1)
        assertEquals(customizedV1, preservedRepo.categories.value)
        assertEquals(SureRepository.CURRENT_DEFAULTS_VERSION, prefsCustomV1.getInt("defaults_version", 0))
    }
}
