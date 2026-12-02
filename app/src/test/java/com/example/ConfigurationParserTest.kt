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
    }
}
