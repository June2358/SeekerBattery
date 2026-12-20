package io.github.june2358.seekerbattery.charge

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.BatteryManager.*

internal const val UNKNOWN_CURRENT = Int.MIN_VALUE

internal data class BatterySample(
    val plug: Int = 0,
    val status: Int = 0,
    val percent: Int = -1,
    val mv: Int = 0,
    val temp: Int? = null,
) {
    val canPause get() = plug > 0 && percent in 0..100

    fun charging(ua: Int) = (status == BATTERY_STATUS_CHARGING && ua > 10_000) ||
        (status == BATTERY_STATUS_FULL && percent == 100)

    fun stable(ua: Int) = status == BATTERY_STATUS_NOT_CHARGING && ua in -10_000..10_000

    fun chargeChanged(previous: BatterySample?) =
        plug != previous?.plug || percent != previous.percent || status != previous.status
}

internal fun batteryPercent(level: Int, scale: Int) =
    if (scale > 0 && level in 0..scale) (level * 100L / scale).toInt() else -1

internal fun Intent?.batterySample(): BatterySample {
    if (this == null) return BatterySample()
    return BatterySample(
        plug = getIntExtra(EXTRA_PLUGGED, 0),
        status = getIntExtra(EXTRA_STATUS, 0),
        percent = batteryPercent(
            getIntExtra(EXTRA_LEVEL, -1),
            getIntExtra(EXTRA_SCALE, 100),
        ),
        mv = getIntExtra(EXTRA_VOLTAGE, 0),
        temp = getIntExtra(EXTRA_TEMPERATURE, Int.MIN_VALUE)
            .takeUnless { it == Int.MIN_VALUE },
    )
}

internal fun Context.battery() =
    registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)).batterySample()

internal fun Context.currentMicroamps(): Int =
    try {
        getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BATTERY_PROPERTY_CURRENT_NOW) ?: UNKNOWN_CURRENT
    } catch (_: RuntimeException) {
        UNKNOWN_CURRENT
    }
