package com.example.vpn

import com.example.model.VpnServerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure-Kotlin user-space IPv4 TUN packet router forwarding UDP DNS queries through protected
 * DatagramSockets and relaying TCP flows through V2RayEngine (VLESS/VMess over TCP/TLS/WS).
 */
class TunPacketRouter(
    private val tunInput: FileInputStream,
    private val tunOutput: FileOutputStream,
    private val config: VpnServerConfig,
    private val primaryDns: String,
    private val allowInsecureTls: Boolean,
    private val engine: V2RayEngine,
    private val protectTcp: (Socket) -> Boolean,
    private val protectUdp: (DatagramSocket) -> Boolean,
    private val onLog: (String) -> Unit
) {
    val rxBytes = AtomicLong(0L)
    val txBytes = AtomicLong(0L)

    private data class TcpKey(
        val srcIp: Int,
        val srcPort: Int,
        val dstIp: Int,
        val dstPort: Int
    )

    private inner class TcpSession(
        val key: TcpKey,
        var clientNextSeq: Long,
        var serverSeq: Long,
        val stream: ProxyTunnelStream
    ) {
        @Volatile var closed = false
        var readerJob: Job? = null
    }

    private val tcpSessions = ConcurrentHashMap<TcpKey, TcpSession>()
    private val writeLock = Any()

    fun runLoop(scope: CoroutineScope): Job = scope.launch(Dispatchers.IO) {
        val packet = ByteArray(32768)
        while (isActive) {
            val length = try {
                tunInput.read(packet)
            } catch (_: Exception) {
                break
            }
            if (length <= 0) continue

            txBytes.addAndGet(length.toLong())
            val version = (packet[0].toInt() ushr 4) and 0x0F
            if (version != 4 || length < 20) continue

            val ihl = (packet[0].toInt() and 0x0F) * 4
            if (length < ihl) continue
            val protocol = packet[9].toInt() and 0xFF

            when (protocol) {
                17 -> handleUdpPacket(scope, packet, ihl, length)
                6 -> handleTcpPacket(scope, packet, ihl, length)
            }
        }
        closeAllSessions()
    }

    private fun handleUdpPacket(scope: CoroutineScope, packet: ByteArray, ihl: Int, totalLen: Int) {
        if (totalLen < ihl + 8) return
        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val srcPort = ((packet[ihl].toInt() and 0xFF) shl 8) or (packet[ihl + 1].toInt() and 0xFF)
        val dstPort = ((packet[ihl + 2].toInt() and 0xFF) shl 8) or (packet[ihl + 3].toInt() and 0xFF)
        val udpPayload = packet.copyOfRange(ihl + 8, totalLen)
        if (udpPayload.isEmpty()) return

        if (dstPort == 53) {
            scope.launch(Dispatchers.IO) {
                var socket: DatagramSocket? = null
                try {
                    socket = DatagramSocket()
                    if (!protectUdp(socket)) return@launch
                    socket.soTimeout = 4000
                    val dnsTarget = InetAddress.getByName(primaryDns)
                    socket.send(DatagramPacket(udpPayload, udpPayload.size, dnsTarget, 53))
                    val replyBuf = ByteArray(4096)
                    val replyPacket = DatagramPacket(replyBuf, replyBuf.size)
                    socket.receive(replyPacket)
                    val dnsReply = replyBuf.copyOf(replyPacket.length)
                    val ipReply = buildIpv4UdpPacket(dstIp, srcIp, dstPort, srcPort, dnsReply)
                    writeToTun(ipReply)
                } catch (_: Exception) {
                    // DNS timeout or unreachable
                } finally {
                    runCatching { socket?.close() }
                }
            }
        }
    }

    private fun handleTcpPacket(scope: CoroutineScope, packet: ByteArray, ihl: Int, totalLen: Int) {
        if (totalLen < ihl + 20) return
        val srcIpInt = ByteBuffer.wrap(packet, 12, 4).int
        val dstIpInt = ByteBuffer.wrap(packet, 16, 4).int
        val srcPort = ((packet[ihl].toInt() and 0xFF) shl 8) or (packet[ihl + 1].toInt() and 0xFF)
        val dstPort = ((packet[ihl + 2].toInt() and 0xFF) shl 8) or (packet[ihl + 3].toInt() and 0xFF)
        val seq = ByteBuffer.wrap(packet, ihl + 4, 4).int.toLong() and 0xFFFFFFFFL
        val dataOffset = ((packet[ihl + 12].toInt() ushr 4) and 0x0F) * 4
        val flags = packet[ihl + 13].toInt() and 0xFF
        val isSyn = (flags and 0x02) != 0
        val isFin = (flags and 0x01) != 0
        val isRst = (flags and 0x04) != 0
        val payloadStart = ihl + dataOffset
        val payloadLen = (totalLen - payloadStart).coerceAtLeast(0)

        val key = TcpKey(srcIpInt, srcPort, dstIpInt, dstPort)
        val srcIpBytes = packet.copyOfRange(12, 16)
        val dstIpBytes = packet.copyOfRange(16, 20)

        if (isRst) {
            tcpSessions.remove(key)?.let { closeSession(it) }
            return
        }

        if (isSyn && !tcpSessions.containsKey(key)) {
            scope.launch(Dispatchers.IO) {
                try {
                    val dstAddr = InetAddress.getByAddress(dstIpBytes)
                    val stream = engine.openProxyStream(
                        config = config,
                        targetIp = dstAddr,
                        targetPort = dstPort,
                        allowInsecureTls = allowInsecureTls,
                        protectSocket = protectTcp
                    )
                    val initialServerSeq = 1000L
                    val session = TcpSession(
                        key = key,
                        clientNextSeq = (seq + 1L) and 0xFFFFFFFFL,
                        serverSeq = initialServerSeq,
                        stream = stream
                    )
                    tcpSessions[key] = session

                    // Send SYN-ACK back to TUN
                    val synAck = buildIpv4TcpPacket(
                        srcIp = dstIpBytes,
                        dstIp = srcIpBytes,
                        srcPort = dstPort,
                        dstPort = srcPort,
                        seq = session.serverSeq,
                        ack = session.clientNextSeq,
                        flags = 0x12, // SYN + ACK
                        payload = ByteArray(0)
                    )
                    session.serverSeq = (session.serverSeq + 1L) and 0xFFFFFFFFL
                    writeToTun(synAck)

                    session.readerJob = scope.launch(Dispatchers.IO) {
                        val readBuf = ByteArray(8192)
                        try {
                            while (!session.closed && isActive) {
                                val read = stream.inputStream.read(readBuf)
                                if (read <= 0) break
                                val chunk = readBuf.copyOf(read)
                                val pshAck = buildIpv4TcpPacket(
                                    srcIp = dstIpBytes,
                                    dstIp = srcIpBytes,
                                    srcPort = dstPort,
                                    dstPort = srcPort,
                                    seq = session.serverSeq,
                                    ack = session.clientNextSeq,
                                    flags = 0x18, // PSH + ACK
                                    payload = chunk
                                )
                                session.serverSeq = (session.serverSeq + read.toLong()) and 0xFFFFFFFFL
                                writeToTun(pshAck)
                            }
                        } catch (_: Exception) {
                            // Upstream closed
                        } finally {
                            if (!session.closed) {
                                val finAck = buildIpv4TcpPacket(
                                    srcIp = dstIpBytes,
                                    dstIp = srcIpBytes,
                                    srcPort = dstPort,
                                    dstPort = srcPort,
                                    seq = session.serverSeq,
                                    ack = session.clientNextSeq,
                                    flags = 0x11, // FIN + ACK
                                    payload = ByteArray(0)
                                )
                                writeToTun(finAck)
                            }
                            tcpSessions.remove(key)
                            closeSession(session)
                        }
                    }
                } catch (e: Exception) {
                    onLog("TCP proxy relay error (${dstPort}): ${e.message}")
                    val rst = buildIpv4TcpPacket(
                        srcIp = dstIpBytes,
                        dstIp = srcIpBytes,
                        srcPort = dstPort,
                        dstPort = srcPort,
                        seq = 0L,
                        ack = (seq + 1L) and 0xFFFFFFFFL,
                        flags = 0x14, // RST + ACK
                        payload = ByteArray(0)
                    )
                    writeToTun(rst)
                }
            }
            return
        }

        val session = tcpSessions[key] ?: return
        if (payloadLen > 0) {
            val data = packet.copyOfRange(payloadStart, payloadStart + payloadLen)
            session.clientNextSeq = (seq + payloadLen.toLong()) and 0xFFFFFFFFL
            scope.launch(Dispatchers.IO) {
                try {
                    session.stream.outputStream.write(data)
                    session.stream.outputStream.flush()
                    val ackPkt = buildIpv4TcpPacket(
                        srcIp = dstIpBytes,
                        dstIp = srcIpBytes,
                        srcPort = dstPort,
                        dstPort = srcPort,
                        seq = session.serverSeq,
                        ack = session.clientNextSeq,
                        flags = 0x10, // ACK
                        payload = ByteArray(0)
                    )
                    writeToTun(ackPkt)
                } catch (_: Exception) {
                    tcpSessions.remove(key)
                    closeSession(session)
                }
            }
        }

        if (isFin) {
            session.clientNextSeq = (session.clientNextSeq + 1L) and 0xFFFFFFFFL
            val finAck = buildIpv4TcpPacket(
                srcIp = dstIpBytes,
                dstIp = srcIpBytes,
                srcPort = dstPort,
                dstPort = srcPort,
                seq = session.serverSeq,
                ack = session.clientNextSeq,
                flags = 0x11,
                payload = ByteArray(0)
            )
            writeToTun(finAck)
            tcpSessions.remove(key)
            closeSession(session)
        }
    }

    private fun writeToTun(packet: ByteArray) {
        synchronized(writeLock) {
            runCatching {
                tunOutput.write(packet)
                rxBytes.addAndGet(packet.size.toLong())
            }
        }
    }

    fun closeAllSessions() {
        tcpSessions.values.forEach { closeSession(it) }
        tcpSessions.clear()
    }

    private fun closeSession(session: TcpSession) {
        session.closed = true
        session.readerJob?.cancel()
        session.stream.close()
    }

    private fun buildIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val totalLen = 20 + 8 + payload.size
        val out = ByteArray(totalLen)
        out[0] = 0x45.toByte()
        out[2] = ((totalLen ushr 8) and 0xFF).toByte()
        out[3] = (totalLen and 0xFF).toByte()
        out[8] = 64
        out[9] = 17
        System.arraycopy(srcIp, 0, out, 12, 4)
        System.arraycopy(dstIp, 0, out, 16, 4)
        val ipSum = checksum(out, 0, 20)
        out[10] = ((ipSum ushr 8) and 0xFF).toByte()
        out[11] = (ipSum and 0xFF).toByte()

        val udpLen = 8 + payload.size
        out[20] = ((srcPort ushr 8) and 0xFF).toByte()
        out[21] = (srcPort and 0xFF).toByte()
        out[22] = ((dstPort ushr 8) and 0xFF).toByte()
        out[23] = (dstPort and 0xFF).toByte()
        out[24] = ((udpLen ushr 8) and 0xFF).toByte()
        out[25] = (udpLen and 0xFF).toByte()
        System.arraycopy(payload, 0, out, 28, payload.size)
        val udpSum = transportChecksum(srcIp, dstIp, 17, out, 20, udpLen)
        out[26] = ((udpSum ushr 8) and 0xFF).toByte()
        out[27] = (udpSum and 0xFF).toByte()
        return out
    }

    private fun buildIpv4TcpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        seq: Long,
        ack: Long,
        flags: Int,
        payload: ByteArray
    ): ByteArray {
        val tcpLen = 20 + payload.size
        val totalLen = 20 + tcpLen
        val out = ByteArray(totalLen)
        out[0] = 0x45.toByte()
        out[2] = ((totalLen ushr 8) and 0xFF).toByte()
        out[3] = (totalLen and 0xFF).toByte()
        out[6] = 0x40
        out[8] = 64
        out[9] = 6
        System.arraycopy(srcIp, 0, out, 12, 4)
        System.arraycopy(dstIp, 0, out, 16, 4)
        val ipSum = checksum(out, 0, 20)
        out[10] = ((ipSum ushr 8) and 0xFF).toByte()
        out[11] = (ipSum and 0xFF).toByte()

        out[20] = ((srcPort ushr 8) and 0xFF).toByte()
        out[21] = (srcPort and 0xFF).toByte()
        out[22] = ((dstPort ushr 8) and 0xFF).toByte()
        out[23] = (dstPort and 0xFF).toByte()
        ByteBuffer.wrap(out, 24, 4).putInt(seq.toInt())
        ByteBuffer.wrap(out, 28, 4).putInt(ack.toInt())
        out[32] = 0x50
        out[33] = flags.toByte()
        out[34] = 0xFF.toByte()
        out[35] = 0xFF.toByte()
        if (payload.isNotEmpty()) {
            System.arraycopy(payload, 0, out, 40, payload.size)
        }
        val tcpSum = transportChecksum(srcIp, dstIp, 6, out, 20, tcpLen)
        out[36] = ((tcpSum ushr 8) and 0xFF).toByte()
        out[37] = (tcpSum and 0xFF).toByte()
        return out
    }

    private fun checksum(buf: ByteArray, offset: Int, len: Int): Int {
        var sum = 0L
        var i = offset
        val end = offset + len
        while (i + 1 < end) {
            val word = ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) sum += (buf[i].toInt() and 0xFF) shl 8
        while ((sum ushr 16) != 0L) sum = (sum and 0xFFFF) + (sum ushr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun transportChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        proto: Int,
        buf: ByteArray,
        offset: Int,
        len: Int
    ): Int {
        var sum = 0L
        sum += ((srcIp[0].toInt() and 0xFF) shl 8) or (srcIp[1].toInt() and 0xFF)
        sum += ((srcIp[2].toInt() and 0xFF) shl 8) or (srcIp[3].toInt() and 0xFF)
        sum += ((dstIp[0].toInt() and 0xFF) shl 8) or (dstIp[1].toInt() and 0xFF)
        sum += ((dstIp[2].toInt() and 0xFF) shl 8) or (dstIp[3].toInt() and 0xFF)
        sum += proto.toLong()
        sum += len.toLong()
        var i = offset
        val end = offset + len
        while (i + 1 < end) {
            val word = ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) sum += (buf[i].toInt() and 0xFF) shl 8
        while ((sum ushr 16) != 0L) sum = (sum and 0xFFFF) + (sum ushr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }
}
