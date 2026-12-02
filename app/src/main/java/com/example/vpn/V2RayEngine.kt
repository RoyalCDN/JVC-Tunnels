package com.example.vpn

import android.annotation.SuppressLint
import android.content.Context
import com.example.model.VpnProtocol
import com.example.model.VpnSecurity
import com.example.model.VpnServerConfig
import com.example.model.VpnSettingsState
import com.example.model.VpnTransport
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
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

    @Volatile
    private var coreController: CoreController? = null

    @Volatile
    private var envInitialized = false

    fun coreVersion(): String = runCatching { Libv2ray.checkVersionX() }.getOrDefault("Xray-core")

    fun ensureCoreEnv(context: Context) {
        if (!envInitialized) {
            runCatching {
                Libv2ray.initCoreEnv(context.filesDir.absolutePath, "")
                envInitialized = true
            }
        }
    }

    /**
     * Builds a complete Xray-core JSON configuration exposing a local SOCKS5/HTTP inbound
     * for hev-socks5-tunnel and routing outbound traffic via VLESS or VMess.
     */
    fun buildXrayConfigJson(
        config: VpnServerConfig,
        settings: VpnSettingsState,
        socksPort: Int = LOCAL_SOCKS_PORT,
        httpPort: Int = LOCAL_HTTP_PORT
    ): String {
        val logObj = JSONObject().put("loglevel", "warning")

        val statsObj = JSONObject()

        val level0 = JSONObject()
            .put("statsUserUplink", true)
            .put("statsUserDownlink", true)
        val systemPolicy = JSONObject()
            .put("statsInboundUplink", true)
            .put("statsInboundDownlink", true)
            .put("statsOutboundUplink", true)
            .put("statsOutboundDownlink", true)
        val policyObj = JSONObject()
            .put("levels", JSONObject().put("0", level0))
            .put("system", systemPolicy)

        val dnsServers = JSONArray()
            .put(settings.primaryDns.ifBlank { "1.1.1.1" })
            .put(settings.secondaryDns.ifBlank { "8.8.8.8" })
            .put("localhost")
        val dnsObj = JSONObject().put("servers", dnsServers)

        val socksSniffing = JSONObject()
            .put("enabled", true)
            .put("destOverride", JSONArray().put("http").put("tls").put("quic"))
            .put("routeOnly", false)
        val socksSettings = JSONObject()
            .put("auth", "noauth")
            .put("udp", true)
            .put("userLevel", 0)
        val socksInbound = JSONObject()
            .put("tag", "socks-in")
            .put("port", socksPort)
            .put("listen", "127.0.0.1")
            .put("protocol", "socks")
            .put("settings", socksSettings)
            .put("sniffing", socksSniffing)

        val httpInbound = JSONObject()
            .put("tag", "http-in")
            .put("port", httpPort)
            .put("listen", "127.0.0.1")
            .put("protocol", "http")
            .put("sniffing", socksSniffing)

        val inbounds = JSONArray().put(socksInbound).put(httpInbound)

        val userObj = JSONObject().put("id", config.uuid.trim())
        if (config.protocolEnum == VpnProtocol.VLESS) {
            userObj.put("encryption", "none")
        } else {
            userObj.put("alterId", config.alterId.toInt().coerceIn(0, 64))
            userObj.put("security", "auto")
        }

        val vnextEntry = JSONObject()
            .put("address", config.host.trim())
            .put("port", config.port.toInt())
            .put("users", JSONArray().put(userObj))

        val streamSettings = JSONObject()
            .put("network", if (config.transportEnum == VpnTransport.WS) "ws" else "tcp")

        val serverSni = config.sni?.takeIf { it.isNotBlank() } ?: config.host.trim()
        when (config.securityEnum) {
            VpnSecurity.TLS -> {
                streamSettings.put("security", "tls")
                val tlsSettings = JSONObject()
                    .put("serverName", serverSni)
                    .put("allowInsecure", settings.allowInsecureTls)
                    .put("fingerprint", "chrome")
                    .put("alpn", JSONArray().put("h2").put("http/1.1"))
                streamSettings.put("tlsSettings", tlsSettings)
            }
            VpnSecurity.REALITY -> {
                streamSettings.put("security", "reality")
                val realitySettings = JSONObject()
                    .put("serverName", serverSni)
                    .put("fingerprint", "chrome")
                    .put("publicKey", config.publicKey?.trim().orEmpty())
                    .put("shortId", config.shortId?.trim().orEmpty())
                    .put("spiderX", "/")
                streamSettings.put("realitySettings", realitySettings)
            }
            VpnSecurity.NONE -> {
                streamSettings.put("security", "none")
            }
        }

        if (config.transportEnum == VpnTransport.WS) {
            val wsHost = config.wsHost?.takeIf { it.isNotBlank() } ?: serverSni
            val wsPath = (config.wsPath?.takeIf { it.isNotBlank() } ?: "/").let {
                if (it.startsWith("/")) it else "/$it"
            }
            val wsSettings = JSONObject()
                .put("path", wsPath)
                .put("headers", JSONObject().put("Host", wsHost))
            streamSettings.put("wsSettings", wsSettings)
        }

        val proxyOutbound = JSONObject()
            .put("tag", "proxy")
            .put("protocol", if (config.protocolEnum == VpnProtocol.VLESS) "vless" else "vmess")
            .put("settings", JSONObject().put("vnext", JSONArray().put(vnextEntry)))
            .put("streamSettings", streamSettings)

        val directOutbound = JSONObject()
            .put("tag", "direct")
            .put("protocol", "freedom")
            .put("settings", JSONObject().put("domainStrategy", "UseIPv4"))

        val blockOutbound = JSONObject()
            .put("tag", "block")
            .put("protocol", "blackhole")
            .put("settings", JSONObject())

        val outbounds = JSONArray()
            .put(proxyOutbound)
            .put(directOutbound)
            .put(blockOutbound)

        val privateCidrs = JSONArray()
            .put("10.0.0.0/8")
            .put("127.0.0.0/8")
            .put("169.254.0.0/16")
            .put("172.16.0.0/12")
            .put("192.168.0.0/16")
            .put("::1/128")
            .put("fc00::/7")

        val privateRule = JSONObject()
            .put("type", "field")
            .put("ip", privateCidrs)
            .put("outboundTag", "direct")

        val dnsTcpRule = JSONObject()
            .put("type", "field")
            .put("port", "53")
            .put("inboundTag", JSONArray().put("socks-in").put("http-in"))
            .put("outboundTag", "proxy")

        val routingObj = JSONObject()
            .put("domainStrategy", "AsIs")
            .put("rules", JSONArray().put(privateRule).put(dnsTcpRule))

        return JSONObject()
            .put("log", logObj)
            .put("stats", statsObj)
            .put("policy", policyObj)
            .put("dns", dnsObj)
            .put("inbounds", inbounds)
            .put("outbounds", outbounds)
            .put("routing", routingObj)
            .toString()
    }

    /**
     * Starts Xray-core (`libv2ray`) with local SOCKS5/HTTP listeners for `hev-socks5-tunnel`.
     */
    fun startCore(
        context: Context,
        config: VpnServerConfig,
        settings: VpnSettingsState,
        onLog: (String) -> Unit,
        onCoreShutdown: () -> Unit = {}
    ): Result<Unit> {
        return try {
            require(ConfigurationParser.isValidUuid(config.uuid)) {
                "Invalid ${config.protocol} UUID"
            }
            stopCore()
            ensureCoreEnv(context)

            val configJson = buildXrayConfigJson(config, settings)
            val callback = object : CoreCallbackHandler {
                override fun startup(): Long {
                    onLog("Xray core started (${coreVersion()})")
                    return 0L
                }

                override fun shutdown(): Long {
                    onLog("Xray core shut down")
                    onCoreShutdown()
                    return 0L
                }

                override fun onEmitStatus(status: Long, msg: String?): Long {
                    if (!msg.isNullOrBlank()) {
                        onLog("Xray[$status]: $msg")
                    }
                    return 0L
                }
            }

            val controller = Libv2ray.newCoreController(callback)
            controller.startLoop(configJson, 0)
            coreController = controller

            // Confirm the local SOCKS5 inbound socket is accepting connections before marking connected
            val deadline = System.currentTimeMillis() + 3000L
            var ready = false
            while (System.currentTimeMillis() < deadline) {
                if (!controller.isRunning) break
                val probed = runCatching {
                    Socket().use { probe ->
                        probe.connect(InetSocketAddress("127.0.0.1", LOCAL_SOCKS_PORT), 350)
                    }
                    true
                }.getOrDefault(false)
                if (probed) {
                    ready = true
                    break
                }
                Thread.sleep(60L)
            }

            if (!ready || !controller.isRunning) {
                stopCore()
                return Result.failure(IllegalStateException("Xray core failed to open local SOCKS5 tunnel"))
            }

            Result.success(Unit)
        } catch (e: Exception) {
            stopCore()
            Result.failure(e)
        }
    }

    fun isCoreRunning(): Boolean = runCatching { coreController?.isRunning == true }.getOrDefault(false)

    fun measureCoreDelay(url: String = "https://www.gstatic.com/generate_204"): Int {
        val controller = coreController ?: return -1
        if (!controller.isRunning) return -1
        return runCatching {
            controller.measureDelay(url).toInt().coerceAtLeast(1)
        }.getOrDefault(-1)
    }

    /**
     * Queries and resets Xray outbound delta bytes for tag "proxy": returns Pair(uplinkBytes, downlinkBytes).
     */
    fun queryOutboundDeltaBytes(): Pair<Long, Long> {
        val controller = coreController ?: return 0L to 0L
        val raw = runCatching { controller.queryAllOutboundTrafficStats() }.getOrNull().orEmpty()
        if (raw.isBlank()) return 0L to 0L
        var up = 0L
        var down = 0L
        raw.split(';').forEach { entry ->
            val parts = entry.split(',')
            if (parts.size == 3 && parts[0] == "proxy") {
                val value = parts[2].toLongOrNull() ?: 0L
                when (parts[1]) {
                    "uplink" -> up += value
                    "downlink" -> down += value
                }
            }
        }
        return up to down
    }

    fun stopCore() {
        val active = coreController ?: return
        coreController = null
        runCatching {
            if (active.isRunning) active.stopLoop()
        }
    }

    /**
     * Performs a TCP (+ TLS / WebSocket if configured) handshake with the remote server
     * to verify reachability and latency before starting the tunnel.
     */
    fun verifyServerHandshake(
        config: VpnServerConfig,
        allowInsecureTls: Boolean,
        protectSocket: ((Socket) -> Boolean)?,
        onLog: (String) -> Unit
    ): Result<Int> {
        return try {
            require(ConfigurationParser.isValidUuid(config.uuid)) {
                "Invalid ${config.protocol} UUID"
            }
            val startNs = System.nanoTime()
            val resolvedIp = InetAddress.getByName(config.host.trim())
            onLog("Resolved ${config.host} -> ${resolvedIp.hostAddress}")

            val rawSocket = Socket()
            // Bind first so the OS allocates a valid native file descriptor before VpnService.protect()
            runCatching { rawSocket.bind(null) }
            if (protectSocket != null && !protectSocket(rawSocket)) {
                onLog("Pre-TUN socket check proceeding without active TUN protect")
            }
            rawSocket.soTimeout = 6000
            rawSocket.connect(InetSocketAddress(resolvedIp, config.port.toInt()), 6000)

            val activeSocket: Socket = if (config.securityEnum == VpnSecurity.TLS) {
                val sniHost = config.sni?.takeIf { it.isNotBlank() } ?: config.host.trim()
                val sslFactory = createSslSocketFactory(allowInsecureTls)
                val sslSocket = sslFactory.createSocket(rawSocket, sniHost, config.port.toInt(), true) as SSLSocket
                val params = SSLParameters().apply {
                    serverNames = listOf(SNIHostName(sniHost))
                    applicationProtocols = arrayOf("h2", "http/1.1")
                }
                sslSocket.sslParameters = params
                sslSocket.startHandshake()
                onLog("TLS handshake verified (SNI=$sniHost, cipher=${sslSocket.session.cipherSuite})")
                sslSocket
            } else {
                rawSocket
            }

            if (config.transportEnum == VpnTransport.WS && config.securityEnum != VpnSecurity.REALITY) {
                val wsHost = config.wsHost?.takeIf { it.isNotBlank() } ?: config.host.trim()
                val wsPath = (config.wsPath?.takeIf { it.isNotBlank() } ?: "/").let {
                    if (it.startsWith("/")) it else "/$it"
                }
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
                    return Result.failure(
                        IllegalStateException(
                            "WebSocket upgrade failed: ${responseHead.lineSequence().firstOrNull() ?: "no response"}"
                        )
                    )
                }
                onLog("WebSocket 101 Switching Protocols verified on $wsPath")
            } else if (config.securityEnum == VpnSecurity.REALITY) {
                onLog("TCP reachability verified for Reality endpoint ${config.host}:${config.port}")
            }

            activeSocket.close()
            val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
            Result.success(latencyMs)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Constructs standard VLESS or VMess binary protocol request header (used by unit tests & fallback).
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

    fun openProxyStream(
        config: VpnServerConfig,
        targetIp: InetAddress,
        targetPort: Int,
        allowInsecureTls: Boolean,
        protectSocket: (Socket) -> Boolean
    ): ProxyTunnelStream {
        val rawSocket = Socket()
        runCatching { rawSocket.bind(null) }
        protectSocket(rawSocket)
        rawSocket.tcpNoDelay = true
        rawSocket.connect(InetSocketAddress(config.host, config.port.toInt()), 8000)

        val socket: Socket = if (config.securityEnum == VpnSecurity.TLS) {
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
        rawOut.write(buildProtocolRequestHeader(config, targetIp, targetPort))
        rawOut.flush()

        return object : ProxyTunnelStream {
            override val inputStream: InputStream = rawIn
            override val outputStream: OutputStream = rawOut
            override fun close() {
                runCatching { socket.close() }
            }
        }
    }

    private fun buildVlessHeader(
        uuidBytes: ByteArray,
        targetIp: InetAddress,
        targetPort: Int
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x00)
        out.write(uuidBytes)
        out.write(0x00)
        out.write(0x01)
        out.write((targetPort ushr 8) and 0xFF)
        out.write(targetPort and 0xFF)
        val addrBytes = targetIp.address
        out.write(if (addrBytes.size == 4) 0x01 else 0x03)
        out.write(addrBytes)
        return out.toByteArray()
    }

    private fun buildVmessHeader(
        uuidBytes: ByteArray,
        targetIp: InetAddress,
        targetPort: Int
    ): ByteArray {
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
            write(0x01)
            write(bodyIv)
            write(bodyKey)
            write(vByte)
            write(0x01)
            write((paddingLen shl 4) or 0x03)
            write(0x00)
            write(0x01)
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
        var hash = -0x7ee3623b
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

    companion object {
        const val LOCAL_SOCKS_PORT = 10808
        const val LOCAL_HTTP_PORT = 10809
    }
}
