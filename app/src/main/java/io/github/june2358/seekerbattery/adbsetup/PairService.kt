package io.github.june2358.seekerbattery.adbsetup

import android.app.*
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process

class PairService : Service() {
    companion object {
        const val DISCOVER = "discover"
        internal const val COMPLETE = "io.github.june2358.seekerbattery.SETUP_COMPLETE"
    }

    private val notices by lazy { PairNotices(this) }
    private val handler = Handler(Looper.getMainLooper())
    private val pairing = Pairing(this, ::finish)
    private var discovery: LocalDiscovery? = null
    private var ports = Ports(0, 0)
    private var ended = false

    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when {
            ended || intent == null -> stopSelf()
            intent.action == DISCOVER -> if (discovery == null) discover()
            discovery == null -> stopSelf()
            !notices.accepts(intent) -> Unit
            intent.action == "cancel" -> {
                ended = true
                pairing.cancel()
                stopSelf()
            }
            intent.action == "reply" && !pairing.busy -> reply(intent)
        }
        return START_NOT_STICKY
    }

    private fun discover() {
        if (!notices.begin() || !canSetUp) return stopSelf()
        handler.postDelayed({ finish("시간이 지났습니다. 앱에서 다시 시작하거나 포트를 직접 입력하세요.") }, 120_000)
        try {
            discovery = LocalDiscovery(this, ::display) {
                finish("검색을 시작하지 못했습니다. 직접 입력을 이용하세요.")
            }
            discovery?.start()
        } catch (_: RuntimeException) {
            finish("자동 검색을 시작하지 못했습니다. 직접 입력을 이용하세요.")
        }
    }

    private fun display(next: Ports) {
        if (ended || pairing.busy) return
        val previous = ports
        ports = next
        if (!next.ready) notices.search(pairFound = next.pair != 0)
        else if (!previous.ready || previous.pair != next.pair) notices.requestCode(next.pair)
    }

    private fun stopDiscovery() {
        handler.removeCallbacksAndMessages(null)
        discovery?.close()
    }

    private fun reply(intent: Intent) {
        if (!ports.ready || ports.pair != intent.getIntExtra("port", -1)) return
        val input = RemoteInput.getResultsFromIntent(intent)
        val code = input?.getCharSequence("pin")?.toString()?.trim().orEmpty()
        if (!ports.accepts(code)) return notices.requestCode(ports.pair, invalid = true)
        stopDiscovery()
        notices.progress("권한 설정 중", "잠시만 기다려 주세요.")
        pairing.start(ports, code)
    }

    private fun finish(failure: String?) {
        if (ended) return
        ended = true
        val error = grantError(failure)
        if (error == null) sendBroadcast(Intent(COMPLETE).setPackage(packageName))
        notices.finish(error)
        stopSelf()
    }

    override fun onDestroy() {
        ended = true
        pairing.cancel()
        stopDiscovery()
        super.onDestroy()
        if (pairing.busy && Application.getProcessName() == "$packageName:pair")
            Process.killProcess(Process.myPid())
    }
}
