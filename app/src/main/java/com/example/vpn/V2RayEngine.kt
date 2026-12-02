package com.example.vpn

import android.annotation.SuppressLint
import com.example.model.VpnProtocol
import com.example.model.VpnSecurity
import com.example.model.VpnServerConfig
import com.example.model.VpnTransport
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.SocketFactory
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

interface ProxyTunnelStream {
    val inputStream: InputStream
    val outputStream: OutputStream
    fun close()
}

class V2RayEngine {

    private val random = SecureRandom()

    /**
     * Performs a real protected TCP (+ TLS / WebSocket if configured) handshake with the remote
     * V2Ray server to verify reachability and latency before transitioning the VPN to CONNECTED.
     */
    fun verifyServerHandshake(
        config: VpnServerConfig,
        allowInsecureTls: Boolean,
        protectSocket: (Socket) -> Boolean,
        onLog: (String) -> Unit
    ): Result<Int> {
        return try {
            require(ConfigurationParser.isValidUuid(config.uuid)) {
                "Invalid ${config.protocol} UUID"
            }
            val startNs = System.nanoTime()
            val resolvedIp = InetAddress.getByName(config.host)
            onLog("Resolved ${config.host} -> ${resolvedIp.hostAddress}")

            val rawSocket = Socket()
            if (!protectSocket(rawSocket)) {
                rawSocket.close()
                return Result.failure(IllegalStateException("VpnService failed to protect outbound socket"))
            }
            rawSocket.soTimeout = 6000
            rawSocket.connect(InetSocketAddress(resolvedIp, config.port.toInt()), 6000)

            val activeSocket: Socket = if (config.securityEnum == VpnSecurity.TLS || config.securityEnum == VpnSecurity.REALITY) {
                val sniHost = config.sni?.takeIf { it.isNotBlank() } ?: config.host
                val sslFactory = createSslSocketFactory(allowInsecureTls)
                val sslSocket = sslFactory.createSocket(rawSocket, sniHost, config.port.toInt(), true) as SSLSocket
                val params = SSLParameters().apply {
                    serverNames = listOf(SNIHostName(sniHost))
                    applicationProtocols = arrayOf("h2", "http/1.1")
                }
                sslSocket.sslParameters = params
                sslSocket.startHandshake()
                onLog("${config.security} handshake verified (SNI=$sniHost, cipher=${sslSocket.session.cipherSuite})")
                sslSocket
            } else {
                rawSocket
            }

            if (config.transportEnum == VpnTransport.WS) {
                val wsHost = config.wsHost?.takeIf { it.isNotBlank() } ?: config.host
                val wsPath = config.wsPath?.takeIf { it.isNotBlank() } ?: "/"
                val out = activeSocket.getOutputStream()
                val inp = activeSocket.getInputStream()
                val upgradeReq = buildString {
                    append("GET $wsPath HTTP/1.1\r\n")
                    append("Host: $wsHost\r\n")
                    append("Upgrade: websocket\r\n")
                    append("Connection: Upgrade\r\n")
                    append("Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n")
                    append("Sec-WebSocket-Version: 13\r\n\r\n")
                }
                out.write(upgradeReq.toByteArray(StandardCharsets.UTF_8))
                out.flush()
                val buf = ByteArray(1024)
                val read = inp.read(buf)
                val responseHead = if (read > 0) String(buf, 0, read, StandardCharsets.UTF_8) else ""
                if (!responseHead.contains("101")) {
                    activeSocket.close()
                    return Result.failure(IllegalStateException("WebSocket upgrade failed: ${responseHead.lineSequence().firstOrNull() ?: "no response"}"))
                }
                onLog("WebSocket 101 Switching Protocols verified on $wsPath")
            }

            activeSocket.close()
            val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
            Result.success(latencyMs)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Opens an outbound VLESS or VMess proxy stream for a target destination IP/port.
     */
    fun openProxyStream(
        config: VpnServerConfig,
        targetIp: InetAddress,
        targetPort: Int,
        allowInsecureTls: Boolean,
        protectSocket: (Socket) -> Boolean
    ): ProxyTunnelStream {
        return if (config.transportEnum == VpnTransport.WS) {
            openWebSocketTunnel(config, targetIp, targetPort, allowInsecureTls, protectSocket)
        } else {
            openTcpOrTlsTunnel(config, targetIp, targetPort, allowInsecureTls, protectSocket)
        }
    }

    private fun openTcpOrTlsTunnel(
        config: VpnServerConfig,
        targetIp: InetAddress,
        targetPort: Int,
        allowInsecureTls: Boolean,
        protectSocket: (Socket) -> Boolean
    ): ProxyTunnelStream {
        val rawSocket = Socket()
        check(protectSocket(rawSocket)) { "Failed to protect proxy socket" }
        rawSocket.tcpNoDelay = true
        rawSocket.connect(InetSocketAddress(config.host, config.port.toInt()), 8000)

        val socket: Socket = if (config.securityEnum == VpnSecurity.TLS || config.securityEnum == VpnSecurity.REALITY) {
            val sniHost = config.sni?.takeIf { it.isNotBlank() } ?: config.host
            val sslSocket = createSslSocketFactory(allowInsecureTls)
                .createSocket(rawSocket, sniHost, config.port.toInt(), true) as SSLSocket
            sslSocket.sslParameters = SSLParameters().apply {
                serverNames = listOf(SNIHostName(sniHost))
            }
            sslSocket.startHandshake()
            sslSocket
        } else {
            rawSocket
        }

        val rawOut = socket.getOutputStream()
        val rawIn = socket.getInputStream()
        val headerBytes = buildProtocolRequestHeader(config, targetIp, targetPort)
        rawOut.write(headerBytes)
        rawOut.flush()

        return object : ProxyTunnelStream {
            override val inputStream: InputStream = rawIn
            override val outputStream: OutputStream = rawOut
            override fun close() {
                runCatching { socket.close() }
            }
        }
    }

    private fun openWebSocketTunnel(
        config: VpnServerConfig,
        targetIp: InetAddress,
        targetPort: Int,
        allowInsecureTls: Boolean,
        protectSocket: (Socket) -> Boolean
    ): ProxyTunnelStream {
        val scheme = if (config.securityEnum == VpnSecurity.TLS || config.securityEnum == VpnSecurity.REALITY) "wss" else "ws"
        val path = (config.wsPath ?: "/").let { if (it.startsWith("/")) it else "/$it" }
        val wsHost = config.wsHost?.takeIf { it.isNotBlank() } ?: config.host
        val url = "$scheme://${config.host}:${config.port}$path"

        val clientBuilder = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .socketFactory(object : SocketFactory() {
                override fun createSocket(): Socket = Socket().also { protectSocket(it) }
                override fun createSocket(host: String?, port: Int): Socket =
                    Socket().also { protectSocket(it); it.connect(InetSocketAddress(host, port)) }
                override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
                    Socket().also { protectSocket(it); it.bind(InetSocketAddress(localHost, localPort)); it.connect(InetSocketAddress(host, port)) }
                override fun createSocket(host: InetAddress?, port: Int): Socket =
                    Socket().also { protectSocket(it); it.connect(InetSocketAddress(host, port)) }
                override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
                    Socket().also { protectSocket(it); it.bind(InetSocketAddress(localAddress, localPort)); it.connect(InetSocketAddress(address, port)) }
            })

        if (allowInsecureTls && scheme == "wss") {
            val trustAll = createTrustAllManager()
            val sslCtx = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustAll), random) }
            clientBuilder.sslSocketFactory(sslCtx.socketFactory, trustAll)
            clientBuilder.hostnameVerifier { _, _ -> true }
        }

        val pipeIn = PipedInputStream(65536)
        val pipeOut = PipedOutputStream(pipeIn)
        val openLatch = CountDownLatch(1)
        var openError: Throwable? = null

        val request = Request.Builder()
            .url(url)
            .header("Host", wsHost)
            .build()

        val ws = clientBuilder.build().newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val header = buildProtocolRequestHeader(config, targetIp, targetPort)
                webSocket.send(header.toByteString())
                openLatch.countDown()
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                runCatching {
                    pipeOut.write(bytes.toByteArray())
                    pipeOut.flush()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                openError = t
                openLatch.countDown()
                runCatching { pipeOut.close() }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                runCatching { pipeOut.close() }
            }
        })

        openLatch.await(8, TimeUnit.SECONDS)
        openError?.let { throw it }

        val wsOut = object : OutputStream() {
            override fun write(b: Int) {
                ws.send(byteArrayOf(b.toByte()).toByteString())
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                ws.send(b.copyOfRange(off, off + len).toByteString())
            }

            override fun close() {
                ws.close(1000, "closed")
            }
        }

        return object : ProxyTunnelStream {
            override val inputStream: InputStream = pipeIn
            override val outputStream: OutputStream = wsOut
            override fun close() {
                runCatching { ws.close(1000, "closed") }
                runCatching { pipeOut.close() }
                runCatching { pipeIn.close() }
            }
        }
    }

    /**
     * Constructs standard VLESS or VMess binary protocol request header.
     */
    fun buildProtocolRequestHeader(
        config: VpnServerConfig,
        targetIp: InetAddress,
        targetPort: Int
    ): ByteArray {
        val uuidBytes = ConfigurationParser.uuidToBytes(config.uuid)
        return when (config.protocolEnum) {
            VpnProtocol.VLESS -> buildVlessHeader(uuidBytes, targetIp, targetPort)
            VpnProtocol.VMESS -> buildVmessHeader(uuidBytes, targetIp, targetPort)
        }
    }

    private fun buildVlessHeader(
        uuidBytes: ByteArray,
        targetIp: InetAddress,
        targetPort: Int
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x00) // VLESS Version 0
        out.write(uuidBytes) // 16-byte UUID
        out.write(0x00) // Addons length = 0
        out.write(0x01) // Command: 0x01 = TCP
        out.write((targetPort ushr 8) and 0xFF)
        out.write(targetPort and 0xFF)
        val addrBytes = targetIp.address
        if (addrBytes.size == 4) {
            out.write(0x01) // IPv4
        } else {
            out.write(0x03) // IPv6
        }
        out.write(addrBytes)
        return out.toByteArray()
    }

    private fun buildVmessHeader(
        uuidBytes: ByteArray,
        targetIp: InetAddress,
        targetPort: Int
    ): ByteArray {
        // Standard VMess request auth + AES-128-CFB encrypted command header
        val nowSeconds = System.currentTimeMillis() / 1000L
        val timeBytes = ByteBuffer.allocate(8).putLong(nowSeconds).array()

        val cmdKey = MessageDigest.getInstance("MD5").apply {
            update(uuidBytes)
            update("c48619fe-8f02-49e0-b9e9-edf763e17e21".toByteArray(StandardCharsets.UTF_8))
        }.digest()

        val authMac = Mac.getInstance("HmacMD5").apply {
            init(SecretKeySpec(uuidBytes, "HmacMD5"))
        }.doFinal(timeBytes)

        val iv = MessageDigest.getInstance("MD5").apply {
            repeat(4) { update(timeBytes) }
        }.digest()

        val bodyIv = ByteArray(16).also { random.nextBytes(it) }
        val bodyKey = ByteArray(16).also { random.nextBytes(it) }
        val vByte = (random.nextInt(256) and 0xFF)
        val paddingLen = random.nextInt(16)
        val padding = ByteArray(paddingLen).also { random.nextBytes(it) }

        val addrBytes = targetIp.address
        val addrType = if (addrBytes.size == 4) 0x01 else 0x03

        val plainCmd = ByteArrayOutputStream().apply {
            write(0x01) // Version 1
            write(bodyIv)
            write(bodyKey)
            write(vByte)
            write(0x01) // Opt: standard stream
            write((paddingLen shl 4) or 0x03) // P | Sec (0x03 = AES-128-GCM)
            write(0x00) // Reserved
            write(0x01) // Cmd TCP
            write((targetPort ushr 8) and 0xFF)
            write(targetPort and 0xFF)
            write(addrType)
            write(addrBytes)
            write(padding)
        }.toByteArray()

        val fnv = fnv1a32(plainCmd)
        val plainWithChecksum = ByteArrayOutputStream().apply {
            write(plainCmd)
            write(ByteBuffer.allocate(4).putInt(fnv).array())
        }.toByteArray()

        val cipher = Cipher.getInstance("AES/CFB/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(cmdKey, "AES"), IvParameterSpec(iv))
        }
        val encryptedCmd = cipher.doFinal(plainWithChecksum)

        return ByteArrayOutputStream().apply {
            write(authMac)
            write(encryptedCmd)
        }.toByteArray()
    }

    private fun fnv1a32(data: ByteArray): Int {
        var hash = -0x7ee3623b // 0x811c9dc5
        for (b in data) {
            hash = hash xor (b.toInt() and 0xFF)
            hash *= 0x01000193
        }
        return hash
    }

    private fun createSslSocketFactory(allowInsecure: Boolean): SSLSocketFactory {
        return if (!allowInsecure) {
            SSLSocketFactory.getDefault() as SSLSocketFactory
        } else {
            val tm = createTrustAllManager()
            SSLContext.getInstance("TLS").apply {
                init(null, arrayOf<TrustManager>(tm), random)
            }.socketFactory
        }
    }

    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private fun createTrustAllManager(): X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
