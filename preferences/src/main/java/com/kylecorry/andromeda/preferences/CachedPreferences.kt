package com.kylecorry.andromeda.preferences

import com.kylecorry.luna.topics.generic.Topic
import com.kylecorry.luna.concurrency.CoroutineQueueRunner
import com.kylecorry.sol.units.Coordinate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

class CachedPreferences(
    private val preferences: IPreferences,
    private val shouldPreloadAllPrefs: Boolean = false
) : IPreferences {
    override val onChange: Topic<String> = preferences.onChange

    private val cache = ConcurrentHashMap<String, Any?>()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val runner = CoroutineQueueRunner()

    init {
        loadPrefs()
        preferences.onChange.subscribe(this::onPreferenceChanged)
    }

    override fun remove(key: String) {
        cache.remove(key)
        preferences.remove(key)
    }

    override fun contains(key: String): Boolean {
        return cache.containsKey(key) || preferences.contains(key)
    }

    override fun putInt(key: String, value: Int) {
        put(key, value, preferences::putInt)
    }

    override fun putBoolean(key: String, value: Boolean) {
        put(key, value, preferences::putBoolean)
    }

    override fun putString(key: String, value: String) {
        put(key, value, preferences::putString)
    }

    override fun putFloat(key: String, value: Float) {
        put(key, value, preferences::putFloat)
    }

    override fun putDouble(key: String, value: Double) {
        put(key, value, preferences::putDouble)
    }

    override fun putLong(key: String, value: Long) {
        put(key, value, preferences::putLong)
    }

    override fun getInt(key: String): Int? {
        return get(key, preferences::getInt)
    }

    override fun getBoolean(key: String): Boolean? {
        return get(key, preferences::getBoolean)
    }

    override fun getString(key: String): String? {
        return get(key, preferences::getString)
    }

    override fun getFloat(key: String): Float? {
        return get(key, preferences::getFloat)
    }

    override fun getDouble(key: String): Double? {
        return get(key, preferences::getDouble)
    }

    override fun getLong(key: String): Long? {
        return get(key, preferences::getLong)
    }

    override fun putCoordinate(key: String, value: Coordinate) {
        put(key, value, preferences::putCoordinate)
    }

    override fun getCoordinate(key: String): Coordinate? {
        return get(key, preferences::getCoordinate)
    }

    override fun getLocalDate(key: String): LocalDate? {
        return get(key, preferences::getLocalDate)
    }

    override fun putLocalDate(key: String, date: LocalDate) {
        put(key, date, preferences::putLocalDate)
    }

    override fun putInstant(key: String, value: Instant) {
        putUncached(key, value, preferences::putInstant)
    }

    override fun getInstant(key: String): Instant? {
        return get(key, preferences::getInstant)
    }

    override fun getDuration(key: String): Duration? {
        return get(key, preferences::getDuration)
    }

    override fun putDuration(key: String, duration: Duration) {
        putUncached(key, duration, preferences::putDuration)
    }

    /**
     * This is not cached
     */
    override fun getAll(): Collection<Preference> {
        return preferences.getAll()
    }

    override fun putAll(preferences: Collection<Preference>, clearOthers: Boolean) {
        if (clearOthers) {
            cache.clear()
        }

        preferences.forEach { preference ->
            cache[preference.key] = preference.value
        }

        this.preferences.putAll(preferences, clearOthers)
    }

    override fun clear() {
        cache.clear()
        preferences.clear()
    }

    override fun close() {
        runner.cancel()
        scope.cancel()
        preferences.onChange.unsubscribe(this::onPreferenceChanged)
        preferences.close()
    }

    private fun <T> put(key: String, value: T, setter: (String, T) -> Unit) {
        cache[key] = value
        setter(key, value)
    }

    // WHY: The stored value may be less precise, so it is read back instead of cached
    private fun <T> putUncached(key: String, value: T, setter: (String, T) -> Unit) {
        setter(key, value)
        cache.remove(key)
    }

    private inline fun <reified T : Any> get(key: String, getter: (String) -> T?): T? {
        // WHY: Preloading and bulk writes cache values as they are stored, such as an Instant as a Long
        (cache[key] as? T)?.let { return it }

        val value = getter(key)
        if (value != null) {
            cache[key] = value
        }
        return value
    }

    private fun onPreferenceChanged(key: String): Boolean {
        cache.remove(key)
        loadPrefs(100)
        return true
    }

    private fun loadPrefs(debounce: Long = 0) {
        if (!shouldPreloadAllPrefs) {
            return
        }
        scope.launch {
            runner.replace {
                // This will give some delay if a cancellation occurs, so it won't reload the prefs too often
                if (debounce > 0) {
                    delay(debounce)
                }
                val all = preferences.getAll()
                cache.putAll(all.map { it.key to it.value })
            }
        }
    }
}
