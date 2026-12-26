package io.github.june2358.seekerbattery.charge

internal enum class Session {
    STOPPED,
    WAITING,
    AUTO,
    MANUAL;

    fun onBattery(enabled: Boolean, previousPlug: Int, battery: BatterySample): Session =
        when {
            this == STOPPED -> STOPPED
            battery.plug == 0 -> if (enabled) WAITING else STOPPED
            this == MANUAL && battery.canPause && (previousPlug <= 0 || previousPlug == battery.plug) -> MANUAL
            enabled -> AUTO
            else -> STOPPED
        }
}

/** One power connection. Time is in monotonic seconds, current in microamps. */
internal class Policy {
    companion object {
        const val SETTLE_SECONDS = 5
        const val VERIFY_SECONDS = 10
    }

    enum class Status(val text: String, val holds: Boolean = false) {
        WAITING("충전기 연결 대기"),
        CHECKING("충전 상태 확인 중"),
        LEVEL("잔량 확인 중"),
        LIMIT("충전 상한"),
        RESTORE("충전 상태 초기화 중"),
        RESUME("충전 재개 중"),
        STOP("충전 중단 요청 중", true),
        STABLE("충전 멈춤 · 배터리 전류 안정", true),
        VERIFY("전류 변화 확인 중", true),
        RETRY("전원 공급 재확인 중"),
        SLOW("충전 대기 · 전원 상태를 확인하세요"),
        FALLBACK("일반 충전으로 전환됨 · 케이블을 다시 연결하세요"),
    }

    var status = Status.CHECKING
        private set
    var cable = -1
        private set
    var target = -1
        private set
    var since = 0L
        private set
    var badSince = -1L
        private set
    private var retries = 0

    val message get() = if (status == Status.LIMIT) "충전 상한 $target%" else status.text
    val holding get() = status.holds
    val failed get() = retries > 2

    fun reset(now: Long, plug: Int, cap: Int = -1) {
        cable = plug
        target = cap
        since = now
        badSince = -1
        retries = 0
        status = if (plug == 0) Status.WAITING else Status.CHECKING
    }

    fun tick(now: Long, battery: BatterySample, ua: Int, cap: Int, key: Int, gap: Int): Int {
        val level = battery.percent
        val charging = battery.charging(ua)
        // Editing a limit on the same cable must not restart an ongoing safety check.
        if (cap != target && battery.plug == cable && battery.canPause && !failed) {
            val keepHold = holding && key == STOP_CHARGING && level >= cap
            val keepCharge = !holding && key == ALLOW_CHARGING && target > 0 && cap > 0 && (level < cap || charging)
            if (keepHold || keepCharge) target = cap
        }
        status = when {
            battery.plug != cable || target != cap -> {
                reset(now, battery.plug, cap)
                if (cable != 0 && level in 0 until cap) Status.LIMIT else status
            }
            cable == 0 || level !in 0..100 -> {
                badSince = -1
                if (cable == 0) Status.WAITING else Status.LEVEL
            }
            failed -> Status.FALLBACK
            holding -> verify(now, battery, ua, key, gap)
            key != ALLOW_CHARGING -> {
                since = now
                Status.RESTORE
            }
            level < cap -> Status.LIMIT
            charging && now - since >= SETTLE_SECONDS -> {
                since = now
                badSince = -1
                Status.STOP
            }
            now - since > 45 -> Status.SLOW
            else -> Status.CHECKING
        }
        return if (holding) STOP_CHARGING else ALLOW_CHARGING
    }

    private fun verify(now: Long, battery: BatterySample, ua: Int, key: Int, gap: Int): Status {
        if (battery.percent <= target - gap) {
            since = now
            badSince = -1
            retries = 0
            return Status.RESUME
        }
        val suspect = key != STOP_CHARGING || (ua != UNKNOWN_CURRENT && ua !in -100_000..100_000)
        if (!suspect || now - since < VERIFY_SECONDS) {
            badSince = -1
            return if (battery.stable(ua)) Status.STABLE else Status.STOP
        }
        if (badSince < 0) badSince = now
        if (now - badSince < 20) return Status.VERIFY
        since = now
        badSince = -1
        retries++
        return if (failed) Status.FALLBACK else Status.RETRY
    }
}
