package com.hentaichan.app.domain.model

enum class DohProvider(
    val endpointUrl: String,
    val bootstrapIps: List<String>,
) {
    SYSTEM("", emptyList()),
    CLOUDFLARE(
        endpointUrl = "https://cloudflare-dns.com/dns-query",
        bootstrapIps = listOf("1.1.1.1", "1.0.0.1"),
    ),
    GOOGLE(
        endpointUrl = "https://dns.google/dns-query",
        bootstrapIps = listOf("8.8.8.8", "8.8.4.4"),
    ),
}

enum class ProxyMode {
    NONE,
    HTTP,
    SOCKS5,
}

data class NetworkBypassConfig(
    val dohProvider: DohProvider = DohProvider.CLOUDFLARE,
    val sniFragmentationEnabled: Boolean = true,
    val sniFragmentSizeBytes: Int = DEFAULT_FRAGMENT_SIZE_BYTES,
    val sniFragmentDelayMillis: Long = DEFAULT_FRAGMENT_DELAY_MILLIS,
    val proxyMode: ProxyMode = ProxyMode.NONE,
    val proxyHost: String = "",
    val proxyPort: Int = 0,
    val maxConcurrentImageDownloads: Int = DEFAULT_MAX_CONCURRENT_IMAGES,
) {
    val hasValidProxy: Boolean
        get() = proxyMode != ProxyMode.NONE && proxyHost.isNotBlank() && proxyPort in 1..65535

    companion object {
        const val DEFAULT_FRAGMENT_SIZE_BYTES = 40
        const val DEFAULT_FRAGMENT_DELAY_MILLIS = 0L
        const val DEFAULT_MAX_CONCURRENT_IMAGES = 10
    }
}
