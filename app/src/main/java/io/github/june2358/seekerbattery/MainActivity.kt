package io.github.june2358.seekerbattery

import android.app.Activity
import android.content.*
import android.os.*
import android.view.Menu
import io.github.june2358.seekerbattery.charge.*
import io.github.june2358.seekerbattery.ui.*

class MainActivity : Activity() {
    private lateinit var display: (HomeState) -> Unit
    private val handler = Handler(Looper.getMainLooper())
    private var sample = BatterySample()
    internal var updateControl: ((BatterySample) -> Unit)? = null

    // Battery broadcasts supply the snapshot. Current still needs a live reading.
    private val batteryEvents = receiver { intent ->
        if (isInitialStickyBroadcast) return@receiver
        val previous = sample
        sample = intent.batterySample()
        updateControl?.invoke(sample)
        if (sample.chargeChanged(previous)) refresh()
    }

    private val tick = object : Runnable {
        override fun run() {
            display(snapshot(sample))
            handler.postDelayed(this, 2_000)
        }
    }

    private fun refresh() {
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val allowed = canControlCharge
        if (isSeeker && !allowed)
            protection.prefs.edit().putBoolean("pendingNoticeGuide", true).apply()
        display = dashboard()
        if (protection.enabled && protection.service == null && allowed) protection.start()
    }

    override fun onResume() {
        super.onResume()
        sample = registerReceiver(
            batteryEvents, IntentFilter(Intent.ACTION_BATTERY_CHANGED), RECEIVER_NOT_EXPORTED
        ).batterySample()
        updateControl?.invoke(sample)
        protection.observe(::refresh)
        tick.run()
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        protection.forget(::refresh)
        unregisterReceiver(batteryEvents)
        super.onPause()
    }

    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        if (focus && ::display.isInitialized && canControlCharge) showSetupHints()
    }

    internal fun bindMenu(menu: Menu) {
        fun item(title: String, action: () -> Unit) {
            menu.add(title).setOnMenuItemClickListener {
                action()
                true
            }
        }
        item("충전 설정", ::chargeSettings)
        item("알림 설정", ::openChannel)
        item("충전 제어", ::control)
        item("동작 기록", ::diagnostics)
    }
}
