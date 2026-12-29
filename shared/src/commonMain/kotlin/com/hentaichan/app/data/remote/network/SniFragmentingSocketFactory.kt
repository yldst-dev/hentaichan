package com.hentaichan.app.data.remote.network

import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.Socket
import java.net.SocketAddress
import java.nio.channels.SocketChannel
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLSocketFactory

internal object TlsClientHelloFragmenter {
    private const val TLS_CONTENT_TYPE_HANDSHAKE: Byte = 0x16
    private const val TLS_MAJOR_VERSION: Byte = 0x03
    private const val HANDSHAKE_TYPE_CLIENT_HELLO: Byte = 0x01
    private const val TLS_RECORD_HEADER_SIZE = 5
    private const val EXT_SERVER_NAME = 0x0000

    fun splitClientHelloRecord(
        data: ByteArray,
        offset: Int,
        length: Int,
        fallbackFragmentSize: Int,
    ): List<ByteArray>? {
        if (length <= TLS_RECORD_HEADER_SIZE + 1) return null
        if (data[offset] != TLS_CONTENT_TYPE_HANDSHAKE) return null
        if (data[offset + 1] != TLS_MAJOR_VERSION) return null

        val recordLength = ((data[offset + 3].toInt() and 0xFF) shl 8) or
            (data[offset + 4].toInt() and 0xFF)
        if (recordLength + TLS_RECORD_HEADER_SIZE != length) return null
        if (data[offset + TLS_RECORD_HEADER_SIZE] != HANDSHAKE_TYPE_CLIENT_HELLO) return null

        val payloadOffset = offset + TLS_RECORD_HEADER_SIZE
        val splitPoint = findSniHostnameMidpoint(data, payloadOffset, recordLength)
            ?: fallbackFragmentSize.coerceIn(5, (recordLength / 2).coerceAtLeast(1))

        if (splitPoint <= 0 || splitPoint >= recordLength) return null

        val major = data[offset + 1]
        val minor = data[offset + 2]
        val firstRecord = buildTlsRecord(major, minor, data, payloadOffset, splitPoint)
        val secondRecord = buildTlsRecord(
            major = major,
            minor = minor,
            payload = data,
            payloadOffset = payloadOffset + splitPoint,
            payloadLength = recordLength - splitPoint,
        )
        return listOf(firstRecord, secondRecord)
    }

    private fun buildTlsRecord(
        major: Byte,
        minor: Byte,
        payload: ByteArray,
        payloadOffset: Int,
        payloadLength: Int,
    ): ByteArray {
        val out = ByteArray(TLS_RECORD_HEADER_SIZE + payloadLength)
        out[0] = TLS_CONTENT_TYPE_HANDSHAKE
        out[1] = major
        out[2] = minor
        out[3] = ((payloadLength ushr 8) and 0xFF).toByte()
        out[4] = (payloadLength and 0xFF).toByte()
        System.arraycopy(payload, payloadOffset, out, TLS_RECORD_HEADER_SIZE, payloadLength)
        return out
    }

    private fun findSniHostnameMidpoint(
        data: ByteArray,
        payloadOffset: Int,
        payloadLength: Int,
    ): Int? {
        val payloadEnd = payloadOffset + payloadLength
        var cursor = payloadOffset + 4 + 2 + 32
        if (cursor >= payloadEnd) return null

        val sessionIdLen = data[cursor].toInt() and 0xFF
        cursor += 1 + sessionIdLen
        if (cursor + 2 > payloadEnd) return null

        val cipherSuitesLen = readUInt16(data, cursor)
        cursor += 2 + cipherSuitesLen
        if (cursor + 1 > payloadEnd) return null

        val compressionLen = data[cursor].toInt() and 0xFF
        cursor += 1 + compressionLen
        if (cursor + 2 > payloadEnd) return null

        val extensionsLen = readUInt16(data, cursor)
        cursor += 2
        val extensionsEnd = (cursor + extensionsLen).coerceAtMost(payloadEnd)

        while (cursor + 4 <= extensionsEnd) {
            val extType = readUInt16(data, cursor)
            val extLen = readUInt16(data, cursor + 2)
            cursor += 4
            if (cursor + extLen > extensionsEnd) return null

            if (extType == EXT_SERVER_NAME && extLen >= 5) {
                val hostNameLen = readUInt16(data, cursor + 3)
                val hostNameStart = cursor + 5
                if (hostNameLen >= 2 && hostNameStart + hostNameLen <= cursor + extLen) {
                    val splitIndexAbsolute = hostNameStart + (hostNameLen / 2)
                    return splitIndexAbsolute - payloadOffset
                }
            }
            cursor += extLen
        }
        return null
    }

    private fun readUInt16(data: ByteArray, index: Int): Int {
        return ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)
    }
}

internal class SniFragmentingOutputStream(
    delegate: OutputStream,
    private val isEnabled: () -> Boolean,
    private val fragmentSizeProvider: () -> Int,
    private val delayMillisProvider: () -> Long,
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
) : FilterOutputStream(delegate) {

    private val fragmented = AtomicBoolean(false)

    override fun write(b: Int) {
        out.write(b)
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        if (!fragmented.get() && isEnabled()) {
            val fragments = TlsClientHelloFragmenter.splitClientHelloRecord(
                data = b,
                offset = off,
                length = len,
                fallbackFragmentSize = fragmentSizeProvider(),
            )
            if (fragments != null && fragmented.compareAndSet(false, true)) {
                val delayMillis = delayMillisProvider()
                fragments.forEachIndexed { index, fragment ->
                    out.write(fragment)
                    out.flush()
                    if (index < fragments.lastIndex && delayMillis > 0L) {
                        sleeper(delayMillis)
                    }
                }
                return
            }
        }
        out.write(b, off, len)
    }
}

private class FragmentingTcpSocket(
    private val delegate: Socket,
    private val configProvider: BypassConfigProvider,
) : Socket() {

    private val wrappedOutput: OutputStream by lazy {
        try {
            delegate.tcpNoDelay = true
        } catch (_: Exception) {
        }
        SniFragmentingOutputStream(
            delegate = delegate.getOutputStream(),
            isEnabled = { configProvider.current().sniFragmentationEnabled },
            fragmentSizeProvider = { configProvider.current().sniFragmentSizeBytes },
            delayMillisProvider = { configProvider.current().sniFragmentDelayMillis },
        )
    }

    override fun getInputStream(): InputStream = delegate.getInputStream()
    override fun getOutputStream(): OutputStream = wrappedOutput
    override fun connect(endpoint: SocketAddress?) = delegate.connect(endpoint)
    override fun connect(endpoint: SocketAddress?, timeout: Int) = delegate.connect(endpoint, timeout)
    override fun bind(bindpoint: SocketAddress?) = delegate.bind(bindpoint)
    override fun getInetAddress(): InetAddress? = delegate.inetAddress
    override fun getLocalAddress(): InetAddress = delegate.localAddress
    override fun getPort(): Int = delegate.port
    override fun getLocalPort(): Int = delegate.localPort
    override fun getRemoteSocketAddress(): SocketAddress? = delegate.remoteSocketAddress
    override fun getLocalSocketAddress(): SocketAddress? = delegate.localSocketAddress
    override fun getChannel(): SocketChannel? = delegate.channel
    override fun setTcpNoDelay(on: Boolean) { delegate.tcpNoDelay = on }
    override fun getTcpNoDelay(): Boolean = delegate.tcpNoDelay
    override fun setSoLinger(on: Boolean, linger: Int) = delegate.setSoLinger(on, linger)
    override fun getSoLinger(): Int = delegate.soLinger
    override fun sendUrgentData(data: Int) = delegate.sendUrgentData(data)
    override fun setOOBInline(on: Boolean) { delegate.oobInline = on }
    override fun getOOBInline(): Boolean = delegate.oobInline
    override fun setSoTimeout(timeout: Int) { delegate.soTimeout = timeout }
    override fun getSoTimeout(): Int = delegate.soTimeout
    override fun setSendBufferSize(size: Int) { delegate.sendBufferSize = size }
    override fun getSendBufferSize(): Int = delegate.sendBufferSize
    override fun setReceiveBufferSize(size: Int) { delegate.receiveBufferSize = size }
    override fun getReceiveBufferSize(): Int = delegate.receiveBufferSize
    override fun setKeepAlive(on: Boolean) { delegate.keepAlive = on }
    override fun getKeepAlive(): Boolean = delegate.keepAlive
    override fun setTrafficClass(tc: Int) { delegate.trafficClass = tc }
    override fun getTrafficClass(): Int = delegate.trafficClass
    override fun setReuseAddress(on: Boolean) { delegate.reuseAddress = on }
    override fun getReuseAddress(): Boolean = delegate.reuseAddress
    override fun close() = delegate.close()
    override fun shutdownInput() = delegate.shutdownInput()
    override fun shutdownOutput() = delegate.shutdownOutput()
    override fun isConnected(): Boolean = delegate.isConnected
    override fun isBound(): Boolean = delegate.isBound
    override fun isClosed(): Boolean = delegate.isClosed
    override fun isInputShutdown(): Boolean = delegate.isInputShutdown
    override fun isOutputShutdown(): Boolean = delegate.isOutputShutdown
}

class SniFragmentingSslSocketFactory(
    private val delegate: SSLSocketFactory,
    private val configProvider: BypassConfigProvider,
) : SSLSocketFactory() {

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites

    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket {
        val target = if (configProvider.current().sniFragmentationEnabled) {
            FragmentingTcpSocket(s, configProvider)
        } else {
            s
        }
        return delegate.createSocket(target, host, port, autoClose)
    }

    override fun createSocket(host: String, port: Int): Socket = delegate.createSocket(host, port)

    override fun createSocket(
        host: String,
        port: Int,
        localHost: InetAddress,
        localPort: Int,
    ): Socket = delegate.createSocket(host, port, localHost, localPort)

    override fun createSocket(host: InetAddress, port: Int): Socket = delegate.createSocket(host, port)

    override fun createSocket(
        address: InetAddress,
        port: Int,
        localAddress: InetAddress,
        localPort: Int,
    ): Socket = delegate.createSocket(address, port, localAddress, localPort)
}
