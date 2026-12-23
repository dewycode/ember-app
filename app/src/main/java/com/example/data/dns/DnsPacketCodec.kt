package com.example.data.dns

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress

/**
 * Pure-JVM RFC 1035 DNS wire-format parser/responder plus IPv4+UDP, IPv6+UDP,
 * and RFC 1035 §4.2.2 TCP length-prefixed framing helpers.
 */
object DnsPacketCodec {

    const val DNS_HEADER_SIZE = 12
    const val DNS_PORT = 53
    const val RCODE_NXDOMAIN = 3
    const val RCODE_SERVFAIL = 2
    private const val FLAG_QR = 0x8000
    private const val FLAG_TC = 0x0200
    private const val FLAG_RD = 0x0100
    private const val FLAG_RA = 0x0080

    data class DnsQuestion(
        val transactionId: Int,
        val flags: Int,
        val queryName: String,
        val queryType: Int,
        val queryClass: Int,
        val questionEndOffset: Int
    )

    data class ParsedUdpDnsPacket(
        val ipVersion: Int,
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val dnsPayload: ByteArray,
        val question: DnsQuestion?
    )

    fun parseDnsQuestion(payload: ByteArray, length: Int = payload.size): DnsQuestion? {
        if (length < DNS_HEADER_SIZE || length > payload.size) return null
        val txId = readUInt16(payload, 0)
        val flags = readUInt16(payload, 2)
        val qdCount = readUInt16(payload, 4)
        if (qdCount < 1) return null
        // Only handle standard query (QR == 0)
        if ((flags and FLAG_QR) != 0) return null

        val nameResult = readDomainName(payload, DNS_HEADER_SIZE, length) ?: return null
        val afterName = nameResult.second
        if (afterName + 4 > length) return null
        val qType = readUInt16(payload, afterName)
        val qClass = readUInt16(payload, afterName + 2)
        return DnsQuestion(
            transactionId = txId,
            flags = flags,
            queryName = nameResult.first,
            queryType = qType,
            queryClass = qClass,
            questionEndOffset = afterName + 4
        )
    }

    fun isTruncatedResponse(response: ByteArray, length: Int = response.size): Boolean {
        if (length < DNS_HEADER_SIZE || length > response.size) return false
        val flags = readUInt16(response, 2)
        return (flags and FLAG_TC) != 0
    }

    /**
     * Builds an RFC 1035 NXDOMAIN (or SERVFAIL) response mirroring the original question.
     */
    fun buildErrorResponse(query: ByteArray, question: DnsQuestion, rcode: Int = RCODE_NXDOMAIN): ByteArray {
        val qEnd = question.questionEndOffset.coerceAtMost(query.size)
        val response = ByteArray(qEnd)
        // Copy header + first question section
        System.arraycopy(query, 0, response, 0, qEnd)
        // Set QR=1, preserve RD, set RA=1, set RCODE
        val respFlags = FLAG_QR or (question.flags and FLAG_RD) or FLAG_RA or (rcode and 0x0F)
        writeUInt16(response, 2, respFlags)
        writeUInt16(response, 4, 1) // QDCOUNT = 1
        writeUInt16(response, 6, 0) // ANCOUNT = 0
        writeUInt16(response, 8, 0) // NSCOUNT = 0
        writeUInt16(response, 10, 0) // ARCOUNT = 0
        return response
    }

    /**
     * Builds an RFC 1035 NOERROR response with TC=1 so oversized UDP replies can be cleanly retried.
     */
    fun buildTruncatedResponse(query: ByteArray, question: DnsQuestion): ByteArray {
        val qEnd = question.questionEndOffset.coerceAtMost(query.size)
        val response = ByteArray(qEnd)
        System.arraycopy(query, 0, response, 0, qEnd)
        val respFlags = FLAG_QR or FLAG_TC or (question.flags and FLAG_RD) or FLAG_RA
        writeUInt16(response, 2, respFlags)
        writeUInt16(response, 4, 1)
        writeUInt16(response, 6, 0)
        writeUInt16(response, 8, 0)
        writeUInt16(response, 10, 0)
        return response
    }

    /**
     * Builds a simple standard DNS query packet (useful for unit tests and probes).
     */
    fun buildQueryPacket(transactionId: Int, domain: String, qType: Int = 1): ByteArray {
        val labels = domain.trim().trimEnd('.').lowercase().split('.').filter { it.isNotEmpty() }
        val nameLen = labels.sumOf { it.length + 1 } + 1
        val out = ByteArray(DNS_HEADER_SIZE + nameLen + 4)
        writeUInt16(out, 0, transactionId)
        writeUInt16(out, 2, FLAG_RD)
        writeUInt16(out, 4, 1)
        var pos = DNS_HEADER_SIZE
        for (label in labels) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            out[pos++] = (bytes.size and 0x3F).toByte()
            System.arraycopy(bytes, 0, out, pos, bytes.size)
            pos += bytes.size
        }
        out[pos++] = 0
        writeUInt16(out, pos, qType)
        writeUInt16(out, pos + 2, 1) // IN class
        return out
    }

    /**
     * Parses an IPv4 or IPv6 UDP packet targeting port 53. Returns null for non-DNS packets.
     */
    fun parseUdpDnsPacket(packet: ByteArray, length: Int = packet.size): ParsedUdpDnsPacket? {
        if (length < 28 || length > packet.size) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        return when (version) {
            4 -> parseIpv4UdpDns(packet, length)
            6 -> parseIpv6UdpDns(packet, length)
            else -> null
        }
    }

    private fun parseIpv4UdpDns(packet: ByteArray, length: Int): ParsedUdpDnsPacket? {
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8) return null
        val totalLen = readUInt16(packet, 2).coerceAtMost(length)
        if (totalLen < ihl + 8) return null
        val flagsAndOffset = readUInt16(packet, 6)
        if ((flagsAndOffset and 0x1FFF) != 0) return null // Ignore trailing IPv4 fragments
        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return null // UDP only

        val srcPort = readUInt16(packet, ihl)
        val dstPort = readUInt16(packet, ihl + 2)
        if (dstPort != DNS_PORT) return null

        val udpLen = readUInt16(packet, ihl + 4)
        val payloadOffset = ihl + 8
        val payloadLen = (udpLen - 8).coerceAtLeast(0).coerceAtMost(totalLen - payloadOffset)
        if (payloadLen < DNS_HEADER_SIZE) return null

        val dnsPayload = packet.copyOfRange(payloadOffset, payloadOffset + payloadLen)
        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        return ParsedUdpDnsPacket(
            ipVersion = 4,
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = srcPort,
            dstPort = dstPort,
            dnsPayload = dnsPayload,
            question = parseDnsQuestion(dnsPayload)
        )
    }

    private fun parseIpv6UdpDns(packet: ByteArray, length: Int): ParsedUdpDnsPacket? {
        if (length < 48) return null
        val nextHeader = packet[6].toInt() and 0xFF
        if (nextHeader != 17) return null // UDP only (no extension headers)
        val payloadLengthHeader = readUInt16(packet, 4)
        val totalAvailable = (40 + payloadLengthHeader).coerceAtMost(length)
        if (totalAvailable < 48) return null

        val srcPort = readUInt16(packet, 40)
        val dstPort = readUInt16(packet, 42)
        if (dstPort != DNS_PORT) return null

        val udpLen = readUInt16(packet, 44)
        val payloadLen = (udpLen - 8).coerceAtLeast(0).coerceAtMost(totalAvailable - 48)
        if (payloadLen < DNS_HEADER_SIZE) return null

        val dnsPayload = packet.copyOfRange(48, 48 + payloadLen)
        val srcIp = packet.copyOfRange(8, 24)
        val dstIp = packet.copyOfRange(24, 40)
        return ParsedUdpDnsPacket(
            ipVersion = 6,
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = srcPort,
            dstPort = dstPort,
            dnsPayload = dnsPayload,
            question = parseDnsQuestion(dnsPayload)
        )
    }

    /**
     * Wraps a DNS response payload back into a valid IPv4/IPv6 UDP reply swapping src/dst.
     */
    fun buildUdpDnsResponsePacket(request: ParsedUdpDnsPacket, dnsResponse: ByteArray): ByteArray {
        return when (request.ipVersion) {
            4 -> buildIpv4UdpPacket(
                srcIp = request.dstIp,
                dstIp = request.srcIp,
                srcPort = request.dstPort,
                dstPort = request.srcPort,
                payload = dnsResponse
            )
            6 -> buildIpv6UdpPacket(
                srcIp = request.dstIp,
                dstIp = request.srcIp,
                srcPort = request.dstPort,
                dstPort = request.srcPort,
                payload = dnsResponse
            )
            else -> throw IllegalArgumentException("Unsupported IP version: ${request.ipVersion}")
        }
    }

    fun buildIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLen = 8 + payload.size
        val totalLen = 20 + udpLen
        val packet = ByteArray(totalLen)
        packet[0] = 0x45 // IPv4, IHL=5 (20 bytes)
        packet[1] = 0x00
        writeUInt16(packet, 2, totalLen)
        writeUInt16(packet, 4, 0) // Identification
        writeUInt16(packet, 6, 0x4000) // Don't fragment
        packet[8] = 64 // TTL
        packet[9] = 17 // UDP
        System.arraycopy(srcIp, 0, packet, 12, 4)
        System.arraycopy(dstIp, 0, packet, 16, 4)
        val ipChecksum = computeIpv4HeaderChecksum(packet, 20)
        writeUInt16(packet, 10, ipChecksum)

        writeUInt16(packet, 20, srcPort)
        writeUInt16(packet, 22, dstPort)
        writeUInt16(packet, 24, udpLen)
        writeUInt16(packet, 26, 0) // Checksum filled below
        System.arraycopy(payload, 0, packet, 28, payload.size)
        val udpChecksum = computeUdpIpv4Checksum(srcIp, dstIp, packet, 20, udpLen)
        writeUInt16(packet, 26, if (udpChecksum == 0) 0xFFFF else udpChecksum)
        return packet
    }

    fun buildIpv6UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLen = 8 + payload.size
        val packet = ByteArray(40 + udpLen)
        packet[0] = 0x60 // IPv6
        writeUInt16(packet, 4, udpLen) // Payload length
        packet[6] = 17 // Next header = UDP
        packet[7] = 64 // Hop limit
        System.arraycopy(srcIp, 0, packet, 8, 16)
        System.arraycopy(dstIp, 0, packet, 24, 16)

        writeUInt16(packet, 40, srcPort)
        writeUInt16(packet, 42, dstPort)
        writeUInt16(packet, 44, udpLen)
        writeUInt16(packet, 46, 0)
        System.arraycopy(payload, 0, packet, 48, payload.size)
        val udpChecksum = computeUdpIpv6Checksum(srcIp, dstIp, packet, 40, udpLen)
        writeUInt16(packet, 46, if (udpChecksum == 0) 0xFFFF else udpChecksum)
        return packet
    }

    /**
     * Writes a length-prefixed DNS message per RFC 1035 §4.2.2 (TCP transport).
     */
    fun writeTcpDnsMessage(output: OutputStream, message: ByteArray) {
        val dos = DataOutputStream(output)
        dos.writeShort(message.size)
        dos.write(message)
        dos.flush()
    }

    /**
     * Reads a length-prefixed DNS message per RFC 1035 §4.2.2 (TCP transport).
     */
    fun readTcpDnsMessage(input: InputStream, maxSize: Int = 65_535): ByteArray? {
        return try {
            val dis = DataInputStream(input)
            val length = dis.readUnsignedShort()
            if (length < DNS_HEADER_SIZE || length > maxSize) return null
            val buffer = ByteArray(length)
            dis.readFully(buffer)
            buffer
        } catch (_: EOFException) {
            null
        }
    }

    fun formatIpAddress(bytes: ByteArray): String =
        runCatching { InetAddress.getByAddress(bytes).hostAddress.orEmpty() }.getOrDefault("")

    private fun readDomainName(buf: ByteArray, startOffset: Int, limit: Int): Pair<String, Int>? {
        val sb = StringBuilder()
        var pos = startOffset
        var endPos = -1
        var jumps = 0

        while (pos < limit) {
            val len = buf[pos].toInt() and 0xFF
            if (len == 0) {
                if (endPos == -1) endPos = pos + 1
                return sb.toString().lowercase() to endPos
            }
            if ((len and 0xC0) == 0xC0) {
                if (pos + 1 >= limit) return null
                val ptr = ((len and 0x3F) shl 8) or (buf[pos + 1].toInt() and 0xFF)
                if (ptr >= limit || ++jumps > 16) return null
                if (endPos == -1) endPos = pos + 2
                pos = ptr
                continue
            }
            if (len > 63 || pos + 1 + len > limit) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (i in 0 until len) {
                sb.append((buf[pos + 1 + i].toInt() and 0xFF).toChar())
            }
            pos += 1 + len
            if (sb.length > 255) return null
        }
        return null
    }

    private fun computeIpv4HeaderChecksum(header: ByteArray, headerLen: Int): Int {
        var sum = 0L
        var i = 0
        while (i < headerLen) {
            if (i != 10) {
                sum += readUInt16(header, i)
            }
            i += 2
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFFL) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFFL).toInt()
    }

    private fun computeUdpIpv4Checksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        packet: ByteArray,
        udpOffset: Int,
        udpLen: Int
    ): Int {
        var sum = 0L
        sum += readUInt16(srcIp, 0) + readUInt16(srcIp, 2)
        sum += readUInt16(dstIp, 0) + readUInt16(dstIp, 2)
        sum += 17L // UDP protocol
        sum += udpLen.toLong()
        return finalizeUdpChecksum(sum, packet, udpOffset, udpLen)
    }

    private fun computeUdpIpv6Checksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        packet: ByteArray,
        udpOffset: Int,
        udpLen: Int
    ): Int {
        var sum = 0L
        var i = 0
        while (i < 16) {
            sum += readUInt16(srcIp, i)
            sum += readUInt16(dstIp, i)
            i += 2
        }
        sum += udpLen.toLong()
        sum += 17L // UDP next header
        return finalizeUdpChecksum(sum, packet, udpOffset, udpLen)
    }

    private fun finalizeUdpChecksum(initialSum: Long, packet: ByteArray, udpOffset: Int, udpLen: Int): Int {
        var sum = initialSum
        var i = 0
        while (i + 1 < udpLen) {
            sum += readUInt16(packet, udpOffset + i)
            i += 2
        }
        if (i < udpLen) {
            sum += (packet[udpOffset + i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFFL) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFFL).toInt()
    }

    private fun readUInt16(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    private fun writeUInt16(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }
}
