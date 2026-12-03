package com.example.vpn

import com.example.model.ConfigSourceType
import com.example.model.VpnProtocol
import com.example.model.VpnSecurity
import com.example.model.VpnServerConfig
import com.example.model.VpnTransport
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

object ConfigurationParser {

    fun parseBatch(
        rawContent: String,
        sourceType: ConfigSourceType,
        defaultCarrierGroup: String = "Other",
        defaultFolderId: String = "other"
    ): List<VpnServerConfig> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return emptyList()

        val decodedLines = if (!trimmed.contains("://")) {
            val maybeDecoded = decodeBase64Flexible(trimmed)
            if (maybeDecoded.contains("://")) maybeDecoded.lines() else trimmed.lines()
        } else {
            trimmed.lines()
        }

        return decodedLines
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { line ->
                parseSingleUri(
                    uri = line,
                    sourceType = sourceType,
                    defaultCarrierGroup = defaultCarrierGroup,
                    defaultFolderId = defaultFolderId
                )
            }
    }

    fun parseSingleUri(
        uri: String,
        sourceType: ConfigSourceType,
        defaultCarrierGroup: String = "Other",
        defaultFolderId: String = "other"
    ): VpnServerConfig? {
        val clean = uri.trim()
        return when {
            clean.startsWith("vless://", ignoreCase = true) ->
                parseVless(clean, sourceType, defaultCarrierGroup, defaultFolderId)
            clean.startsWith("vmess://", ignoreCase = true) ->
                parseVmess(clean, sourceType, defaultCarrierGroup, defaultFolderId)
            clean.startsWith("trojan://", ignoreCase = true) ->
                parseTrojan(clean, sourceType, defaultCarrierGroup, defaultFolderId)
            clean.startsWith("ss://", ignoreCase = true) ->
                parseShadowsocks(clean, sourceType, defaultCarrierGroup, defaultFolderId)
            clean.startsWith("socks://", ignoreCase = true) || clean.startsWith("socks5://", ignoreCase = true) ->
                parseSocks(clean, sourceType, defaultCarrierGroup, defaultFolderId)
            clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true) ->
                parseHttpProxy(clean, sourceType, defaultCarrierGroup, defaultFolderId)
            else -> null
        }
    }

    private fun parseVless(
        rawUri: String,
        sourceType: ConfigSourceType,
        defaultCarrierGroup: String,
        defaultFolderId: String
    ): VpnServerConfig? {
        return try {
            val parts = splitUriParts(rawUri.substringAfter("://"))
            val uuid = urlDecode(parts.userInfo.orEmpty()).trim()
            val (host, port) = parseHostPort(parts.hostPort, 443)
            if (host.isEmpty() || port !in 1..65535 || !isValidUuid(uuid)) return null

            val query = parseQueryParams(parts.rawQuery)
            val fragmentName = parts.rawFragment?.let { urlDecode(it) }?.takeIf { it.isNotBlank() }
                ?: "$host:$port"
            val transport = VpnTransport.fromRaw(query["type"])
            val security = parseSecurityParam(query["security"])

            val sni = query["sni"]?.takeIf { it.isNotBlank() }
            val wsHost = (query["host"] ?: query["authority"])?.takeIf { it.isNotBlank() }
            val wsPath = (query["path"] ?: query["serviceName"])?.takeIf { it.isNotBlank() }
            val pbk = query["pbk"]?.takeIf { it.isNotBlank() }
            val sid = query["sid"]?.takeIf { it.isNotBlank() }
            val flow = query["flow"]?.takeIf { it.isNotBlank() }
            val headerType = query["headerType"]?.takeIf { it.isNotBlank() && !it.equals("none", true) }
            val encryption = query["encryption"]?.takeIf { it.isNotBlank() && !it.equals("none", true) }
            val carrier = inferCarrierGroup(fragmentName, defaultCarrierGroup)
            val folderId = inferFolderId(carrier, defaultFolderId)

            VpnServerConfig(
                id = "cfg_${UUID.randomUUID().toString().take(12)}",
                name = fragmentName.take(80),
                folderId = folderId,
                carrierGroup = carrier,
                countryCode = inferCountryCode(fragmentName),
                host = host.take(255),
                port = port.toLong(),
                protocol = VpnProtocol.VLESS.name,
                transport = transport.name,
                security = security.name,
                uuid = uuid,
                alterId = 0L,
                wsPath = wsPath?.take(200),
                wsHost = wsHost?.take(255),
                sni = sni?.take(255),
                publicKey = pbk?.take(128),
                shortId = sid?.take(32),
                flow = flow?.take(64),
                method = encryption?.take(64),
                headerType = headerType?.take(32),
                tier = "free",
                enabled = true,
                favorite = false,
                sourceType = sourceType.name
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseVmess(
        rawUri: String,
        sourceType: ConfigSourceType,
        defaultCarrierGroup: String,
        defaultFolderId: String
    ): VpnServerConfig? {
        val body = rawUri.removePrefix("vmess://").removePrefix("VMESS://").trim()
        // Try v2rayN Base64 JSON first
        try {
            val jsonStr = decodeBase64Flexible(body)
            if (jsonStr.trimStart().startsWith("{")) {
                val obj = parseFlatJsonObject(jsonStr)
                val host = obj["add"]?.trim().orEmpty()
                val port = obj["port"]?.toIntOrNull() ?: 443
                val uuid = obj["id"]?.trim().orEmpty()
                if (host.isEmpty() || port !in 1..65535 || !isValidUuid(uuid)) return null

                val ps = obj["ps"]?.trim().orEmpty().ifEmpty { "$host:$port" }
                val aid = obj["aid"]?.toIntOrNull() ?: 0
                val transport = VpnTransport.fromRaw(obj["net"])
                val security = parseSecurityParam(obj["tls"])
                val sni = obj["sni"]?.takeIf { it.isNotBlank() }
                val wsHost = obj["host"]?.takeIf { it.isNotBlank() }
                val wsPath = obj["path"]?.takeIf { it.isNotBlank() }
                val headerType = obj["type"]?.takeIf { it.isNotBlank() && !it.equals("none", true) }
                val method = obj["scy"]?.takeIf { it.isNotBlank() }
                val carrier = inferCarrierGroup(ps, defaultCarrierGroup)
                val folderId = inferFolderId(carrier, defaultFolderId)

                return VpnServerConfig(
                    id = "cfg_${UUID.randomUUID().toString().take(12)}",
                    name = ps.take(80),
                    folderId = folderId,
                    carrierGroup = carrier,
                    countryCode = inferCountryCode(ps),
                    host = host.take(255),
                    port = port.toLong(),
                    protocol = VpnProtocol.VMESS.name,
                    transport = transport.name,
                    security = security.name,
                    uuid = uuid,
                    alterId = aid.coerceIn(0, 64).toLong(),
                    wsPath = wsPath?.take(200),
                    wsHost = wsHost?.take(255),
                    sni = sni?.take(255),
                    method = method?.take(64),
                    headerType = headerType?.take(32),
                    tier = "free",
                    enabled = true,
                    favorite = false,
                    sourceType = sourceType.name
                )
            }
        } catch (_: Exception) {
            // Fall through to URI format
        }

        // Try vmess://uuid@host:port?type=ws&security=tls#name
        return try {
            val parts = splitUriParts(rawUri.substringAfter("://"))
            val uuid = urlDecode(parts.userInfo.orEmpty()).trim()
            val (host, port) = parseHostPort(parts.hostPort, 443)
            if (host.isEmpty() || port !in 1..65535 || !isValidUuid(uuid)) return null
            val query = parseQueryParams(parts.rawQuery)
            val fragmentName = parts.rawFragment?.let { urlDecode(it) }?.takeIf { it.isNotBlank() }
                ?: "$host:$port"
            val transport = VpnTransport.fromRaw(query["type"])
            val security = parseSecurityParam(query["security"])
            val carrier = inferCarrierGroup(fragmentName, defaultCarrierGroup)
            val folderId = inferFolderId(carrier, defaultFolderId)

            VpnServerConfig(
                id = "cfg_${UUID.randomUUID().toString().take(12)}",
                name = fragmentName.take(80),
                folderId = folderId,
                carrierGroup = carrier,
                countryCode = inferCountryCode(fragmentName),
                host = host.take(255),
                port = port.toLong(),
                protocol = VpnProtocol.VMESS.name,
                transport = transport.name,
                security = security.name,
                uuid = uuid,
                alterId = (query["aid"]?.toIntOrNull() ?: 0).coerceIn(0, 64).toLong(),
                wsPath = (query["path"] ?: query["serviceName"])?.takeIf { it.isNotBlank() }?.take(200),
                wsHost = (query["host"] ?: query["authority"])?.takeIf { it.isNotBlank() }?.take(255),
                sni = query["sni"]?.takeIf { it.isNotBlank() }?.take(255),
                headerType = query["headerType"]?.takeIf { it.isNotBlank() && !it.equals("none", true) }?.take(32),
                tier = "free",
                enabled = true,
                favorite = false,
                sourceType = sourceType.name
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseTrojan(
        rawUri: String,
        sourceType: ConfigSourceType,
        defaultCarrierGroup: String,
        defaultFolderId: String
    ): VpnServerConfig? {
        return try {
            val parts = splitUriParts(rawUri.substringAfter("://"))
            val password = urlDecode(parts.userInfo.orEmpty()).trim()
            val (host, port) = parseHostPort(parts.hostPort, 443)
            if (host.isEmpty() || port !in 1..65535 || password.isEmpty()) return null

            val query = parseQueryParams(parts.rawQuery)
            val fragmentName = parts.rawFragment?.let { urlDecode(it) }?.takeIf { it.isNotBlank() }
                ?: "$host:$port"
            val transport = VpnTransport.fromRaw(query["type"])
            // Trojan uses TLS by default when `security` query param is omitted
            val securityRaw = query["security"]
            val security = if (securityRaw.isNullOrBlank()) VpnSecurity.TLS else parseSecurityParam(securityRaw)

            val sni = (query["sni"] ?: query["peer"])?.takeIf { it.isNotBlank() }
            val wsHost = (query["host"] ?: query["authority"])?.takeIf { it.isNotBlank() }
            val wsPath = (query["path"] ?: query["serviceName"])?.takeIf { it.isNotBlank() }
            val pbk = query["pbk"]?.takeIf { it.isNotBlank() }
            val sid = query["sid"]?.takeIf { it.isNotBlank() }
            val flow = query["flow"]?.takeIf { it.isNotBlank() }
            val headerType = query["headerType"]?.takeIf { it.isNotBlank() && !it.equals("none", true) }
            val carrier = inferCarrierGroup(fragmentName, defaultCarrierGroup)
            val folderId = inferFolderId(carrier, defaultFolderId)

            VpnServerConfig(
                id = "cfg_${UUID.randomUUID().toString().take(12)}",
                name = fragmentName.take(80),
                folderId = folderId,
                carrierGroup = carrier,
                countryCode = inferCountryCode(fragmentName),
                host = host.take(255),
                port = port.toLong(),
                protocol = VpnProtocol.TROJAN.name,
                transport = transport.name,
                security = security.name,
                uuid = password.take(128),
                alterId = 0L,
                wsPath = wsPath?.take(200),
                wsHost = wsHost?.take(255),
                sni = sni?.take(255),
                publicKey = pbk?.take(128),
                shortId = sid?.take(32),
                flow = flow?.take(64),
                headerType = headerType?.take(32),
                tier = "free",
                enabled = true,
                favorite = false,
                sourceType = sourceType.name
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseShadowsocks(
        rawUri: String,
        sourceType: ConfigSourceType,
        defaultCarrierGroup: String,
        defaultFolderId: String
    ): VpnServerConfig? {
        return try {
            val parts = splitUriParts(rawUri.substringAfter("://"))
            val fragmentName = parts.rawFragment?.let { urlDecode(it) }?.takeIf { it.isNotBlank() }
            val query = parseQueryParams(parts.rawQuery)

            val method: String
            val password: String
            val host: String
            val port: Int

            if (!parts.userInfo.isNullOrBlank()) {
                // SIP002 format: ss://base64(method:password)@host:port or ss://method:password@host:port
                val rawUser = urlDecode(parts.userInfo).trim()
                val decodedUser = if (rawUser.contains(':')) rawUser else decodeBase64Flexible(rawUser)
                val colonIdx = decodedUser.indexOf(':')
                if (colonIdx <= 0) return null
                method = decodedUser.substring(0, colonIdx).trim()
                password = decodedUser.substring(colonIdx + 1)
                val hp = parseHostPort(parts.hostPort, 8388)
                host = hp.first
                port = hp.second
            } else {
                // Legacy format: ss://base64(method:password@host:port)
                val decodedAll = decodeBase64Flexible(parts.hostPort)
                val atIdx = decodedAll.lastIndexOf('@')
                if (atIdx <= 0) return null
                val userPart = decodedAll.substring(0, atIdx)
                val hostPortPart = decodedAll.substring(atIdx + 1)
                val colonIdx = userPart.indexOf(':')
                if (colonIdx <= 0) return null
                method = userPart.substring(0, colonIdx).trim()
                password = userPart.substring(colonIdx + 1)
                val hp = parseHostPort(hostPortPart, 8388)
                host = hp.first
                port = hp.second
            }

            if (host.isEmpty() || port !in 1..65535 || method.isEmpty() || password.isEmpty()) return null

            var transport = VpnTransport.fromRaw(query["type"])
            var security = parseSecurityParam(query["security"])
            var wsHost = query["host"]?.takeIf { it.isNotBlank() }
            var wsPath = query["path"]?.takeIf { it.isNotBlank() }
            var headerType = query["headerType"]?.takeIf { it.isNotBlank() && !it.equals("none", true) }
            val sni = query["sni"]?.takeIf { it.isNotBlank() }

            // Handle SIP003 plugin parameter (e.g. v2ray-plugin or obfs-local)
            val pluginRaw = query["plugin"]
            if (!pluginRaw.isNullOrBlank()) {
                val tokens = pluginRaw.split(';').map { it.trim() }
                val pluginName = tokens.firstOrNull().orEmpty().lowercase()
                val pluginOpts = tokens.drop(1).mapNotNull { seg ->
                    val idx = seg.indexOf('=')
                    if (idx > 0) seg.substring(0, idx) to seg.substring(idx + 1) else seg to "true"
                }.toMap()
                when {
                    "obfs" in pluginName && pluginOpts["obfs"].equals("http", ignoreCase = true) -> {
                        transport = VpnTransport.TCP
                        headerType = "http"
                        wsHost = wsHost ?: pluginOpts["obfs-host"]?.takeIf { it.isNotBlank() }
                    }
                    "v2ray" in pluginName || "xray" in pluginName -> {
                        transport = VpnTransport.WS
                        if (pluginOpts.containsKey("tls")) security = VpnSecurity.TLS
                        wsHost = wsHost ?: pluginOpts["host"]?.takeIf { it.isNotBlank() }
                        wsPath = wsPath ?: pluginOpts["path"]?.takeIf { it.isNotBlank() }
                    }
                }
            }

            val displayName = fragmentName ?: "$host:$port"
            val carrier = inferCarrierGroup(displayName, defaultCarrierGroup)
            val folderId = inferFolderId(carrier, defaultFolderId)

            VpnServerConfig(
                id = "cfg_${UUID.randomUUID().toString().take(12)}",
                name = displayName.take(80),
                folderId = folderId,
                carrierGroup = carrier,
                countryCode = inferCountryCode(displayName),
                host = host.take(255),
                port = port.toLong(),
                protocol = VpnProtocol.SHADOWSOCKS.name,
                transport = transport.name,
                security = security.name,
                uuid = password.take(128),
                alterId = 0L,
                wsPath = wsPath?.take(200),
                wsHost = wsHost?.take(255),
                sni = sni?.take(255),
                method = method.take(64),
                headerType = headerType?.take(32),
                tier = "free",
                enabled = true,
                favorite = false,
                sourceType = sourceType.name
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseSocks(
        rawUri: String,
        sourceType: ConfigSourceType,
        defaultCarrierGroup: String,
        defaultFolderId: String
    ): VpnServerConfig? {
        return try {
            val parts = splitUriParts(rawUri.substringAfter("://"))
            val fragmentName = parts.rawFragment?.let { urlDecode(it) }?.takeIf { it.isNotBlank() }

            var username: String? = null
            var password: String? = null
            var host: String
            var port: Int

            if (!parts.userInfo.isNullOrBlank()) {
                val rawUser = urlDecode(parts.userInfo).trim()
                val decodedUser = if (rawUser.contains(':')) rawUser else decodeBase64Flexible(rawUser)
                val colonIdx = decodedUser.indexOf(':')
                if (colonIdx >= 0) {
                    username = decodedUser.substring(0, colonIdx).trim().ifBlank { null }
                    password = decodedUser.substring(colonIdx + 1).ifBlank { null }
                } else {
                    username = decodedUser.trim().ifBlank { null }
                }
                val hp = parseHostPort(parts.hostPort, 1080)
                host = hp.first
                port = hp.second
            } else {
                val decodedAll = if (!parts.hostPort.contains(':')) decodeBase64Flexible(parts.hostPort) else ""
                if (decodedAll.contains('@')) {
                    val atIdx = decodedAll.lastIndexOf('@')
                    val userPart = decodedAll.substring(0, atIdx)
                    val hostPortPart = decodedAll.substring(atIdx + 1)
                    val colonIdx = userPart.indexOf(':')
                    if (colonIdx >= 0) {
                        username = userPart.substring(0, colonIdx).trim().ifBlank { null }
                        password = userPart.substring(colonIdx + 1).ifBlank { null }
                    } else {
                        username = userPart.trim().ifBlank { null }
                    }
                    val hp = parseHostPort(hostPortPart, 1080)
                    host = hp.first
                    port = hp.second
                } else {
                    val hp = parseHostPort(parts.hostPort, 1080)
                    host = hp.first
                    port = hp.second
                }
            }

            if (host.isEmpty() || port !in 1..65535) return null
            val displayName = fragmentName ?: "$host:$port"
            val carrier = inferCarrierGroup(displayName, defaultCarrierGroup)
            val folderId = inferFolderId(carrier, defaultFolderId)

            VpnServerConfig(
                id = "cfg_${UUID.randomUUID().toString().take(12)}",
                name = displayName.take(80),
                folderId = folderId,
                carrierGroup = carrier,
                countryCode = inferCountryCode(displayName),
                host = host.take(255),
                port = port.toLong(),
                protocol = VpnProtocol.SOCKS.name,
                transport = VpnTransport.TCP.name,
                security = VpnSecurity.NONE.name,
                uuid = password.orEmpty().take(128),
                alterId = 0L,
                method = username?.take(64),
                tier = "free",
                enabled = true,
                favorite = false,
                sourceType = sourceType.name
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseHttpProxy(
        rawUri: String,
        sourceType: ConfigSourceType,
        defaultCarrierGroup: String,
        defaultFolderId: String
    ): VpnServerConfig? {
        return try {
            val isHttps = rawUri.startsWith("https://", ignoreCase = true)
            val afterScheme = rawUri.substringAfter("://")
            val parsedUri = URI(rawUri)
            val uriPath = parsedUri.path.orEmpty()
            val hasExplicitPort = parsedUri.port > 0
            // Do not misclassify plain subscription links with paths and no proxy auth/port
            if (parsedUri.userInfo.isNullOrBlank() && uriPath.isNotBlank() && uriPath != "/" && !hasExplicitPort) {
                return null
            }

            val parts = splitUriParts(afterScheme)
            val hostPortClean = parts.hostPort.substringBefore('/')
            val (host, port) = parseHostPort(hostPortClean, if (isHttps) 443 else 8080)
            if (host.isEmpty() || port !in 1..65535) return null

            var username: String? = null
            var password: String? = null
            if (!parts.userInfo.isNullOrBlank()) {
                val rawUser = urlDecode(parts.userInfo).trim()
                val colonIdx = rawUser.indexOf(':')
                if (colonIdx >= 0) {
                    username = rawUser.substring(0, colonIdx).trim().ifBlank { null }
                    password = rawUser.substring(colonIdx + 1).ifBlank { null }
                } else {
                    username = rawUser.trim().ifBlank { null }
                }
            }

            val query = parseQueryParams(parts.rawQuery)
            val fragmentName = parts.rawFragment?.let { urlDecode(it) }?.takeIf { it.isNotBlank() }
                ?: "$host:$port"
            val security = if (isHttps || query["security"].equals("tls", ignoreCase = true)) {
                VpnSecurity.TLS
            } else {
                VpnSecurity.NONE
            }
            val carrier = inferCarrierGroup(fragmentName, defaultCarrierGroup)
            val folderId = inferFolderId(carrier, defaultFolderId)

            VpnServerConfig(
                id = "cfg_${UUID.randomUUID().toString().take(12)}",
                name = fragmentName.take(80),
                folderId = folderId,
                carrierGroup = carrier,
                countryCode = inferCountryCode(fragmentName),
                host = host.take(255),
                port = port.toLong(),
                protocol = VpnProtocol.HTTP.name,
                transport = VpnTransport.TCP.name,
                security = security.name,
                uuid = password.orEmpty().take(128),
                alterId = 0L,
                sni = query["sni"]?.takeIf { it.isNotBlank() }?.take(255),
                method = username?.take(64),
                tier = "free",
                enabled = true,
                favorite = false,
                sourceType = sourceType.name
            )
        } catch (_: Exception) {
            null
        }
    }

    fun buildShareUri(server: VpnServerConfig): String {
        val tLower = when (server.transportEnum) {
            VpnTransport.TCP -> "tcp"
            VpnTransport.WS -> "ws"
            VpnTransport.GRPC -> "grpc"
            VpnTransport.HTTPUPGRADE -> "httpupgrade"
            VpnTransport.XHTTP -> "xhttp"
            VpnTransport.H2 -> "http"
        }
        return when (server.protocolEnum) {
            VpnProtocol.VLESS -> {
                val params = buildList {
                    add("type=$tLower")
                    add("security=${server.security.lowercase()}")
                    if (!server.flow.isNullOrBlank()) add("flow=${urlEncode(server.flow)}")
                    if (!server.headerType.isNullOrBlank()) add("headerType=${urlEncode(server.headerType)}")
                    if (!server.sni.isNullOrBlank()) add("sni=${urlEncode(server.sni)}")
                    if (!server.wsHost.isNullOrBlank()) add("host=${urlEncode(server.wsHost)}")
                    if (!server.wsPath.isNullOrBlank()) {
                        val key = if (server.transportEnum == VpnTransport.GRPC) "serviceName" else "path"
                        add("$key=${urlEncode(server.wsPath)}")
                    }
                    if (!server.publicKey.isNullOrBlank()) add("pbk=${urlEncode(server.publicKey)}")
                    if (!server.shortId.isNullOrBlank()) add("sid=${urlEncode(server.shortId)}")
                }.joinToString("&")
                "vless://${server.uuid}@${server.host}:${server.port}?$params#${urlEncode(server.name)}"
            }
            VpnProtocol.TROJAN -> {
                val params = buildList {
                    add("type=$tLower")
                    add("security=${server.security.lowercase()}")
                    if (!server.flow.isNullOrBlank()) add("flow=${urlEncode(server.flow)}")
                    if (!server.headerType.isNullOrBlank()) add("headerType=${urlEncode(server.headerType)}")
                    if (!server.sni.isNullOrBlank()) add("sni=${urlEncode(server.sni)}")
                    if (!server.wsHost.isNullOrBlank()) add("host=${urlEncode(server.wsHost)}")
                    if (!server.wsPath.isNullOrBlank()) {
                        val key = if (server.transportEnum == VpnTransport.GRPC) "serviceName" else "path"
                        add("$key=${urlEncode(server.wsPath)}")
                    }
                    if (!server.publicKey.isNullOrBlank()) add("pbk=${urlEncode(server.publicKey)}")
                    if (!server.shortId.isNullOrBlank()) add("sid=${urlEncode(server.shortId)}")
                }.joinToString("&")
                "trojan://${urlEncode(server.uuid)}@${server.host}:${server.port}?$params#${urlEncode(server.name)}"
            }
            VpnProtocol.SHADOWSOCKS -> {
                val cipher = server.method?.takeIf { it.isNotBlank() } ?: "aes-256-gcm"
                val creds = encodeBase64("$cipher:${server.uuid}".toByteArray(StandardCharsets.UTF_8))
                "ss://$creds@${server.host}:${server.port}#${urlEncode(server.name)}"
            }
            VpnProtocol.VMESS -> {
                val json = buildString {
                    append('{')
                    appendJsonField("v", "2", true)
                    appendJsonField("ps", server.name)
                    appendJsonField("add", server.host)
                    appendJsonField("port", server.port.toString())
                    appendJsonField("id", server.uuid)
                    appendJsonField("aid", server.alterId.toString())
                    appendJsonField("scy", server.method ?: "auto")
                    appendJsonField("net", tLower)
                    appendJsonField("type", server.headerType ?: "none")
                    appendJsonField("host", server.wsHost ?: "")
                    appendJsonField("path", server.wsPath ?: "")
                    appendJsonField("tls", if (server.securityEnum == VpnSecurity.TLS) "tls" else "")
                    appendJsonField("sni", server.sni ?: "")
                    append('}')
                }
                val encoded = encodeBase64(json.toByteArray(StandardCharsets.UTF_8))
                "vmess://$encoded"
            }
            VpnProtocol.SOCKS -> {
                val user = server.method?.takeIf { it.isNotBlank() }
                val pass = server.uuid.takeIf { it.isNotBlank() }
                val authPrefix = when {
                    user != null && pass != null -> "${urlEncode(user)}:${urlEncode(pass)}@"
                    user != null -> "${urlEncode(user)}@"
                    else -> ""
                }
                "socks://$authPrefix${server.host}:${server.port}#${urlEncode(server.name)}"
            }
            VpnProtocol.HTTP -> {
                val scheme = if (server.securityEnum == VpnSecurity.TLS) "https" else "http"
                val user = server.method?.takeIf { it.isNotBlank() }
                val pass = server.uuid.takeIf { it.isNotBlank() }
                val authPrefix = when {
                    user != null && pass != null -> "${urlEncode(user)}:${urlEncode(pass)}@"
                    user != null -> "${urlEncode(user)}@"
                    else -> ""
                }
                "$scheme://$authPrefix${server.host}:${server.port}#${urlEncode(server.name)}"
            }
        }
    }

    fun isValidCredential(config: VpnServerConfig): Boolean {
        return when (config.protocolEnum) {
            VpnProtocol.VLESS, VpnProtocol.VMESS -> isValidUuid(config.uuid)
            VpnProtocol.TROJAN, VpnProtocol.SHADOWSOCKS -> config.uuid.trim().isNotEmpty()
            VpnProtocol.SOCKS, VpnProtocol.HTTP -> config.host.trim().isNotEmpty() && config.port in 1L..65535L
        }
    }

    fun validateManualConfig(
        name: String,
        host: String,
        portText: String,
        uuid: String,
        security: VpnSecurity,
        publicKey: String?,
        protocol: VpnProtocol = VpnProtocol.VLESS,
        method: String? = null
    ): String? {
        if (name.trim().isEmpty()) return "Server name is required"
        if (host.trim().isEmpty()) return "Server host or IP is required"
        val port = portText.toIntOrNull()
        if (port == null || port !in 1..65535) return "Port must be between 1 and 65535"
        when (protocol) {
            VpnProtocol.VLESS, VpnProtocol.VMESS -> {
                if (!isValidUuid(uuid.trim())) {
                    return "Valid UUID (e.g. 550e8400-e29b-41d4-a716-446655440000) is required"
                }
            }
            VpnProtocol.TROJAN -> {
                if (uuid.trim().isEmpty()) return "Trojan password is required"
            }
            VpnProtocol.SHADOWSOCKS -> {
                if (uuid.trim().isEmpty()) return "Shadowsocks password is required"
                if (method.isNullOrBlank()) return "Shadowsocks cipher method (e.g. aes-256-gcm) is required"
            }
            VpnProtocol.SOCKS, VpnProtocol.HTTP -> {
                // Username (method) and Password (uuid) are optional for SOCKS5/HTTP proxies
            }
        }
        if (security == VpnSecurity.REALITY && publicKey.isNullOrBlank()) {
            return "Reality public key (pbk) is required for Reality security"
        }
        return null
    }

    fun isValidUuid(value: String): Boolean {
        return try {
            UUID.fromString(value.trim())
            value.trim().length in 32..36
        } catch (_: Exception) {
            false
        }
    }

    fun uuidToBytes(uuid: String): ByteArray {
        val parsed = UUID.fromString(uuid.trim())
        val out = ByteArray(16)
        var msb = parsed.mostSignificantBits
        var lsb = parsed.leastSignificantBits
        for (i in 7 downTo 0) {
            out[i] = (msb and 0xFF).toByte()
            msb = msb ushr 8
        }
        for (i in 15 downTo 8) {
            out[i] = (lsb and 0xFF).toByte()
            lsb = lsb ushr 8
        }
        return out
    }

    fun encodeBase64(data: ByteArray): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = i + 1 < data.size
            val hasB2 = i + 2 < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(alphabet[(triple ushr 18) and 0x3F])
            sb.append(alphabet[(triple ushr 12) and 0x3F])
            sb.append(if (hasB1) alphabet[(triple ushr 6) and 0x3F] else '=')
            sb.append(if (hasB2) alphabet[triple and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }

    private data class UriParts(
        val userInfo: String?,
        val hostPort: String,
        val rawQuery: String?,
        val rawFragment: String?
    )

    private fun splitUriParts(afterScheme: String): UriParts {
        val hashIdx = afterScheme.indexOf('#')
        val beforeHash = if (hashIdx >= 0) afterScheme.substring(0, hashIdx) else afterScheme
        val rawFragment = if (hashIdx >= 0) afterScheme.substring(hashIdx + 1) else null

        val qIdx = beforeHash.indexOf('?')
        val authority = if (qIdx >= 0) beforeHash.substring(0, qIdx) else beforeHash
        val rawQuery = if (qIdx >= 0) beforeHash.substring(qIdx + 1) else null

        val cleanAuth = authority.trimEnd('/')
        val atIdx = cleanAuth.lastIndexOf('@')
        return if (atIdx >= 0) {
            UriParts(
                userInfo = cleanAuth.substring(0, atIdx),
                hostPort = cleanAuth.substring(atIdx + 1),
                rawQuery = rawQuery,
                rawFragment = rawFragment
            )
        } else {
            UriParts(
                userInfo = null,
                hostPort = cleanAuth,
                rawQuery = rawQuery,
                rawFragment = rawFragment
            )
        }
    }

    private fun parseHostPort(hostPort: String, defaultPort: Int): Pair<String, Int> {
        val clean = hostPort.trim().trimEnd('/')
        if (clean.startsWith("[")) {
            val endBracket = clean.indexOf(']')
            if (endBracket > 0) {
                val host = clean.substring(1, endBracket).trim()
                val rest = clean.substring(endBracket + 1)
                val port = if (rest.startsWith(":")) rest.substring(1).toIntOrNull() ?: defaultPort else defaultPort
                return host to port
            }
        }
        val colonIdx = clean.lastIndexOf(':')
        return if (colonIdx > 0) {
            val host = clean.substring(0, colonIdx).trim()
            val port = clean.substring(colonIdx + 1).toIntOrNull() ?: defaultPort
            host to port
        } else {
            clean to defaultPort
        }
    }

    private fun parseSecurityParam(raw: String?): VpnSecurity {
        return when (raw?.trim()?.uppercase()) {
            "TLS", "XTLS" -> VpnSecurity.TLS
            "REALITY" -> VpnSecurity.REALITY
            else -> VpnSecurity.NONE
        }
    }

    private fun decodeBase64Flexible(input: String): String {
        val cleaned = input.replace('-', '+').replace('_', '/').replace("\\s+".toRegex(), "")
        val padLen = (4 - (cleaned.length % 4)) % 4
        val padded = cleaned + "=".repeat(padLen)
        val out = ArrayList<Byte>((padded.length * 3) / 4)
        var i = 0
        while (i + 3 < padded.length) {
            val c0 = base64Val(padded[i])
            val c1 = base64Val(padded[i + 1])
            if (c0 < 0 || c1 < 0) break
            val p2 = padded[i + 2]
            val p3 = padded[i + 3]
            val c2 = if (p2 == '=') 0 else base64Val(p2).coerceAtLeast(0)
            val c3 = if (p3 == '=') 0 else base64Val(p3).coerceAtLeast(0)
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            out.add(((triple ushr 16) and 0xFF).toByte())
            if (p2 != '=') out.add(((triple ushr 8) and 0xFF).toByte())
            if (p3 != '=') out.add((triple and 0xFF).toByte())
            i += 4
        }
        return String(out.toByteArray(), StandardCharsets.UTF_8)
    }

    private fun base64Val(c: Char): Int = when (c) {
        in 'A'..'Z' -> c.code - 'A'.code
        in 'a'..'z' -> c.code - 'a'.code + 26
        in '0'..'9' -> c.code - '0'.code + 52
        '+' -> 62
        '/' -> 63
        else -> -1
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = urlDecode(pair.substring(0, idx))
                val v = urlDecode(pair.substring(idx + 1))
                result[k] = v
            }
        }
        return result
    }

    private fun parseFlatJsonObject(json: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        var i = json.indexOf('{')
        if (i < 0) return result
        i++
        val n = json.length

        fun skipWs() {
            while (i < n && (json[i].isWhitespace() || json[i] == ',')) i++
        }

        fun readString(): String {
            i++ // skip opening quote
            val sb = StringBuilder()
            while (i < n) {
                val c = json[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' && i < n -> {
                        val esc = json[i++]
                        when (esc) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> if (i + 4 <= n) {
                                sb.append(json.substring(i, i + 4).toInt(16).toChar())
                                i += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        while (i < n) {
            skipWs()
            if (i >= n || json[i] == '}') break
            if (json[i] != '"') {
                i++
                continue
            }
            val key = readString()
            while (i < n && json[i] != ':') i++
            if (i >= n) break
            i++ // skip ':'
            while (i < n && json[i].isWhitespace()) i++
            if (i >= n) break
            val value = if (json[i] == '"') {
                readString()
            } else {
                val start = i
                while (i < n && json[i] != ',' && json[i] != '}') i++
                json.substring(start, i).trim()
            }
            result[key] = value
        }
        return result
    }

    private fun StringBuilder.appendJsonField(key: String, value: String, first: Boolean = false) {
        if (!first) append(',')
        append('"').append(escapeJson(key)).append("\":\"").append(escapeJson(value)).append('"')
    }

    private fun escapeJson(value: String): String = buildString(value.length) {
        for (c in value) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(c)
            }
        }
    }

    private fun inferCarrierGroup(name: String, fallback: String): String {
        val lower = name.lowercase()
        return when {
            "metfone" in lower -> "Metfone"
            "cellcard" in lower -> "Cellcard"
            "smart" in lower -> "Smart"
            else -> fallback
        }
    }

    private fun inferFolderId(carrierGroup: String, fallback: String): String {
        return when (carrierGroup.lowercase()) {
            "metfone" -> "metfone"
            "cellcard" -> "cellcard"
            "smart" -> "smart"
            else -> fallback
        }
    }

    private fun inferCountryCode(name: String): String {
        val upper = name.uppercase()
        return when {
            "KH" in upper || "CAMBODIA" in upper || "PHNOM" in upper -> "KH"
            "SG" in upper || "SINGAPORE" in upper -> "SG"
            "JP" in upper || "JAPAN" in upper || "TOKYO" in upper -> "JP"
            "US" in upper || "USA" in upper -> "US"
            "HK" in upper || "HONG" in upper -> "HK"
            "TH" in upper || "THAI" in upper -> "TH"
            "VN" in upper || "VIET" in upper -> "VN"
            else -> "SG"
        }
    }

    private fun urlDecode(value: String): String =
        try { URLDecoder.decode(value, "UTF-8") } catch (_: Exception) { value }

    private fun urlEncode(value: String): String =
        try { URLEncoder.encode(value, "UTF-8") } catch (_: Exception) { value }
}
