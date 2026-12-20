package com.aghielaan22.label

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object NetworkMonitor {

    var isOnline by mutableStateOf(true)
        private set

    private var started = false

    fun start(context: Context) {
        if (started) return
        started = true

        val manager = context.applicationContext
            .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        var current = manager.activeNetwork
        isOnline = current
            ?.let { manager.getNetworkCapabilities(it) }
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                current = network
                isOnline = true
            }

            override fun onLost(network: Network) {
                if (current == network) {
                    current = null
                    isOnline = false
                }
            }
        })
    }
}