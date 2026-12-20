package io.github.june2358.seekerbattery.ui

import android.app.AlertDialog
import android.app.NotificationManager
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.provider.Settings
import android.widget.Toast
import io.github.june2358.seekerbattery.*

internal fun MainActivity.openChannel() {
    // Let the overflow menu or setup dialog close before leaving the app.
    window.decorView.post {
        if (isFinishing || isDestroyed) return@post
        try {
            GuardNotice.ensureChannel(requireService())
            startActivity(
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, GuardNotice.CHANNEL)
            )
        } catch (_: RuntimeException) {
            toast("앱 알림에서 ‘배터리 보호 상태’만 꺼 주세요.")
        }
    }
}

internal fun MainActivity.showSetupHints() {
    val prefs = protection.prefs
    if (prefs.getBoolean("pendingNoticeGuide", false)) {
        prefs.edit().remove("pendingNoticeGuide").apply()
        val manager = requireService<NotificationManager>()
        val importance = manager.getNotificationChannel(GuardNotice.CHANNEL)?.importance
        if (manager.areNotificationsEnabled() && importance != NotificationManager.IMPORTANCE_NONE) {
            AlertDialog.Builder(this)
                .setTitle("초기 설정 완료")
                .setMessage("이제 무선 디버깅을 꺼도 됩니다.\n\n평소 알림이 필요 없다면 알림 설정에서 ‘배터리 보호 상태’를 끄세요. 알림을 꺼도 배터리 보호는 작동합니다.")
                .setPositiveButton("알림 설정") { _, _ -> openChannel() }
                .setNegativeButton("완료", null)
                .show().window?.setBackgroundDrawable(shape(PANEL, 26))
            return
        }
    }
    if (prefs.getBoolean("tilePrompted", false)) return
    prefs.edit().putBoolean("tilePrompted", true).apply()
    val tile = ComponentName(this, ProtectTile::class.java)
    if (!hasTile(tile)) addTile(tile)
}

private fun MainActivity.hasTile(tile: ComponentName): Boolean {
    // SystemUI can have a manually added tile before the app's first launch.
    val tiles = try {
        Settings.Secure.getString(contentResolver, "sysui_qs_tiles")
    } catch (_: RuntimeException) {
        null
    }
    if (tiles.isNullOrBlank()) return protection.prefs.getBoolean("tileAdded", false)
    val short = "custom(${tile.flattenToShortString()})"
    val full = "custom(${tile.flattenToString()})"
    return tiles.split(',').any { it.trim() == short || it.trim() == full }
}

private fun MainActivity.addTile(tile: ComponentName) {
    val fallback = "빠른 설정에서 연필을 눌러 타일을 추가하세요."
    try {
        val manager = requireService<StatusBarManager>()
        val icon = Icon.createWithResource(this, R.drawable.protect)
        manager.requestAddTileService(tile, "배터리 보호", icon, mainExecutor) { result ->
            val message = when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "타일을 추가했습니다"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "이미 추가된 타일입니다"
                else -> null
            }
            if (message != null) protection.prefs.edit().putBoolean("tileAdded", true).apply()
            toast(message ?: fallback, Toast.LENGTH_SHORT)
        }
    } catch (_: RuntimeException) {
        toast(fallback)
    }
}
