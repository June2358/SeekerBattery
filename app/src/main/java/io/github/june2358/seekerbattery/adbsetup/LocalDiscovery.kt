package io.github.june2358.seekerbattery.adbsetup

import android.content.Context
import android.net.Network
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import io.github.june2358.seekerbattery.requireService
import java.net.NetworkInterface
import java.net.SocketException

/** Discovery and resolution both run on the main executor. Only local ports leave this class. */
internal class LocalDiscovery(
    context: Context,
    private val update: (Ports) -> Unit,
    private val failed: () -> Unit,
) {
    private val nsd = context.requireService<NsdManager>()
    private val main = context.mainExecutor
    private val connect = Search("_adb-tls-connect._tcp")
    private val pair = Search("_adb-tls-pairing._tcp")
    private val subscriptions = mutableMapOf<String, NsdManager.ServiceInfoCallback>()
    private var closed = false

    fun start() {
        for (search in listOf(connect, pair)) {
            nsd.discoverServices(search.type, NsdManager.PROTOCOL_DNS_SD, null as Network?, main, search)
        }
    }

    fun close() {
        if (closed) return
        closed = true
        for (search in listOf(connect, pair)) {
            try {
                nsd.stopServiceDiscovery(search)
            } catch (_: RuntimeException) {
                // The service may already have stopped.
            }
        }
        subscriptions.keys.toList().forEach(::unsubscribe)
    }

    private fun unsubscribe(id: String) {
        val callback = subscriptions.remove(id) ?: return
        try {
            nsd.unregisterServiceInfoCallback(callback)
        } catch (_: RuntimeException) {
            // A failed registration can already have removed the callback.
        }
    }

    private inner class Search(val type: String) : NsdManager.DiscoveryListener {
        private var owner: String? = null
        var port = 0
            private set

        private fun id(info: NsdServiceInfo) = "$type/${info.serviceName}/${info.network}"

        private fun setPort(id: String, value: Int) {
            if (closed || (value == 0 && owner != id)) return
            owner = if (value == 0) null else id
            if (port == value) return
            port = value
            update(Ports(connect.port, pair.port))
        }

        override fun onDiscoveryStarted(type: String) {}
        override fun onDiscoveryStopped(type: String) {}
        override fun onStopDiscoveryFailed(type: String, error: Int) {}
        override fun onStartDiscoveryFailed(type: String, error: Int) {
            if (!closed) failed()
        }

        override fun onServiceLost(info: NsdServiceInfo) {
            val id = id(info)
            unsubscribe(id)
            setPort(id, 0)
        }

        override fun onServiceFound(info: NsdServiceInfo) {
            val id = id(info)
            if (closed || id in subscriptions || subscriptions.size >= 24) return
            val callback = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(code: Int) =
                    onServiceInfoCallbackUnregistered()

                override fun onServiceInfoCallbackUnregistered() {
                    if (subscriptions.remove(id, this)) setPort(id, 0)
                }

                override fun onServiceLost() {
                    if (subscriptions[id] === this) setPort(id, 0)
                }

                override fun onServiceUpdated(result: NsdServiceInfo) {
                    if (closed || subscriptions[id] !== this) return
                    val local = result.port in 1..65535 && result.hostAddresses.any { address ->
                        try {
                            NetworkInterface.getByInetAddress(address) != null
                        } catch (_: SocketException) {
                            false
                        }
                    }
                    setPort(id, if (local) result.port else 0)
                }
            }
            subscriptions[id] = callback
            try {
                nsd.registerServiceInfoCallback(info, main, callback)
            } catch (_: RuntimeException) {
                subscriptions.remove(id)
            }
        }
    }
}
