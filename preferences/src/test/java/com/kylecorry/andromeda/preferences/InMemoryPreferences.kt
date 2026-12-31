package com.kylecorry.andromeda.preferences

import com.kylecorry.luna.topics.generic.Topic
import com.kylecorry.sol.units.Coordinate
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Preferences which store values in the same form as the Android ones, such as times as milliseconds */
internal class InMemoryPreferences : IPreferences {
    private val values = mutableMapOf<String, Any>()

    override val onChange = Topic<String>()

    override fun remove(key: String) {
        values.remove(key)
    }

    override fun contains(key: String) = key in values

    override fun putInt(key: String, value: Int) = set(key, value)
    override fun putBoolean(key: String, value: Boolean) = set(key, value)
    override fun putString(key: String, value: String) = set(key, value)
    override fun putFloat(key: String, value: Float) = set(key, value)
    override fun putDouble(key: String, value: Double) = set(key, value)
    override fun putLong(key: String, value: Long) = set(key, value)
    override fun putCoordinate(key: String, value: Coordinate) = set(key, "${value.latitude},${value.longitude}")
    override fun putLocalDate(key: String, date: LocalDate) = set(key, date.toString())
    override fun putInstant(key: String, value: Instant) = set(key, value.toEpochMilli())
    override fun putDuration(key: String, duration: Duration) = set(key, duration.toMillis())

    override fun getInt(key: String) = values[key] as Int?
    override fun getBoolean(key: String) = values[key] as Boolean?
    override fun getString(key: String) = values[key] as String?
    override fun getFloat(key: String) = values[key] as Float?
    override fun getDouble(key: String) = values[key] as Double?
    override fun getLong(key: String) = values[key] as Long?

    override fun getCoordinate(key: String): Coordinate? {
        val (latitude, longitude) = getString(key)?.split(",") ?: return null
        return Coordinate(latitude.toDouble(), longitude.toDouble())
    }

    override fun getLocalDate(key: String) = getString(key)?.let { LocalDate.parse(it) }
    override fun getInstant(key: String) = getLong(key)?.let { Instant.ofEpochMilli(it) }
    override fun getDuration(key: String) = getLong(key)?.let { Duration.ofMillis(it) }

    override fun getAll(): Collection<Preference> {
        return values.mapNotNull { (key, value) -> getPreferenceType(value)?.let { Preference(key, it, value) } }
    }

    override fun putAll(preferences: Collection<Preference>, clearOthers: Boolean) {
        if (clearOthers) {
            values.clear()
        }
        preferences.forEach { values[it.key] = requireNotNull(it.value) }
    }

    override fun clear() = values.clear()

    override fun close() {
        // Nothing to close
    }

    private fun set(key: String, value: Any) {
        values[key] = value
    }
}
