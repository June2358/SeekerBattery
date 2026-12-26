package io.github.june2358.seekerbattery

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import io.github.june2358.seekerbattery.charge.*

class SeekerBattery : Application() {
    internal val protection by lazy { Protection(this) }
}

internal val Context.protection get() = (applicationContext as SeekerBattery).protection

/** The home screen, tile and service share one policy on the main thread. */
internal class Protection(private val app: Application) : SharedPreferences.OnSharedPreferenceChangeListener {
    val prefs = app.protectionPrefs
    val device = ChargeDevice(app)
    val enabled get() = prefs.getBoolean("enabled", false)
    val error get() = prefs.getString("error", null)
    val manualPending get() = prefs.getBoolean("manualPending", false)
    var service: Guard? = null
    val active get() = service?.takeIf { !it.stopped && (it.paused || enabled) }

    private var cached: Profile? = null
    val profile get() = cached ?: Profile.read(prefs).also { cached = it }
    private val listeners = mutableSetOf<() -> Unit>()

    init {
        prefs.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
        if (Profile.uses(key)) cached = null
    }

    fun observe(listener: () -> Unit) { listeners.add(listener) }
    fun forget(listener: () -> Unit) { listeners.remove(listener) }
    fun changed() = listeners.toList().forEach { it() }

    fun start(pause: Boolean = false) {
        val intent = Intent(app, Guard::class.java).putExtra("pause", pause)
        try {
            app.startForegroundService(intent)
        } catch (_: RuntimeException) {
            device.write(ALLOW_CHARGING)
            prefs.edit().putString("error", "자동 시작 실패 · 앱에서 다시 켜세요").apply()
        }
    }

    fun enable(enabled: Boolean) {
        if (enabled && !app.canControlCharge) return changed()
        prefs.edit().putBoolean("enabled", enabled).remove("error").apply()
        if (enabled) start() else {
            service?.let { return it.finishProtection() }
            recover()
            app.stopService(Intent(app, Guard::class.java))
        }
        changed()
    }

    fun pause() {
        val guard = active
        if (guard?.watching == true) return guard.applyPolicy(manual = true)
        start(pause = true)
        changed()
    }

    fun clearError() {
        if (error != null) prefs.edit().remove("error").apply()
    }

    fun markManualPending() {
        if (!enabled && !manualPending) prefs.edit().putBoolean("manualPending", true).apply()
    }

    fun recordFailure() {
        prefs.edit().putBoolean("enabled", false)
            .putString("error", "보호 중지 · 권한과 충전 상태를 확인하세요")
            .apply()
    }

    fun recover() {
        if (!device.write(ALLOW_CHARGING)) {
            prefs.edit().putString("error", "충전 복구 실패 · 권한을 확인하세요").apply()
        } else if (manualPending) {
            prefs.edit().remove("manualPending").apply()
        }
    }

    fun restore(delete: Boolean): Boolean {
        if (!app.canControlCharge) return false
        enable(false)
        return try {
            device.restore(delete)
        } catch (_: RuntimeException) {
            false
        }
    }

    fun select(basic: Boolean, percent: Int) {
        val next = profile.select(basic, percent)
        if (next == profile && active?.paused != true) return
        update(next, recheck = true)
    }

    fun configure(stops: List<Int>, gap: Int) {
        val previous = profile
        val next = previous.configure(stops, gap)
        if (next == previous) return
        val limitsChanged = next.cap != previous.cap || next.restart != previous.restart
        update(next, recheck = limitsChanged && active?.paused != true)
    }

    private fun update(next: Profile, recheck: Boolean) {
        val previous = profile
        if (next != previous) {
            next.save(prefs, previous)
            cached = next
        }
        val guard = active
        if (recheck && guard?.watching == true) guard.applyPolicy() else changed()
    }
}
