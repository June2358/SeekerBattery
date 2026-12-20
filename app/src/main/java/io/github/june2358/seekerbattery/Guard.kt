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
    internal val log = GuardLog()
    internal val policy = Policy()
    private val notices by lazy { GuardNotice(this) }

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
            if (!protection.device.write(0)) return fail()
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
        policy.reset(now(), -1)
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
        policy.reset(now(), 0)
        if (!protection.device.write(0)) return fail()
        log.add("전원 미연결 · 예약 및 배터리 수신 해제")
        updateViews()
    }

    private fun now() = SystemClock.elapsedRealtime() / 1000

    private fun evaluate(event: BatterySample? = null, refresh: Boolean = false) {
        if (!watching) return
        handler.removeCallbacks(timer)
        if (!canControlCharge) return fail()
        val s = event ?: battery()
        if (s.plug == 0) {
            // Power connection may arrive before the first fresh battery broadcast.
            if (connectionRetries == 0) return disconnect()
            connectionRetries--
            handler.postDelayed(timer, 1000)
            if (refresh) updateViews()
            return
        }
        connectionRetries = 0
        val next = session.onBattery(protection.enabled, policy.cable, s)
        if (next == Session.STOPPED) return finishProtection()
        val sessionChanged = next != session
        session = next

        lastSample = s
        val profile = protection.profile
        val cap = if (paused) 0 else profile.cap
        val key = protection.device.value()
        if (key < 0) return fail()
        val ua = if (policy.needsCurrent(s.percent, cap)) {
            log.reads++
            currentMicroamps()
        } else UNKNOWN_CURRENT
        val time = now()
        val previous = policy.status
        val targetChanged = policy.cable != s.plug || policy.target != cap
        log.checks++
        val want = policy.tick(time, s, ua, cap, key, profile.restart)
        if (paused && want == 1) protection.markManualPending()
        if (want != key && !protection.device.write(want, key)) return fail()
        val changed = sessionChanged || targetChanged || want != key || previous != policy.status
        if (changed) log.decision(s.percent, ua, policy.message, want)
        scheduleNext(time, s.percent, previous.holds)
        if (changed || refresh) updateViews()
    }

    private fun updateViews() {
        notices.update()
        protection.changed()
    }

    private fun scheduleNext(time: Long, percent: Int, wasHeld: Boolean) {
        if (!policy.needsWakeLock(time, percent)) {
            if (transition.isHeld) transition.release()
        } else if (!transition.isHeld || wasHeld != policy.holding) {
            transition.acquire(if (policy.badSince >= 0) 23_000L else 19_000L)
            log.wakeCount++
        }
        val seconds = policy.nextCheck(time, percent)
        if (seconds > 0) handler.postDelayed(timer, seconds * 1000L)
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
