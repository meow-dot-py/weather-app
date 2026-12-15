package cl.nestorida.weather.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface OnlineStatusProvider {
    val isOnline: StateFlow<Boolean>
}

class ConnectivityMonitor(
    applicationContext: Context,
) : OnlineStatusProvider {
    private val connectivityManager =
        applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(computeIsOnline(connectivityManager))
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    init {
        val cm = connectivityManager
        if (cm != null) {
            runCatching {
                cm.registerDefaultNetworkCallback(
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            if (computeIsOnline(cm)) {
                                _isOnline.value = true
                            }
                        }

                        override fun onCapabilitiesChanged(
                            network: Network,
                            networkCapabilities: NetworkCapabilities,
                        ) {
                            _isOnline.value = networkCapabilities.hasCapability(
                                NetworkCapabilities.NET_CAPABILITY_INTERNET,
                            )
                        }

                        override fun onLost(network: Network) {
                            _isOnline.value = computeIsOnline(cm, exclude = network)
                        }

                        override fun onUnavailable() {
                            _isOnline.value = computeIsOnline(cm)
                        }
                    },
                )
            }.onFailure {
                // Optimistic fallback if OS rejects callback registration
                _isOnline.value = true
            }
        }
    }

    private fun computeIsOnline(cm: ConnectivityManager?, exclude: Network? = null): Boolean {
        if (cm == null) return true
        return runCatching {
            val active = cm.activeNetwork ?: return@runCatching false
            if (exclude != null && active == exclude) return@runCatching false
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }
}
