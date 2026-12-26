package io.github.june2358.seekerbattery.adbsetup

import android.app.KeyguardManager
import android.content.Context
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean
import javax.security.auth.x500.X500Principal
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder

internal object LocalGrant {
    const val APP_ID = "io.github.june2358.seekerbattery"
    const val GRANT_ERROR = "시스템이 권한을 허용하지 않았습니다. ADB 명령 복사를 이용하세요."
    private const val OPEN_APP = "shell:am start --activity-clear-top --activity-single-top -n $APP_ID/.MainActivity"

    fun run(ctx: Context, cancelled: AtomicBoolean, ports: Ports, code: String): String? {
        var error = "페어링 포트와 새 코드를 확인하세요."
        try {
            newSession().use { client ->
                if (cancelled.get() || !client.pairLocal(ports.pair, code)) return error
                error = "무선 디버깅 기본 화면의 연결 포트를 확인하세요."
                if (cancelled.get() || !client.connect("127.0.0.1", ports.connect) || cancelled.get()) {
                    return error
                }
                error = GRANT_ERROR
                client.openStream("shell:pm grant $APP_ID ${SetupActivity.PERM}").use {
                    waitUntil(attempts = 60, intervalMs = 100) { cancelled.get() || ctx.granted }
                }
                if (!ctx.granted) return error
                if (ctx is PairService) client.reopenApp(ctx, cancelled)
            }
        } catch (_: Exception) {
            return error
        } catch (_: LinkageError) {
            return error
        }
        return null
    }

    private fun newSession(): SetupSession {
        val key = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Principal("CN=Seeker Battery Setup")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            name,
            BigInteger.valueOf(now),
            Date(now - 60_000),
            Date(now + 3_600_000),
            name,
            key.public,
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(key.private)
        val certificate = JcaX509CertificateConverter().getCertificate(builder.build(signer))
        return SetupSession(key.private, certificate)
    }

    private fun SetupSession.reopenApp(service: PairService, cancelled: AtomicBoolean) {
        val unlocked = service.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
        if (!unlocked || cancelled.get()) return
        // Closing the ADB connection immediately can interrupt the activity launch.
        openStream(OPEN_APP).use { launch ->
            waitUntil(attempts = 20, intervalMs = 50) { launch.isClosed || cancelled.get() }
        }
    }

    private inline fun waitUntil(attempts: Int, intervalMs: Long, done: () -> Boolean) {
        repeat(attempts) {
            if (done()) return
            Thread.sleep(intervalMs)
        }
    }
}
