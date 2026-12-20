package io.github.june2358.seekerbattery

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.june2358.seekerbattery.charge.*
import io.github.june2358.seekerbattery.ui.toast

class ProtectTile : TileService() {
    private val render = ::refresh

    private fun remember(present: Boolean) {
        val prefs = protection.prefs
        if (prefs.getBoolean("tileAdded", false) != present)
            prefs.edit().putBoolean("tileAdded", present).apply()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        remember(true)
    }

    override fun onTileRemoved() {
        protection.forget(render)
        remember(false)
        super.onTileRemoved()
    }

    override fun onStartListening() {
        super.onStartListening()
        remember(true)
        protection.observe(render)
        refresh()
    }

    override fun onStopListening() {
        protection.forget(render)
        super.onStopListening()
    }

    override fun onDestroy() {
        protection.forget(render)
        super.onDestroy()
    }

    private fun refresh() {
        try {
            val tile = qsTile ?: return
            val allowed = canControlCharge
            val guard = protection.active
            val subtitle = when {
                !allowed -> "권한 확인"
                protection.error != null -> "설정 확인"
                guard == null -> "사용 안 함"
                guard.policy.failed -> "제한 중지"
                guard.paused -> "임시 중단"
                protection.profile.basic -> "기본"
                else -> "최대"
            }
            val state = when {
                !allowed -> Tile.STATE_UNAVAILABLE
                guard != null -> Tile.STATE_ACTIVE
                else -> Tile.STATE_INACTIVE
            }
            val description = "배터리 보호 $subtitle"
            if (tile.state == state && tile.subtitle == subtitle && tile.contentDescription == description) return
            tile.label = "배터리 보호"
            tile.subtitle = subtitle
            tile.contentDescription = description
            tile.state = state
            tile.updateTile()
        } catch (_: RuntimeException) {
            // SystemUI can unbind before the last update reaches it.
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun(::toggle) else toggle()
    }

    private fun toggle() {
        if (!canControlCharge) return refresh()
        protection.enable(protection.active == null)
        protection.error?.let { toast(it) }
    }
}
