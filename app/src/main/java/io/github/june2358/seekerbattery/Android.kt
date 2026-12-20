package io.github.june2358.seekerbattery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

internal inline fun <reified T : Any> Context.requireService(): T = requireNotNull(getSystemService(T::class.java))

internal inline fun receiver(crossinline receive: BroadcastReceiver.(Intent) -> Unit): BroadcastReceiver =
    object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = receive(intent)
    }
