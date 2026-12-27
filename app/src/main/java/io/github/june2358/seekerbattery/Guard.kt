package io.github.june2358.seekerbattery

import android.app.Service
import android.content.*
import android.os.*
import io.github.june2358.seekerbattery.charge.*

class Guard : Service() {
    private var session = Session.STOPPED
    val stopped get() = session == Session.STOPPED
    val paused get() = session == Session.MANUAL
    val watching get() = session == Session.AUTO || paused

    private var registered = false
    private var lastSample: BatterySample? = null
    private val log = GuardLog()
    internal val policy = Policy()
    private val notices by lazy { GuardNotice(this) }

    internal val history get() = log.entries

    private val handler = Handler(Looper.getMainLooper())
    private val transition by lazy {
        requireService<PowerManager>()
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Seeker:transition")
            .apply { setReferenceCounted(false) }
    }
    private var connectionRetries = 0
    private val timer = Runnable {
        log.waits++
        evaluate()
    }

    private val connected = receiver {
        if (!stopped) attach(manual = false, retries = 3)
    }

    private val changes = receiver { intent ->
        if (!watching) return@receiver
        if (intent.action == Intent.ACTION_POWER_DISCONNECTED) return@receiver disconnect()
        log.callbacks++
        if (isInitialStickyBroadcast) return@receiver
        val sample = intent.batterySample()
        if (sample.chargeChanged(lastSample)) evaluate(sample)
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manual = intent?.getBooleanExtra("pause", false) == true
        protection.service = this
        try {
            notices.start()
            if (!manual && !protection.enabled) finishProtection() else begin(manual)
        } catch (_: RuntimeException) {
            fail()
        }
        return if (stopped) START_NOT_STICKY else START_STICKY
    }

    private fun begin(manual: Boolean) {
        if (!canControlCharge) return fail()
        if (!registered) {
            if (!protection.device.write(ALLOW_CHARGING)) return fail()
            registerReceiver(connected, IntentFilter(Intent.ACTION_POWER_CONNECTED), RECEIVER_NOT_EXPORTED)
            registered = true
            log.add("보호 시작 · 설정 0")
        }
        protection.clearError()
        if (watching) applyPolicy(manual = manual) else attach(manual, 0)
    }

    internal fun applyPolicy(manual: Boolean = false) {
        if (manual) log.add("이번 연결만 충전 중단 요청")
        session = if (manual) Session.MANUAL else Session.AUTO
        evaluate(refresh = true)
    }

    private fun attach(manual: Boolean, retries: Int) {
        val initial = if (watching) battery() else {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            }
            registerReceiver(changes, filter, RECEIVER_NOT_EXPORTED).batterySample()
        }
        session = if (manual) Session.MANUAL else Session.AUTO
        lastSample = null
        policy.reset(elapsedSeconds(), -1)
        connectionRetries = retries
        evaluate(initial, refresh = true)
    }

    private fun leaveCable(next: Session) {
        handler.removeCallbacks(timer)
        if (watching) unregisterReceiver(changes)
        session = next
        if (transition.isHeld) transition.release()
        connectionRetries = 0
    }

    private fun disconnect() {
        val next = session.onBattery(protection.enabled, policy.cable, BatterySample())
        if (next == Session.STOPPED) return finishProtection()
        leaveCable(next)
        policy.reset(elapsedSeconds(), 0)
        if (!protection.device.write(ALLOW_CHARGING)) return fail()
        log.add("전원 미연결 · 예약 및 배터리 수신 해제")
        updateViews()
    }

    private fun elapsedSeconds() = SystemClock.elapsedRealtime() / 1_000L

    private fun evaluate(event: BatterySample? = null, refresh: Boolean = false) {
        if (!watching) return
        handler.removeCallbacks(timer)
        if (!canControlCharge) return fail()
        val sample = event ?: battery()
        when {
            sample.plug != 0 -> checkCharge(sample, refresh)
            connectionRetries == 0 -> disconnect()
            // Power connection may arrive before the first fresh battery broadcast.
            else -> {
                connectionRetries--
                handler.postDelayed(timer, 1_000)
                if (refresh) updateViews()
            }
        }
    }

    private fun checkCharge(sample: BatterySample, refresh: Boolean) {
        connectionRetries = 0
        val controller = protection
        val next = session.onBattery(controller.enabled, policy.cable, sample)
        if (next == Session.STOPPED) return finishProtection()
        val sessionChanged = next != session
        session = next
        lastSample = sample

        val profile = controller.profile
        val cap = if (paused) 0 else profile.cap
        val setting = controller.device.value()
        if (setting < 0) return fail()
        val currentUa = readCurrentIfNeeded(sample.percent, cap)
        val nowSeconds = elapsedSeconds()
        val previousStatus = policy.status
        val targetChanged = policy.cable != sample.plug || policy.target != cap
        log.checks++
        val requested = policy.tick(nowSeconds, sample, currentUa, cap, setting, profile.restart)
        if (paused && requested == STOP_CHARGING) controller.markManualPending()
        val settingChanged = requested != setting
        if (settingChanged && !controller.device.write(requested, setting)) return fail()

        val changed = sessionChanged || targetChanged || settingChanged || previousStatus != policy.status
        if (changed) log.decision(sample.percent, currentUa, policy.message, requested)
        scheduleNext(nowSeconds, sample.percent, previousStatus.holds)
        if (changed || refresh) updateViews()
    }

    private fun readCurrentIfNeeded(level: Int, cap: Int): Int {
        if (!policy.needsCurrent(level, cap)) return UNKNOWN_CURRENT
        log.reads++
        return currentMicroamps()
    }

    private fun updateViews() {
        notices.update()
        protection.changed()
    }

    private fun scheduleNext(nowSeconds: Long, percent: Int, wasHeld: Boolean) {
        if (!policy.needsWakeLock(nowSeconds, percent)) {
            if (transition.isHeld) transition.release()
        } else if (!transition.isHeld || wasHeld != policy.holding) {
            transition.acquire(if (policy.verifying) 23_000L else 19_000L)
            log.wakeCount++
        }
        val delaySeconds = policy.nextCheck(nowSeconds, percent)
        if (delaySeconds > 0) handler.postDelayed(timer, delaySeconds * 1_000L)
    }

    private fun fail() {
        protection.recordFailure()
        finishProtection()
    }

    internal fun finishProtection() {
        leaveCable(Session.STOPPED)
        protection.recover()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        protection.changed()
    }

    override fun onDestroy() {
        val wasActive = !stopped
        leaveCable(Session.STOPPED)
        if (registered) unregisterReceiver(connected)
        if (protection.service === this) {
            protection.service = null
            if (wasActive) {
                protection.recover()
                protection.changed()
            }
        }
        super.onDestroy()
    }

    fun report() = log.report(watching, handler.hasCallbacks(timer), transition.isHeld)
}
