package com.hentaichan.app.data.remote.network

import com.hentaichan.app.data.remote.adapter.SignedUrlCache
import com.hentaichan.app.data.remote.api.KhentaiApi
import com.hentaichan.app.domain.model.DohProvider
import com.hentaichan.app.domain.model.ProxyMode
import com.hentaichan.app.domain.model.ServerConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.dnsoverhttps.DnsOverHttps
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApiOkHttpClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ImageOkHttpClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class PlainOkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object BypassNetworkModule {

    private const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideTrustManager(): X509TrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    @Provides
    @Singleton
    fun provideRoutingDns(configProvider: BypassConfigProvider): Dns {
        val bootstrapClient = OkHttpClient.Builder()
            .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
        val dohClients = ConcurrentHashMap<DohProvider, Dns>()

        fun getOrCreateDoh(provider: DohProvider): Dns {
            if (provider == DohProvider.SYSTEM) return Dns.SYSTEM
            return dohClients.computeIfAbsent(provider) { p ->
                DnsOverHttps.Builder()
                    .client(bootstrapClient)
                    .url(p.endpointUrl.toHttpUrl())
                    .bootstrapDnsHosts(p.bootstrapIps.map(InetAddress::getByName))
                    .includeIPv6(false)
                    .build()
            }
        }

        return CachingDns(
            keyProvider = { configProvider.current().dohProvider.name },
            delegateLookup = { providerName, hostname ->
                val provider = DohProvider.entries.firstOrNull { it.name == providerName }
                    ?: DohProvider.SYSTEM
                if (provider == DohProvider.SYSTEM) {
                    Dns.SYSTEM.lookup(hostname)
                } else {
                    runCatching { getOrCreateDoh(provider).lookup(hostname) }
                        .getOrElse { Dns.SYSTEM.lookup(hostname) }
                }
            },
        )
    }

    @Provides
    @Singleton
    fun provideDynamicProxySelector(configProvider: BypassConfigProvider): ProxySelector {
        return object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> {
                val config = configProvider.current()
                if (!config.hasValidProxy) return listOf(Proxy.NO_PROXY)
                val proxyType = when (config.proxyMode) {
                    ProxyMode.HTTP -> Proxy.Type.HTTP
                    ProxyMode.SOCKS5 -> Proxy.Type.SOCKS
                    ProxyMode.NONE -> return listOf(Proxy.NO_PROXY)
                }
                return listOf(Proxy(proxyType, InetSocketAddress.createUnresolved(config.proxyHost, config.proxyPort)))
            }

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        }
    }

    @Provides
    @Singleton
    @ApiOkHttpClient
    fun provideApiOkHttpClient(
        configProvider: BypassConfigProvider,
        dns: Dns,
        proxySelector: ProxySelector,
        cookieJar: InMemoryCookieJar,
        trustManager: X509TrustManager,
    ): OkHttpClient {
        val sslSocketFactory = createFragmentingSslSocketFactory(trustManager, configProvider)
        return OkHttpClient.Builder()
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .retryOnConnectionFailure(true)
            .dns(dns)
            .proxySelector(proxySelector)
            .cookieJar(cookieJar)
            .sslSocketFactory(sslSocketFactory, trustManager)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", DEFAULT_USER_AGENT)
                    .build()
                chain.proceed(request)
            }
            .addInterceptor(RateLimitDebounceInterceptor())
            .addInterceptor(ExponentialBackoffInterceptor())
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    @ImageOkHttpClient
    fun provideImageOkHttpClient(
        configProvider: BypassConfigProvider,
        dns: Dns,
        proxySelector: ProxySelector,
        trustManager: X509TrustManager,
        signedUrlCache: SignedUrlCache,
    ): OkHttpClient {
        val sslSocketFactory = createFragmentingSslSocketFactory(trustManager, configProvider)
        val maxConcurrent = configProvider.current().maxConcurrentImageDownloads.coerceIn(2, 16)
        val dispatcher = Dispatcher().apply {
            maxRequests = maxOf(maxConcurrent * 4, 48)
            maxRequestsPerHost = maxConcurrent
        }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(20, 5, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .retryOnConnectionFailure(true)
            .dns(dns)
            .proxySelector(proxySelector)
            .sslSocketFactory(sslSocketFactory, trustManager)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", DEFAULT_USER_AGENT)
                    .build()
                chain.proceed(request)
            }
            .addInterceptor(SignedUrlRefreshInterceptor(signedUrlCache))
            .addInterceptor(ExponentialBackoffInterceptor())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    @PlainOkHttpClient
    fun providePlainOkHttpClient(
        dns: Dns,
        proxySelector: ProxySelector,
        trustManager: X509TrustManager,
    ): OkHttpClient {
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, arrayOf(trustManager), null)
        return OkHttpClient.Builder()
            .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .retryOnConnectionFailure(true)
            .dns(dns)
            .proxySelector(proxySelector)
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", DEFAULT_USER_AGENT)
                    .build()
                chain.proceed(request)
            }
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(
        @ApiOkHttpClient okHttpClient: OkHttpClient,
        json: Json,
    ): Retrofit {
        return Retrofit.Builder()
            .baseUrl("${ServerConfig.BASE_URL}/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    @Provides
    @Singleton
    fun provideKhentaiApi(retrofit: Retrofit): KhentaiApi {
        return retrofit.create(KhentaiApi::class.java)
    }

    private fun createFragmentingSslSocketFactory(
        trustManager: X509TrustManager,
        configProvider: BypassConfigProvider,
    ): SniFragmentingSslSocketFactory {
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, arrayOf(trustManager), null)
        return SniFragmentingSslSocketFactory(
            delegate = sslContext.socketFactory,
            configProvider = configProvider,
        )
    }
}
