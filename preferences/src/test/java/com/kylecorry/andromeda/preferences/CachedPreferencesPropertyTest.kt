package com.kylecorry.andromeda.preferences

import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyElement
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.lynx.system
import com.kylecorry.luna.topics.generic.Topic
import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Reading preferences through a cache.
 * Generated: sequences of reads, writes, removals, bulk writes as a restore does, and changes made to
 * the preferences without going through the cache. Every value read through the cache is compared to
 * the same operations on preferences without one.
 *
 * Each key always holds the same type, since reading a value as another type is an error.
 */
class CachedPreferencesPropertyTest {

    private enum class Key { Int, Boolean, String, Float, Double, Long, Instant, Duration, Date, Coordinate }

    private sealed interface Operation {
        data class Put(val key: Key, val value: Any, val isExternal: kotlin.Boolean) : Operation
        data class Read(val key: Key) : Operation
        data class Remove(val key: Key, val isExternal: kotlin.Boolean) : Operation
        data class PutAll(val values: List<Preference>, val clearOthers: kotlin.Boolean) : Operation
        data object Clear : Operation
    }

    private fun anyPreferenceValue(key: Key) = anyValue<Any> {
        when (key) {
            Key.Int -> anyInt().value
            Key.Boolean -> anyBoolean().value
            Key.String -> anyOf("", "a", "b").value
            Key.Float -> anyInt(-100, 100).value / 4f
            Key.Double -> anyInt(-100, 100).value / 4.0
            Key.Long -> anyLong().value
            // Nanoseconds, which are more precise than what is stored
            Key.Instant -> Instant.ofEpochSecond(anyLong(0, 2_000_000_000).value, anyLong(0, 999_999_999).value)
            Key.Duration -> Duration.ofSeconds(anyLong(0, 1_000_000).value, anyLong(0, 999_999_999).value)
            Key.Date -> LocalDate.ofEpochDay(anyLong(0, 30_000).value)
            Key.Coordinate -> Coordinate(anyInt(-90, 90).value.toDouble(), anyInt(-179, 179).value.toDouble())
        }
    }

    private fun anyKey() = anyElement(Key.entries)

    /** A value in the form that backups hold it */
    private fun anyPreference() = anyValue {
        val key = anyKey().value
        when (val value = anyPreferenceValue(key).value) {
            is Int -> Preference(key.name, PreferenceType.Int, value)
            is Boolean -> Preference(key.name, PreferenceType.Boolean, value)
            is String -> Preference(key.name, PreferenceType.String, value)
            is Float -> Preference(key.name, PreferenceType.Float, value)
            is Long -> Preference(key.name, PreferenceType.Long, value)
            is Instant -> Preference(key.name, PreferenceType.Long, value.toEpochMilli())
            is Duration -> Preference(key.name, PreferenceType.Long, value.toMillis())
            is LocalDate -> Preference(key.name, PreferenceType.String, value.toString())
            is Coordinate -> Preference(key.name, PreferenceType.String, "${value.latitude},${value.longitude}")
            // Backups can't hold doubles, so one is restored as a string instead
            else -> Preference("other", PreferenceType.String, value.toString())
        }
    }

    private fun anyPut(isExternal: kotlin.Boolean) = anyValue {
        val key = anyKey().value
        Operation.Put(key, anyPreferenceValue(key).value, isExternal)
    }

    // Reads are the most common, so that values are often cached when something changes them
    private fun anyOperation() = anyWeighted(
        4 to anyValue { Operation.Read(anyKey().value) },
        2 to anyPut(isExternal = false),
        1 to anyPut(isExternal = true),
        1 to anyValue { Operation.Remove(anyKey().value, isExternal = anyBoolean().value) },
        1 to anyValue { Operation.PutAll(anyList(anyPreference(), 0..4).value, anyBoolean().value) },
        1 to anyOf(Operation.Clear)
    )

    private fun IPreferences.put(key: Key, value: Any) {
        when (key) {
            Key.Int -> putInt(key.name, value as Int)
            Key.Boolean -> putBoolean(key.name, value as Boolean)
            Key.String -> putString(key.name, value as String)
            Key.Float -> putFloat(key.name, value as Float)
            Key.Double -> putDouble(key.name, value as Double)
            Key.Long -> putLong(key.name, value as Long)
            Key.Instant -> putInstant(key.name, value as Instant)
            Key.Duration -> putDuration(key.name, value as Duration)
            Key.Date -> putLocalDate(key.name, value as LocalDate)
            Key.Coordinate -> putCoordinate(key.name, value as Coordinate)
        }
    }

    private fun IPreferences.read(key: Key): Any? {
        return when (key) {
            Key.Int -> getInt(key.name)
            Key.Boolean -> getBoolean(key.name)
            Key.String -> getString(key.name)
            Key.Float -> getFloat(key.name)
            Key.Double -> getDouble(key.name)
            Key.Long -> getLong(key.name)
            Key.Instant -> getInstant(key.name)
            Key.Duration -> getDuration(key.name)
            Key.Date -> getLocalDate(key.name)
            Key.Coordinate -> getCoordinate(key.name)
        }
    }

    private class Cached {
        val store = InMemoryPreferences()
        val cache = CachedPreferences(store)
    }

    private fun apply(operation: Operation, expected: InMemoryPreferences, actual: Cached): Boolean {
        when (operation) {
            is Operation.Put -> {
                expected.put(operation.key, operation.value)
                if (operation.isExternal) {
                    actual.store.put(operation.key, operation.value)
                    actual.store.onChange.publish(operation.key.name)
                } else {
                    actual.cache.put(operation.key, operation.value)
                }
            }

            is Operation.Remove -> {
                expected.remove(operation.key.name)
                if (operation.isExternal) {
                    actual.store.remove(operation.key.name)
                    actual.store.onChange.publish(operation.key.name)
                } else {
                    actual.cache.remove(operation.key.name)
                }
            }

            is Operation.PutAll -> {
                expected.putAll(operation.values, operation.clearOthers)
                actual.cache.putAll(operation.values, operation.clearOthers)
            }

            Operation.Clear -> {
                expected.clear()
                actual.cache.clear()
            }

            is Operation.Read -> {
                return actual.cache.read(operation.key) == expected.read(operation.key) &&
                        actual.cache.contains(operation.key.name) == expected.contains(operation.key.name)
            }
        }
        return true
    }

    @Test
    fun `reads through the cache match the preferences`() {
        checkThat(system { Cached() })
            .behavesLike { InMemoryPreferences() }
            .underRandomOperations(anyOperation())
            .whenApplying { expected, actual, operation ->
                apply(operation, expected, actual)
            }
    }
}
