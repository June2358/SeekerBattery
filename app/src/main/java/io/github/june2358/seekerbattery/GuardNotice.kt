package io.github.june2358.seekerbattery

import android.app.*
import android.content.Intent

internal class GuardNotice(private val guard: Guard) {
    companion object {
        private const val ID = 10
        const val CHANNEL = "seeker_guard"

        fun ensureChannel(manager: NotificationManager) {
            val channel = NotificationChannel(CHANNEL, "배터리 보호 상태", NotificationManager.IMPORTANCE_LOW)
            channel.setShowBadge(false)
            manager.createNotificationChannel(channel)
        }
    }

    private val manager = guard.requireService<NotificationManager>()
    private val open = PendingIntent.getActivity(
        guard, 0, Intent(guard, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )
    private var last: Pair<String, Boolean>? = null
    private val content get() = guard.policy.message to guard.paused

    fun start() {
        ensureChannel(manager)
        guard.startForeground(ID, build(content))
    }

    fun update() {
        val next = content
        if (last != next) manager.notify(ID, build(next))
    }

    private fun build(next: Pair<String, Boolean>): Notification {
        last = next
        val (message, paused) = next
        return Notification.Builder(guard, CHANNEL)
            .setSmallIcon(R.drawable.status)
            .setContentTitle(if (paused) "이번 연결만 충전 중단" else "배터리 보호 사용 중")
            .setContentText(message)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setLocalOnly(true)
            .build()
    }
}
