package io.github.june2358.seekerbattery.charge

import android.content.Context
import android.content.SharedPreferences

internal val Context.protectionPrefs: SharedPreferences
    get() = createDeviceProtectedStorageContext().getSharedPreferences("policy", Context.MODE_PRIVATE)

internal data class Profile(
    val basic: Boolean = false,
    val stops: List<Int> = defaults,
    val slot: Int = 0,
    val gap: Int = DEFAULT_GAP,
    val adjusted: Boolean = false,
) {
    val selected get() = stops[slot]
    val cap get() = if (basic) 100 else selected
    val restart get() = if (basic) 5 else gap

    fun select(basic: Boolean, percent: Int): Profile {
        val index = stops.indexOf(percent).coerceAtLeast(0)
        return copy(basic = basic, slot = index, adjusted = adjusted && index == slot)
    }

    fun configure(stops: List<Int>, gap: Int): Profile {
        require(gap in 1..maxGap(stops))
        return copy(stops = stops, gap = gap, adjusted = false)
    }

    fun save(prefs: SharedPreferences, previous: Profile) {
        val edit = prefs.edit().putBoolean("basic", basic).putInt("selected", selected)
        // A mode toggle alone must not overwrite repaired legacy settings.
        if (!adjusted && (previous.adjusted || stops != previous.stops || gap != previous.gap)) {
            stops.forEachIndexed { index, value -> edit.putInt("level$index", value) }
            edit.putInt("restartGap", gap)
        }
        edit.apply()
    }

    companion object {
        const val DEFAULT_GAP = 2
        private const val MAX_GAP = 10
        private const val MIN_STOP = 20
        private const val MAX_STOP = 100
        private const val MIN_SPACING = 2
        val defaults = listOf(80, 85, 90, 95)

        // A restart must be strictly above the preceding stop.
        fun maxGap(stops: List<Int>) = gapLimit(spacing(stops))

        private fun gapLimit(distance: Int) = (distance - 1).coerceIn(0, MAX_GAP)

        private fun spacing(stops: List<Int>): Int {
            if (stops.size != defaults.size || stops.any { it !in MIN_STOP..MAX_STOP }) return 0
            return (1..stops.lastIndex).minOf { stops[it] - stops[it - 1] }
        }

        fun uses(key: String?) = key == null || key == "basic" || key == "selected" ||
            key == "restartGap" || key.startsWith("level")

        fun read(prefs: SharedPreferences) = fromSaved(
            prefs.getBoolean("basic", false),
            defaults.mapIndexed { i, value -> prefs.getInt("level$i", value) },
            prefs.getInt("selected", defaults.first()),
            prefs.getInt("restartGap", DEFAULT_GAP),
        )

        fun fromSaved(basic: Boolean, saved: List<Int>, selected: Int, gap: Int): Profile {
            val distance = spacing(saved)
            val invalidStops = distance <= 0
            val stops = if (invalidStops) defaults else saved
            val index = stops.indexOf(selected).coerceAtLeast(0)
            if (distance in 1 until MIN_SPACING) return repair(basic, stops, index)
            val limit = if (invalidStops) maxGap(defaults) else gapLimit(distance)
            val validGap = if (gap in 1..MAX_GAP) gap else DEFAULT_GAP
            val effective = validGap.coerceAtMost(limit)
            return Profile(basic, stops, index, effective, invalidStops || effective != gap)
        }

        private fun repair(basic: Boolean, saved: List<Int>, index: Int): Profile {
            // Preserve the selected percentage even if an edge forces a different slot.
            val stops = saved.toMutableList()
            val anchor = stops[index]
            val last = stops.lastIndex
            val slotsBefore = (anchor - MIN_STOP) / MIN_SPACING
            val slotsAfter = (MAX_STOP - anchor) / MIN_SPACING
            val slot = index.coerceIn(last - slotsAfter, slotsBefore)
            stops[slot] = anchor
            for (i in slot - 1 downTo 0)
                stops[i] = stops[i].coerceIn(MIN_STOP + MIN_SPACING * i, stops[i + 1] - MIN_SPACING)
            for (i in slot + 1..last)
                stops[i] = stops[i].coerceIn(stops[i - 1] + MIN_SPACING, MAX_STOP - MIN_SPACING * (last - i))
            return Profile(basic, stops, slot, gap = 1, adjusted = true)
        }
    }
}
