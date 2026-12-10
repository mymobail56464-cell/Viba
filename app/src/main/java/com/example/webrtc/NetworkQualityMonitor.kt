package com.example.webrtc

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.data.model.CallQualityMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NetworkHealthSnapshot(
    val connected: Boolean = true,
    val isWifiOrUnmetered: Boolean = false,
    val downstreamKbps: Int = 2000,
    val upstreamKbps: Int = 1000,
    val recommendedQuality: CallQualityMode = CallQualityMode.HD
)

class NetworkQualityMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _health = MutableStateFlow(evaluateCurrentNetwork(lowDataMode = false))
    val health: StateFlow<NetworkHealthSnapshot> = _health.asStateFlow()

    private var lowDataPreference: Boolean = false
    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _health.value = evaluateCurrentNetwork(lowDataPreference)
        }

        override fun onLost(network: Network) {
            _health.value = NetworkHealthSnapshot(
                connected = false,
                isWifiOrUnmetered = false,
                downstreamKbps = 0,
                upstreamKbps = 0,
                recommendedQuality = CallQualityMode.AUDIO_ONLY
            )
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            _health.value = computeFromCapabilities(capabilities, lowDataPreference)
        }
    }

    fun start(lowDataMode: Boolean) {
        lowDataPreference = lowDataMode
        _health.value = evaluateCurrentNetwork(lowDataPreference)
        if (!registered) {
            try {
                connectivityManager.registerDefaultNetworkCallback(callback)
                registered = true
            } catch (_: Exception) {
            }
        }
    }

    fun setLowDataMode(enabled: Boolean) {
        lowDataPreference = enabled
        _health.value = evaluateCurrentNetwork(enabled)
    }

    fun stop() {
        if (registered) {
            try {
                connectivityManager.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
            registered = false
        }
    }

    private fun evaluateCurrentNetwork(lowDataMode: Boolean): NetworkHealthSnapshot {
        val active = connectivityManager.activeNetwork ?: return NetworkHealthSnapshot(
            connected = false,
            recommendedQuality = CallQualityMode.AUDIO_ONLY
        )
        val caps = connectivityManager.getNetworkCapabilities(active) ?: return NetworkHealthSnapshot(
            connected = false,
            recommendedQuality = CallQualityMode.AUDIO_ONLY
        )
        return computeFromCapabilities(caps, lowDataMode)
    }

    private fun computeFromCapabilities(
        caps: NetworkCapabilities,
        lowDataMode: Boolean
    ): NetworkHealthSnapshot {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val down = caps.linkDownstreamBandwidthKbps
        val up = caps.linkUpstreamBandwidthKbps

        val quality = when {
            !hasInternet -> CallQualityMode.AUDIO_ONLY
            lowDataMode && down < 450 -> CallQualityMode.AUDIO_ONLY
            lowDataMode -> CallQualityMode.LOW_DATA
            down >= 2500 && up >= 1000 && unmetered -> CallQualityMode.HD
            down >= 800 && up >= 350 -> CallQualityMode.BALANCED
            down >= 250 -> CallQualityMode.LOW_DATA
            else -> CallQualityMode.AUDIO_ONLY
        }
        return NetworkHealthSnapshot(
            connected = hasInternet,
            isWifiOrUnmetered = unmetered,
            downstreamKbps = down,
            upstreamKbps = up,
            recommendedQuality = quality
        )
    }
}
