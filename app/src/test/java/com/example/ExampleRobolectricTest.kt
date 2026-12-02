package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.VpnServerConfig
import com.example.model.VpnSettingsState
import com.example.vpn.V2RayEngine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("JVC Tunnel", appName)
  }

  @Test
  fun `xray config binds socks udp ip forces http11 alpn for ws and routes dns via dns-out`() {
    val engine = V2RayEngine()
    val server = VpnServerConfig(
      id = "srv_ws",
      name = "SG WS TLS",
      host = "sg.example.com",
      port = 443L,
      protocol = "VLESS",
      transport = "WS",
      security = "TLS",
      uuid = "550e8400-e29b-41d4-a716-446655440000",
      wsPath = "/vless",
      wsHost = "cdn.example.com",
      sni = "sg.example.com"
    )
    val root = JSONObject(engine.buildXrayConfigJson(server, VpnSettingsState()))
    val socksSettings = root.getJSONArray("inbounds").getJSONObject(0).getJSONObject("settings")
    assertEquals("127.0.0.1", socksSettings.getString("ip"))
    assertTrue(socksSettings.getBoolean("udp"))

    val tlsAlpn = root.getJSONArray("outbounds").getJSONObject(0)
      .getJSONObject("streamSettings").getJSONObject("tlsSettings").getJSONArray("alpn")
    assertEquals(1, tlsAlpn.length())
    assertEquals("http/1.1", tlsAlpn.getString(0))

    val dnsOutRule = root.getJSONObject("routing").getJSONArray("rules").getJSONObject(0)
    assertEquals("53", dnsOutRule.getString("port"))
    assertEquals("dns-out", dnsOutRule.getString("outboundTag"))

    val dnsServers = root.getJSONObject("dns").getJSONArray("servers")
    assertEquals("tcp://1.1.1.1", dnsServers.getString(0))
  }

  @Test
  fun `xray native tun fallback builds tun-in inbound`() {
    val engine = V2RayEngine()
    val server = VpnServerConfig(
      id = "srv_tcp",
      name = "SG TCP",
      host = "sg.example.com",
      port = 443L,
      protocol = "VMESS",
      transport = "TCP",
      security = "NONE",
      uuid = "550e8400-e29b-41d4-a716-446655440000"
    )
    val root = JSONObject(engine.buildXrayConfigJson(server, VpnSettingsState(), useNativeTunInbound = true))
    val inbound = root.getJSONArray("inbounds").getJSONObject(0)
    assertEquals("tun", inbound.getString("protocol"))
    assertEquals("tun-in", inbound.getString("tag"))
  }
}
