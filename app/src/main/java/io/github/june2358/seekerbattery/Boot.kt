package io.github.june2358.seekerbattery

import android.content.*

class Boot : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val protection = context.protection
        if (protection.service != null) return
        when {
            protection.enabled -> protection.start()
            protection.manualPending ||
                intent.action == Intent.ACTION_MY_PACKAGE_REPLACED -> protection.recover()
        }
    }
}
