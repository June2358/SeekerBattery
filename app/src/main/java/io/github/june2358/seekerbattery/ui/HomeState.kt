package io.github.june2358.seekerbattery.ui

import android.os.BatteryManager.*
import io.github.june2358.seekerbattery.*
import io.github.june2358.seekerbattery.charge.*
import io.github.june2358.seekerbattery.charge.Policy.Status.*
import java.util.Locale

internal data class HomeState(
    val profile: Profile,
    val enabled: Boolean,
    val allowed: Boolean,
    val supported: Boolean,
    val manual: Boolean,
    val phase: Policy.Status?,
    val key: Int,
    val error: String,
    val battery: BatterySample,
    val ua: Int,
) {
    private val running get() = phase != null
    val on get() = enabled || running
    val canChoose get() = enabled && allowed
    private val leftover get() = !on && key == STOP_CHARGING

    val needsFix get() = allowed && (error.isNotEmpty() || (!running && (enabled || key == STOP_CHARGING)))

    val bypass get() = phase?.holds == true && key == STOP_CHARGING && battery.plug > 0 && battery.stable(ua)

    val warning get() = phase == FALLBACK || leftover

    val prompt get() = when {
        !supported -> "이 앱은 Solana Seeker 전용입니다."
        !allowed -> "충전 제어를 위해 처음 한 번 권한을 허용해 주세요.\n이 권한으로 다른 보안 설정도 변경할 수 있습니다."
        error.isNotEmpty() -> error
        leftover -> "충전 제한이 남아 있습니다. 아래에서 충전을 재개하세요."
        phase == FALLBACK -> phase.text
        manual -> "이번 연결만 충전을 중단합니다.\n케이블을 분리하면 임시 중단이 해제됩니다."
        else -> "완충 상태가 길어지면 배터리 수명이 줄어들 수 있습니다.\n배터리를 보호하려면 충전 방식을 선택하세요."
    }

    val title get() = when {
        bypass -> "●  바이패스 작동 중"
        leftover -> "충전 제한이 남아 있습니다"
        battery.plug == 0 -> WAITING.text
        phase == STABLE -> CHECKING.text
        phase == CHECKING && (manual || battery.percent >= profile.cap) -> phase.text
        phase != null && (phase.holds || phase == FALLBACK) -> phase.text
        battery.status == BATTERY_STATUS_CHARGING -> "충전 중"
        battery.status == BATTERY_STATUS_DISCHARGING -> "방전 중"
        battery.status == BATTERY_STATUS_NOT_CHARGING -> "충전 안 함"
        battery.status == BATTERY_STATUS_FULL -> "완충"
        else -> "확인 중"
    }

    val level get() = if (battery.percent < 0) "—" else "${battery.percent}%"

    val amps get() = if (ua == UNKNOWN_CURRENT) "—" else "%,.1f mA".format(Locale.US, ua / 1000.0)

    val volts get() = if (battery.mv <= 0) "—" else "%.3f V".format(Locale.US, battery.mv / 1000.0)

    val temperatureTenths get() = if (battery.percent < 0) null else battery.temp
    val temperature get() = temperatureTenths?.let { "%.1f °C".format(Locale.US, it / 10.0) } ?: "—"

    val watts
        get(): String {
            if (ua == UNKNOWN_CURRENT || battery.mv <= 0) return "—"
            val power = ua.toDouble() * battery.mv / 1e9
            return "%.2f W".format(Locale.US, if (kotlin.math.abs(power) < 0.005) 0.0 else power)
        }
}

internal fun MainActivity.snapshot(battery: BatterySample): HomeState {
    val guard = protection.active
    return HomeState(
        profile = protection.profile,
        enabled = protection.enabled,
        allowed = canControlCharge,
        supported = isSeeker,
        manual = guard?.paused == true,
        phase = guard?.policy?.status,
        key = protection.device.value(),
        error = protection.error.orEmpty(),
        battery = battery,
        ua = if (battery.status == 0 && battery.percent < 0) UNKNOWN_CURRENT else currentMicroamps(),
    )
}
