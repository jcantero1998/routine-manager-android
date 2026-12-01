package com.forge.workout.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class NetworkMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    @Volatile
    private var activeCallback: ConnectivityManager.NetworkCallback? = null

    fun start(onAvailable: () -> Unit) {
        if (activeCallback != null) return
        _isOnline.value = checkCurrentlyOnline()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val wasOffline = !_isOnline.value
                _isOnline.value = true
                if (wasOffline) {
                    onAvailable()
                }
            }

            override fun onLost(network: Network) {
                _isOnline.value = checkCurrentlyOnline()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                val validated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val wasOffline = !_isOnline.value
                _isOnline.value = validated
                if (validated && wasOffline) {
                    onAvailable()
                }
            }
        }

        activeCallback = callback
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            connectivityManager.registerNetworkCallback(request, callback)
        }.onFailure {
            activeCallback = null
        }
    }

    fun stop() {
        val cb = activeCallback ?: return
        activeCallback = null
        runCatching {
            connectivityManager.unregisterNetworkCallback(cb)
        }
    }

    fun refreshOnline(): Boolean {
        val online = checkCurrentlyOnline()
        _isOnline.value = online
        return online
    }

    private fun checkCurrentlyOnline(): Boolean {
        val network = runCatching { connectivityManager.activeNetwork }.getOrNull() ?: return false
        val caps = runCatching { connectivityManager.getNetworkCapabilities(network) }.getOrNull() ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
