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
    private const val OPEN_APP = "shell:am start --activity-clear-top --activity-single-top -n $APP_ID/.MainActivity"

    fun run(ctx: Context, cancelled: AtomicBoolean, port: Int, pairing: Int, code: String): String {
        var error = "페어링 포트와 새 코드를 확인하세요."
        try {
            val key =
                KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val name = X500Principal("CN=Seeker Battery Setup")
            val now = System.currentTimeMillis()
            val cert =
                JcaX509CertificateConverter()
                    .getCertificate(
                        JcaX509v3CertificateBuilder(
                                name,
                                BigInteger.valueOf(now),
                                Date(now - 60000),
                                Date(now + 3600000),
                                name,
                                key.public,
                            )
                            .build(JcaContentSignerBuilder("SHA256withRSA").build(key.private))
                    )
            SetupSession(key.private, cert).use { client ->
                if (cancelled.get() || !client.pairLocal(pairing, code)) return error
                error = "무선 디버깅 기본 화면의 연결 포트를 확인하세요."
                if (cancelled.get() || !client.connect("127.0.0.1", port) || cancelled.get())
                    return error
                error = "시스템이 권한을 허용하지 않았습니다. ADB 명령 복사를 이용하세요."
                client.openStream("shell:pm grant $APP_ID ${SetupActivity.PERM}").use {
                    for (i in 0 until 60) {
                        if (cancelled.get() || ctx.granted) break
                        Thread.sleep(100)
                    }
                }
                if (ctx is PairService && ctx.granted &&
                    ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false &&
                    !cancelled.get()
                ) {
                    // Closing the ADB connection immediately can interrupt the activity launch.
                    client.openStream(OPEN_APP).use { launch ->
                        for (i in 0 until 20) {
                            if (launch.isClosed || cancelled.get()) break
                            Thread.sleep(50)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            return error
        } catch (_: LinkageError) {
            return error
        }
        return error
    }
}
