package com.example

import com.example.model.ConfigSourceType
import com.example.model.VpnProtocol
import com.example.model.VpnSecurity
import com.example.model.VpnTransport
import com.example.vpn.ConfigurationParser
import com.example.vpn.V2RayEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.nio.charset.StandardCharsets

class ConfigurationParserTest {

    @Test
    fun parsesVlessWsTlsUriAndBuildsBinaryHeader() {
        val uri = "vless://550e8400-e29b-41d4-a716-446655440000@sg1.example.com:443?type=ws&security=tls&sni=sg1.example.com&host=cdn.example.com&path=%2Fvless#Metfone%20SG%2001"
        val parsed = ConfigurationParser.parseSingleUri(uri, ConfigSourceType.CLIPBOARD)
        assertNotNull(parsed)
        assertEquals("Metfone SG 01", parsed?.name)
        assertEquals("Metfone", parsed?.carrierGroup)
        assertEquals(VpnProtocol.VLESS, parsed?.protocolEnum)
        assertEquals(VpnTransport.WS, parsed?.transportEnum)
        assertEquals(VpnSecurity.TLS, parsed?.securityEnum)
        assertEquals("/vless", parsed?.wsPath)

        val engine = V2RayEngine()
        val header = engine.buildProtocolRequestHeader(parsed!!, InetAddress.getByName("1.1.1.1"), 443)
        assertEquals(0x00.toByte(), header[0]) // VLESS version 0
        assertTrue(header.size >= 24)
    }

    @Test
    fun parsesBase64SubscriptionBatchWithVmessAndVlessAndRoundTripsShareUri() {
        val vmessJson = """{"v":"2","ps":"Cellcard SG","add":"198.51.100.2","port":"8443","id":"11111111-1111-1111-1111-111111111111","aid":"0","net":"ws","tls":"tls","sni":"cc.example.com","path":"/ws"}"""
        val vmessUri = "vmess://" + ConfigurationParser.encodeBase64(vmessJson.toByteArray(StandardCharsets.UTF_8))
        val vlessUri = "vless://22222222-2222-2222-2222-222222222222@jp.example.com:443?type=tcp&security=reality&pbk=abc123&sid=01#JP%20Reality"
        val subPayload = ConfigurationParser.encodeBase64("$vmessUri\n$vlessUri".toByteArray(StandardCharsets.UTF_8))

        val batch = ConfigurationParser.parseBatch(subPayload, ConfigSourceType.SUBSCRIPTION)
        assertEquals(2, batch.size)
        assertEquals("Cellcard SG", batch[0].name)
        assertEquals("Cellcard", batch[0].carrierGroup)
        assertEquals(VpnProtocol.VMESS, batch[0].protocolEnum)
        assertEquals("/ws", batch[0].wsPath)
        assertEquals("JP Reality", batch[1].name)
        assertEquals(VpnSecurity.REALITY, batch[1].securityEnum)

        val engine = V2RayEngine()
        val vmessHeader = engine.buildProtocolRequestHeader(batch[0], InetAddress.getByName("8.8.8.8"), 443)
        assertTrue(vmessHeader.size > 40)

        val sharedVmess = ConfigurationParser.buildShareUri(batch[0])
        val reparsed = ConfigurationParser.parseSingleUri(sharedVmess, ConfigSourceType.CLIPBOARD)
        assertEquals(batch[0].host, reparsed?.host)
        assertEquals(batch[0].uuid, reparsed?.uuid)
        assertEquals(batch[0].wsPath, reparsed?.wsPath)
    }

    @Test
    fun rejectsInvalidUuidInManualValidation() {
        val err = ConfigurationParser.validateManualConfig(
            name = "Test",
            host = "example.com",
            portText = "443",
            uuid = "not-a-uuid",
            security = VpnSecurity.TLS,
            publicKey = null
        )
        assertNotNull(err)

        val ok = ConfigurationParser.validateManualConfig(
            name = "Test",
            host = "example.com",
            portText = "443",
            uuid = "550e8400-e29b-41d4-a716-446655440000",
            security = VpnSecurity.TLS,
            publicKey = null
        )
        assertNull(ok)

        val trojanErr = ConfigurationParser.validateManualConfig(
            name = "Trojan",
            host = "example.com",
            portText = "443",
            uuid = "",
            security = VpnSecurity.TLS,
            publicKey = null,
            protocol = VpnProtocol.TROJAN
        )
        assertNotNull(trojanErr)

        val trojanOk = ConfigurationParser.validateManualConfig(
            name = "Trojan",
            host = "example.com",
            portText = "443",
            uuid = "strong-trojan-pass",
            security = VpnSecurity.TLS,
            publicKey = null,
            protocol = VpnProtocol.TROJAN
        )
        assertNull(trojanOk)

        val ssMissingCipher = ConfigurationParser.validateManualConfig(
            name = "SS",
            host = "example.com",
            portText = "8388",
            uuid = "secret-pass",
            security = VpnSecurity.NONE,
            publicKey = null,
            protocol = VpnProtocol.SHADOWSOCKS,
            method = ""
        )
        assertNotNull(ssMissingCipher)

        val ssOk = ConfigurationParser.validateManualConfig(
            name = "SS",
            host = "example.com",
            portText = "8388",
            uuid = "secret-pass",
            security = VpnSecurity.NONE,
            publicKey = null,
            protocol = VpnProtocol.SHADOWSOCKS,
            method = "aes-256-gcm"
        )
        assertNull(ssOk)
    }

    @Test
    fun parsesTrojanGrpcAndRoundTripsShareUri() {
        val uri = "trojan://mySecretPass%21@tr.example.com:443?type=grpc&serviceName=trGrpc&sni=cdn.tr.example.com#Smart%20Trojan%20SG"
        val parsed = ConfigurationParser.parseSingleUri(uri, ConfigSourceType.CLIPBOARD)
        assertNotNull(parsed)
        assertEquals(VpnProtocol.TROJAN, parsed?.protocolEnum)
        assertEquals(VpnTransport.GRPC, parsed?.transportEnum)
        assertEquals(VpnSecurity.TLS, parsed?.securityEnum)
        assertEquals("mySecretPass!", parsed?.uuid)
        assertEquals("trGrpc", parsed?.wsPath)
        assertEquals("cdn.tr.example.com", parsed?.sni)
        assertEquals("Smart", parsed?.carrierGroup)

        val shared = ConfigurationParser.buildShareUri(parsed!!)
        val reparsed = ConfigurationParser.parseSingleUri(shared, ConfigSourceType.CLIPBOARD)
        assertEquals(parsed.protocol, reparsed?.protocol)
        assertEquals(parsed.transport, reparsed?.transport)
        assertEquals(parsed.uuid, reparsed?.uuid)
        assertEquals(parsed.wsPath, reparsed?.wsPath)
    }

    @Test
    fun parsesShadowsocksSip002ObfsAndLegacyFormats() {
        val sip002Creds = ConfigurationParser.encodeBase64("chacha20-ietf-poly1305:ssPass123".toByteArray(StandardCharsets.UTF_8))
        val sip002Uri = "ss://$sip002Creds@sg-ss.example.com:8388?plugin=obfs-local%3Bobfs%3Dhttp%3Bobfs-host%3Dm.metfone.com.kh#Metfone%20SS"
        val parsedSip = ConfigurationParser.parseSingleUri(sip002Uri, ConfigSourceType.CLIPBOARD)
        assertNotNull(parsedSip)
        assertEquals(VpnProtocol.SHADOWSOCKS, parsedSip?.protocolEnum)
        assertEquals("chacha20-ietf-poly1305", parsedSip?.method)
        assertEquals("ssPass123", parsedSip?.uuid)
        assertEquals(VpnTransport.TCP, parsedSip?.transportEnum)
        assertEquals("http", parsedSip?.headerType)
        assertEquals("m.metfone.com.kh", parsedSip?.wsHost)

        val legacyPayload = ConfigurationParser.encodeBase64("aes-256-gcm:legacyPass@198.51.100.9:8443".toByteArray(StandardCharsets.UTF_8))
        val legacyUri = "ss://$legacyPayload#Legacy%20SS"
        val parsedLegacy = ConfigurationParser.parseSingleUri(legacyUri, ConfigSourceType.CLIPBOARD)
        assertNotNull(parsedLegacy)
        assertEquals(VpnProtocol.SHADOWSOCKS, parsedLegacy?.protocolEnum)
        assertEquals("aes-256-gcm", parsedLegacy?.method)
        assertEquals("legacyPass", parsedLegacy?.uuid)
        assertEquals("198.51.100.9", parsedLegacy?.host)
        assertEquals(8443L, parsedLegacy?.port)

        val shared = ConfigurationParser.buildShareUri(parsedLegacy!!)
        val reparsed = ConfigurationParser.parseSingleUri(shared, ConfigSourceType.CLIPBOARD)
        assertEquals(parsedLegacy.method, reparsed?.method)
        assertEquals(parsedLegacy.uuid, reparsed?.uuid)
    }

    @Test
    fun parsesVlessHttpUpgradeXhttpTcpHttpAndFlow() {
        val xhttpUri = "vless://550e8400-e29b-41d4-a716-446655440000@x.example.com:443?type=xhttp&security=reality&flow=xtls-rprx-vision&pbk=pubKeyXYZ&sid=ab12&path=%2Fxhttp&host=edge.example.com#XHTTP%20Node"
        val xhttpParsed = ConfigurationParser.parseSingleUri(xhttpUri, ConfigSourceType.MANUAL)
        assertEquals(VpnTransport.XHTTP, xhttpParsed?.transportEnum)
        assertEquals("xtls-rprx-vision", xhttpParsed?.flow)
        assertEquals("pubKeyXYZ", xhttpParsed?.publicKey)
        assertEquals("/xhttp", xhttpParsed?.wsPath)

        val upgradeUri = "vless://550e8400-e29b-41d4-a716-446655440000@u.example.com:80?type=httpupgrade&security=none&path=%2Fup&host=cdn.example.com#Upgrade"
        val upgradeParsed = ConfigurationParser.parseSingleUri(upgradeUri, ConfigSourceType.MANUAL)
        assertEquals(VpnTransport.HTTPUPGRADE, upgradeParsed?.transportEnum)

        val tcpHttpUri = "vless://550e8400-e29b-41d4-a716-446655440000@t.example.com:80?type=tcp&headerType=http&host=free.metfone.com.kh&path=%2F#TCP%20HTTP"
        val tcpHttpParsed = ConfigurationParser.parseSingleUri(tcpHttpUri, ConfigSourceType.MANUAL)
        assertEquals(VpnTransport.TCP, tcpHttpParsed?.transportEnum)
        assertEquals("http", tcpHttpParsed?.headerType)
        assertEquals("free.metfone.com.kh", tcpHttpParsed?.wsHost)
    }

    @Test
    fun parsesSocksAndHttpProxiesAndRoundTripsShareUri() {
        val socksUri = "socks://user1:pass%21@198.51.100.10:1080#SG%20SOCKS5"
        val socksParsed = ConfigurationParser.parseSingleUri(socksUri, ConfigSourceType.CLIPBOARD)
        assertNotNull(socksParsed)
        assertEquals(VpnProtocol.SOCKS, socksParsed?.protocolEnum)
        assertEquals("198.51.100.10", socksParsed?.host)
        assertEquals(1080L, socksParsed?.port)
        assertEquals("user1", socksParsed?.method)
        assertEquals("pass!", socksParsed?.uuid)

        val sharedSocks = ConfigurationParser.buildShareUri(socksParsed!!)
        val reparsedSocks = ConfigurationParser.parseSingleUri(sharedSocks, ConfigSourceType.CLIPBOARD)
        assertEquals(VpnProtocol.SOCKS, reparsedSocks?.protocolEnum)
        assertEquals("user1", reparsedSocks?.method)
        assertEquals("pass!", reparsedSocks?.uuid)

        val httpUri = "http://proxyUser:proxyPass@203.0.113.5:8080#HTTP%20Node"
        val httpParsed = ConfigurationParser.parseSingleUri(httpUri, ConfigSourceType.CLIPBOARD)
        assertNotNull(httpParsed)
        assertEquals(VpnProtocol.HTTP, httpParsed?.protocolEnum)
        assertEquals("203.0.113.5", httpParsed?.host)
        assertEquals(8080L, httpParsed?.port)
        assertEquals("proxyUser", httpParsed?.method)
        assertEquals("proxyPass", httpParsed?.uuid)

        val subUrlShouldNotParseAsProxy = ConfigurationParser.parseSingleUri("https://example.com/sub/feed", ConfigSourceType.CLIPBOARD)
        assertNull(subUrlShouldNotParseAsProxy)

        val socksValidation = ConfigurationParser.validateManualConfig(
            name = "My SOCKS5",
            host = "198.51.100.10",
            portText = "1080",
            uuid = "",
            security = VpnSecurity.NONE,
            publicKey = null,
            protocol = VpnProtocol.SOCKS
        )
        assertNull(socksValidation)
    }
}

