package io.github.june2358.seekerbattery.adbsetup

import android.app.*
import android.content.Intent
import android.graphics.drawable.Icon
import io.github.june2358.seekerbattery.requireService
import java.util.UUID

internal class PairNotices(private val service: PairService) {
    companion object {
        private const val CHANNEL = "initial_setup"
        private const val PAIRING = "pairing_code"
        private const val SEARCH = 21
        private const val RESULT = 22
        private const val REPLY = 23

        fun available(manager: NotificationManager): Boolean {
            val search = NotificationChannel(CHANNEL, "설정 진행 상황", NotificationManager.IMPORTANCE_LOW)
            val pairing = NotificationChannel(PAIRING, "페어링 코드 입력 및 설정 완료", NotificationManager.IMPORTANCE_HIGH)
            pairing.description = "코드를 입력할 때와 배터리 보호 설정이 끝났을 때 알려줍니다."
            pairing.setShowBadge(false)
            val channels = listOf(search, pairing)
            manager.createNotificationChannels(channels)
            return manager.areNotificationsEnabled() && channels.all {
                (manager.getNotificationChannel(it.id)?.importance ?: 0) > 0
            }
        }
    }

    private val manager = service.requireService<NotificationManager>()
    private val token = UUID.randomUUID().toString()
    private val cancel = action("cancel", "취소")

    fun accepts(intent: Intent) = intent.getStringExtra("session") == token

    fun begin(): Boolean {
        val enabled = available(manager)
        manager.cancel(RESULT)
        search()
        return enabled
    }

    fun search(pairFound: Boolean = false) {
        val text = if (pairFound) "연결 포트를 찾고 있어요." else "‘페어링 코드로 기기 페어링’을 선택하세요."
        progress("무선 디버깅 검색 중", text)
    }

    fun progress(title: String, body: String) {
        val notice = builder(title, body, alert = false).setOngoing(true).addAction(cancel).build()
        service.startForeground(SEARCH, notice)
    }

    fun requestCode(port: Int, invalid: Boolean = false) {
        val title = if (invalid) "코드 확인" else "페어링 코드 입력"
        val body = if (invalid) "숫자 6자리만 입력하세요." else "창을 닫지 말고 6자리 코드를 입력하세요."
        val notice = builder(title, body, alert = true)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .addAction(action("reply", "코드 입력", port))
            .addAction(cancel)
            .build()
        if (invalid) manager.notify(REPLY, notice) else service.startForeground(REPLY, notice)
    }

    fun finish(error: String?) {
        val success = error == null
        val open = service.packageManager.getLaunchIntentForPackage(service.packageName)
        if (success) open?.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT
        val title = if (success) "배터리 보호 설정 완료" else "설정 확인 필요"
        val body = error ?: "이제 무선 디버깅을 꺼도 됩니다. 누르면 앱으로 돌아갑니다."
        val notice = builder(title, body, alert = success)
            .setAutoCancel(true)
            .setTimeoutAfter(30_000)
            .setContentIntent(PendingIntent.getActivity(service, RESULT, open, flags))
            .build()
        service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
        manager.notify(RESULT, notice)
    }

    private fun action(name: String, label: String, port: Int? = null): Notification.Action {
        val intent = Intent(service, PairService::class.java).setAction(name).putExtra("session", token)
        if (port != null) intent.putExtra("port", port)
        val flags = if (port == null) PendingIntent.FLAG_IMMUTABLE else PendingIntent.FLAG_MUTABLE
        val pending = PendingIntent.getService(
            service, port ?: 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or flags
        )
        val action = Notification.Action.Builder(null as Icon?, label, pending)
        if (port != null) {
            val input = RemoteInput.Builder("pin").setLabel("페어링 코드 6자리").build()
            action.addRemoteInput(input)
                .setAllowGeneratedReplies(false)
                .setAuthenticationRequired(true)
        }
        return action.build()
    }

    private fun builder(title: String, body: String, alert: Boolean): Notification.Builder {
        val builder = Notification.Builder(service, if (alert) PAIRING else CHANNEL)
            .setSmallIcon(service.applicationInfo.icon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        if (!alert) builder.setGroup("setup_quiet").setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
        return builder
    }
}
