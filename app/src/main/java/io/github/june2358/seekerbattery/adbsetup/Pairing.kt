package io.github.june2358.seekerbattery.adbsetup

import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Handler
import android.os.Looper
import io.github.june2358.seekerbattery.charge.isSeeker
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

internal val Context.granted get() = checkSelfPermission(SetupActivity.PERM) == PERMISSION_GRANTED

// Permission can change between the worker finishing and the UI receiving its result.
internal fun Context.grantError(error: String?) = if (granted) null else error ?: LocalGrant.GRANT_ERROR

internal val Context.canSetUp
    get() = isSeeker && packageName == LocalGrant.APP_ID && !granted

internal val validPorts = 1..65_535

internal fun isPairingCode(code: String) = code.length == 6 && code.all { it in '0'..'9' }

internal data class Ports(val connect: Int, val pair: Int) {
    val ready get() = connect in validPorts && pair in validPorts && connect != pair

    fun accepts(code: String) = ready && isPairingCode(code)
}

/** One attempt per setup process. Cancellation also stops the local grant worker. */
internal class Pairing(private val context: Context, private val result: (String?) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val cancelled = AtomicBoolean()
    var busy = false
        private set

    fun start(ports: Ports, code: String) {
        if (busy || cancelled.get()) return
        require(ports.accepts(code))
        busy = true
        main.postDelayed({ finish("연결 시간이 지났습니다.") }, 35_000)
        thread(name = "local-setup") {
            val error = LocalGrant.run(context, cancelled, ports, code)
            main.post { finish(error) }
        }
    }

    private fun finish(error: String?) {
        if (cancelled.getAndSet(true)) return
        main.removeCallbacksAndMessages(null)
        result(error)
    }

    fun cancel() {
        cancelled.set(true)
        main.removeCallbacksAndMessages(null)
    }
}
