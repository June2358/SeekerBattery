package io.github.june2358.seekerbattery.adbsetup

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import io.github.june2358.seekerbattery.receiver
import io.github.june2358.seekerbattery.requireService
import io.github.june2358.seekerbattery.ui.toast

/** Private, user-initiated setup process. Only the local device and this app can be targeted. */
class SetupActivity : Activity() {
    companion object {
        const val PERM = android.Manifest.permission.WRITE_SECURE_SETTINGS
        private const val ASK_NOTIFICATIONS = 42
    }

    internal val pairing = Pairing(this, ::complete)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (canSetUp) setupScreen() else finish()
    }

    internal fun automatic() {
        if (checkSelfPermission(POST_NOTIFICATIONS) == PERMISSION_GRANTED) launch()
        else requestPermissions(arrayOf(POST_NOTIFICATIONS), ASK_NOTIFICATIONS)
    }

    override fun onRequestPermissionsResult(request: Int, names: Array<String>, states: IntArray) {
        super.onRequestPermissionsResult(request, names, states)
        if (request != ASK_NOTIFICATIONS) return
        if (states.firstOrNull() == PERMISSION_GRANTED) launch() else notificationsRequired()
    }

    private fun notificationsRequired() {
        toast("자동 검색을 사용하려면 알림을 켜 주세요.")
    }

    private fun launch() {
        try {
            if (!PairNotices.available(requireService())) return notificationsRequired()
            startForegroundService(Intent(this, PairService::class.java).setAction(PairService.DISCOVER))
            openSettings()
        } catch (_: RuntimeException) {
            toast("자동 검색을 시작하지 못했습니다. 다시 시도해 주세요.")
        }
    }

    internal fun openSettings() {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            val focus = Bundle()
            focus.putString(":settings:fragment_args_key", "toggle_adb_wireless")
            intent.putExtras(focus).putExtra(":settings:show_fragment_args", focus)
            startActivity(intent)
        } catch (_: RuntimeException) {
            toast("설정에서 개발자 옵션을 검색하세요.")
        }
    }

    private val paired = receiver { if (granted) finish() }

    override fun onStart() {
        super.onStart()
        registerReceiver(paired, IntentFilter(PairService.COMPLETE), RECEIVER_NOT_EXPORTED)
    }

    override fun onStop() {
        unregisterReceiver(paired)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (granted) finish()
    }

    private fun complete(failure: String?) {
        val error = grantError(failure)
        toast(if (error == null) "설정 완료. 무선 디버깅을 꺼도 됩니다." else "$error 설정 화면에서 다시 시도하세요.")
        finish()
    }

    override fun onDestroy() {
        pairing.cancel()
        super.onDestroy()
        // The library caches its TLS context. End only the dedicated setup process.
        if (Application.getProcessName() == "$packageName:setup") Process.killProcess(Process.myPid())
    }

    internal fun openDeviceInfo() {
        try {
            startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
        } catch (_: RuntimeException) {
            toast("설정에서 휴대전화 정보를 검색하세요.")
        }
    }
}
