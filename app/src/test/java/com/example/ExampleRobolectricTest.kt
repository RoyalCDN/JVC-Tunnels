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

  @Test
  fun `xray config builds trojan grpc outbound with h2 alpn`() {
    val engine = V2RayEngine()
    val server = VpnServerConfig(
      id = "srv_trojan",
      name = "Trojan gRPC",
      host = "tr.example.com",
      port = 443L,
      protocol = "TROJAN",
      transport = "GRPC",
      security = "TLS",
      uuid = "trojan-pass-123",
      wsPath = "myGrpcService",
      wsHost = "auth.example.com",
      sni = "tr.example.com"
    )
    val root = JSONObject(engine.buildXrayConfigJson(server, VpnSettingsState()))
    val outbound = root.getJSONArray("outbounds").getJSONObject(0)
    assertEquals("trojan", outbound.getString("protocol"))
    val srv = outbound.getJSONObject("settings").getJSONArray("servers").getJSONObject(0)
    assertEquals("trojan-pass-123", srv.getString("password"))

    val stream = outbound.getJSONObject("streamSettings")
    assertEquals("grpc", stream.getString("network"))
    assertEquals("myGrpcService", stream.getJSONObject("grpcSettings").getString("serviceName"))
    assertEquals("h2", stream.getJSONObject("tlsSettings").getJSONArray("alpn").getString(0))
  }

  @Test
  fun `xray config builds shadowsocks and tcp http header payload`() {
    val engine = V2RayEngine()
    val server = VpnServerConfig(
      id = "srv_ss",
      name = "SS Obfs",
      host = "ss.example.com",
      port = 8388L,
      protocol = "SHADOWSOCKS",
      transport = "TCP",
      security = "NONE",
      uuid = "ss-secret",
      method = "aes-256-gcm",
      headerType = "http",
      wsHost = "cdn.metfone.com.kh",
      wsPath = "/"
    )
    val root = JSONObject(engine.buildXrayConfigJson(server, VpnSettingsState()))
    val outbound = root.getJSONArray("outbounds").getJSONObject(0)
    assertEquals("shadowsocks", outbound.getString("protocol"))
    val srv = outbound.getJSONObject("settings").getJSONArray("servers").getJSONObject(0)
    assertEquals("aes-256-gcm", srv.getString("method"))
    assertEquals("ss-secret", srv.getString("password"))
    assertTrue(srv.getBoolean("uot"))

    val tcpHeader = outbound.getJSONObject("streamSettings")
      .getJSONObject("tcpSettings").getJSONObject("header")
    assertEquals("http", tcpHeader.getString("type"))
    val hosts = tcpHeader.getJSONObject("request").getJSONObject("headers").getJSONArray("Host")
    assertEquals("cdn.metfone.com.kh", hosts.getString(0))
  }

  @Test
  fun `xray config builds vless xhttp reality with vision flow`() {
    val engine = V2RayEngine()
    val server = VpnServerConfig(
      id = "srv_xhttp",
      name = "VLESS XHTTP Reality",
      host = "x.example.com",
      port = 443L,
      protocol = "VLESS",
      transport = "XHTTP",
      security = "REALITY",
      uuid = "550e8400-e29b-41d4-a716-446655440000",
      wsPath = "/xhttp",
      wsHost = "edge.example.com",
      sni = "www.cloudflare.com",
      publicKey = "pbk123",
      shortId = "ab12",
      flow = "xtls-rprx-vision"
    )
    val root = JSONObject(engine.buildXrayConfigJson(server, VpnSettingsState()))
    val outbound = root.getJSONArray("outbounds").getJSONObject(0)
    val user = outbound.getJSONObject("settings").getJSONArray("vnext")
      .getJSONObject(0).getJSONArray("users").getJSONObject(0)
    assertEquals("xtls-rprx-vision", user.getString("flow"))

    val stream = outbound.getJSONObject("streamSettings")
    assertEquals("xhttp", stream.getString("network"))
    assertEquals("/xhttp", stream.getJSONObject("xhttpSettings").getString("path"))
    assertEquals("reality", stream.getString("security"))
    assertEquals("pbk123", stream.getJSONObject("realitySettings").getString("publicKey"))
  }

  @Test
  fun `xray config builds socks and http outbounds plus fakeDns and route modes`() {
    val engine = V2RayEngine()
    val socksServer = VpnServerConfig(
      id = "srv_socks",
      name = "SOCKS5",
      host = "198.51.100.20",
      port = 1080L,
      protocol = "SOCKS",
      transport = "TCP",
      security = "NONE",
      method = "suser",
      uuid = "spass"
    )
    val customSettings = VpnSettingsState(
      localSocksPort = 11808,
      localHttpPort = 11809,
      fakeDnsEnabled = true,
      routeMode = com.example.model.RouteMode.GLOBAL.key,
      logLevel = "info"
    )
    val socksRoot = JSONObject(engine.buildXrayConfigJson(socksServer, customSettings))
    assertEquals("info", socksRoot.getJSONObject("log").getString("loglevel"))
    assertEquals(11808, socksRoot.getJSONArray("inbounds").getJSONObject(0).getInt("port"))
    assertEquals(11809, socksRoot.getJSONArray("inbounds").getJSONObject(1).getInt("port"))
    assertTrue(socksRoot.has("fakedns"))

    val socksOut = socksRoot.getJSONArray("outbounds").getJSONObject(0)
    assertEquals("socks", socksOut.getString("protocol"))
    val socksSrv = socksOut.getJSONObject("settings").getJSONArray("servers").getJSONObject(0)
    assertEquals("198.51.100.20", socksSrv.getString("address"))
    assertEquals(1080, socksSrv.getInt("port"))
    assertEquals("suser", socksSrv.getJSONArray("users").getJSONObject(0).getString("user"))

    val globalRules = socksRoot.getJSONObject("routing").getJSONArray("rules")
    assertEquals("proxy", globalRules.getJSONObject(globalRules.length() - 1).getString("outboundTag"))

    val httpServer = socksServer.copy(id = "srv_http", protocol = "HTTP", port = 8080L, method = null, uuid = "")
    val directRoot = JSONObject(engine.buildXrayConfigJson(httpServer, customSettings.copy(routeMode = com.example.model.RouteMode.DIRECT.key)))
    val httpOut = directRoot.getJSONArray("outbounds").getJSONObject(0)
    assertEquals("http", httpOut.getString("protocol"))
    assertEquals("direct", directRoot.getJSONObject("routing").getJSONArray("rules").getJSONObject(1).getString("outboundTag"))
  }
}
