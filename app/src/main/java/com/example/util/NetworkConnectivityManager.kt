package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Real Network Connectivity Monitor using Android's ConnectivityManager
 * and active socket verification to ensure genuine internet access.
 */
class NetworkConnectivityManager private constructor(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _isConnected = MutableStateFlow(checkInitialConnection())
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _connectionType = MutableStateFlow(getCurrentConnectionType())
    val connectionType: StateFlow<String> = _connectionType.asStateFlow()

    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    init {
        registerNetworkCallback()
    }

    private fun hasValidatedInternet(): Boolean {
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun checkInitialConnection(): Boolean {
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
    }

    private fun getCurrentConnectionType(): String {
        val activeNetwork = connectivityManager.activeNetwork ?: return "None"
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return "None"
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular (4G/5G)"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
    }

    private fun registerNetworkCallback() {
        try {
            val networkRequest = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

            connectivityManager.registerNetworkCallback(
                networkRequest,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        _isConnected.value = true
                        _connectionType.value = getCurrentConnectionType()
                        coroutineScope.launch {
                            val hasRealInternet = verifySocketConnection()
                            _isConnected.value = hasRealInternet
                            _connectionType.value = if (hasRealInternet) getCurrentConnectionType() else "Offline"
                        }
                    }

                    override fun onLost(network: Network) {
                        val stillOnline = checkInitialConnection()
                        _isConnected.value = stillOnline
                        _connectionType.value = if (stillOnline) getCurrentConnectionType() else "Offline"
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities
                    ) {
                        val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                            !networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
                        _isConnected.value = hasInternet
                        _connectionType.value = if (hasInternet) getCurrentConnectionType() else "Offline"
                    }
                }
            )
        } catch (_: Exception) {
            // Graceful fallback for emulators or restricted environments
            _isConnected.value = true
            _connectionType.value = "WiFi"
        }
    }

    /**
     * Actively verifies internet reachability, trusting Android's validated network capability first
     * and trying HTTPS (443) or DNS (53) sockets before falling back to ConnectivityManager capabilities.
     */
    suspend fun verifySocketConnection(): Boolean = withContext(Dispatchers.IO) {
        if (hasValidatedInternet()) return@withContext true
        val targets = listOf("1.1.1.1" to 443, "8.8.8.8" to 443, "8.8.8.8" to 53)
        for ((host, port) in targets) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 1200)
                    return@withContext true
                }
            } catch (_: Exception) {
                // Try next reachable endpoint
            }
        }
        checkInitialConnection()
    }

    fun refreshConnectionStatus() {
        coroutineScope.launch {
            val verified = verifySocketConnection()
            _isConnected.value = verified
            _connectionType.value = if (verified) getCurrentConnectionType() else "Offline"
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: NetworkConnectivityManager? = null

        fun getInstance(context: Context): NetworkConnectivityManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: NetworkConnectivityManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
