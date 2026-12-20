package io.github.june2358.seekerbattery.adbsetup

import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.concurrent.TimeUnit

/** Internal pairing adapter. The setup UI must supply fresh credentials and close each session. */
class SetupSession(private val key: PrivateKey, private val certificate: Certificate) :
    AbsAdbConnectionManager() {

    init {
        setApi(Build.VERSION.SDK_INT)
        setTimeout(15, TimeUnit.SECONDS)
        setThrowOnUnauthorised(true)
    }

    override fun getPrivateKey(): PrivateKey = key

    override fun getCertificate(): Certificate = certificate

    override fun getDeviceName(): String = "Seeker Battery Setup"

    fun pairLocal(port: Int, code: String): Boolean {
        if (port < 1 || port > 65535 || !code.matches(Regex("[0-9]{6}"))) {
            return false
        }
        return pair("127.0.0.1", port, code)
    }
}
