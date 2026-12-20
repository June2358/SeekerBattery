package io.github.june2358.seekerbattery.charge

internal fun Policy.needsCurrent(level: Int, cap: Int) = !failed && (holding || level >= cap)

/** Zero waits for a battery broadcast. Handler timers never wake the device. */
internal fun Policy.nextCheck(now: Long, level: Int): Int {
    val age = now - since
    return when {
        cable <= 0 || failed -> 0
        holding && badSince >= 0 -> 5
        holding -> if (age < Policy.VERIFY_SECONDS) Policy.VERIFY_SECONDS - age.toInt() else 180
        level !in 0..100 -> 30
        level < target -> 0
        age < Policy.SETTLE_SECONDS -> Policy.SETTLE_SECONDS - age.toInt()
        age < 25 -> 3
        age < 50 -> 10
        else -> 180
    }
}

internal fun Policy.needsWakeLock(now: Long, level: Int) = when {
    failed || cable <= 0 -> false
    holding -> badSince >= 0 || (now - since < Policy.VERIFY_SECONDS && status != Policy.Status.STABLE)
    else -> level >= target && now - since < 18
}
