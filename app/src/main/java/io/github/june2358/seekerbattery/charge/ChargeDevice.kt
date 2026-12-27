package io.github.june2358.seekerbattery.charge

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import android.provider.Settings

// Values of the Seeker set_stop_charge setting.
internal const val ALLOW_CHARGING = 0
internal const val STOP_CHARGING = 1

internal val isSeeker get() = Build.MODEL.equals("Seeker", ignoreCase = true)
internal val Context.canControlCharge get() = isSeeker && checkSelfPermission(WRITE_SECURE_SETTINGS) == PERMISSION_GRANTED

internal class ChargeDevice(private val context: Context) : ChargeSetting {
    private val resolver get() = context.contentResolver
    private val key = "set_stop_charge"

    override fun read(): String? = Settings.Global.getString(resolver, key)

    override fun remove() {
        resolver.delete(Settings.Global.getUriFor(key), null, null)
    }

    override fun allow() = Settings.Global.putInt(resolver, key, ALLOW_CHARGING)

    fun raw() = try {
        read() ?: "null"
    } catch (_: RuntimeException) {
        "조회 실패"
    }

    fun value() = try {
        Settings.Global.getInt(resolver, key, ALLOW_CHARGING)
    } catch (_: RuntimeException) {
        -1
    }

    fun write(target: Int, current: Int? = null): Boolean {
        if (!context.canControlCharge) return false
        return try {
            (current ?: value()) == target ||
                (Settings.Global.putInt(resolver, key, target) && value() == target)
        } catch (_: RuntimeException) {
            false
        }
    }
}

/** No literal "null" is ever written. Restoration must allow charging before a delete. */
internal interface ChargeSetting {
    fun read(): String?
    fun allow(): Boolean
    fun remove()

    fun restore(delete: Boolean): Boolean {
        val allowedValue = ALLOW_CHARGING.toString()
        val allowed = read() == allowedValue || (allow() && read() == allowedValue)
        if (!allowed) return false
        if (!delete) return true
        remove()
        return read() == null
    }
}
