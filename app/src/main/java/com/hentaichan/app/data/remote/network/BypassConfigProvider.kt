package com.hentaichan.app.data.remote.network

import com.hentaichan.app.domain.model.NetworkBypassConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BypassConfigProvider @Inject constructor() {
    private val _config = MutableStateFlow(NetworkBypassConfig())
    val config: StateFlow<NetworkBypassConfig> = _config.asStateFlow()

    fun current(): NetworkBypassConfig = _config.value

    fun update(newConfig: NetworkBypassConfig) {
        _config.value = newConfig
    }
}
