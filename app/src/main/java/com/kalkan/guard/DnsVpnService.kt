package com.kalkan.guard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class DnsVpnService : VpnService() {
    @Volatile private var tunnel: ParcelFileDescriptor? = null
    private val running = AtomicBoolean(false)
    private val prefs by lazy { getSharedPreferences(Prefs.FILE, MODE_PRIVATE) }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopFiltering()
            stopSelf()
            return START_NOT_STICKY
        }
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, notification())
        if (!running.get()) startFiltering()
        return START_STICKY
    }

    private fun startFiltering() {
        try {
            val builder = Builder()
                .setSession("Kalkan DNS koruması")
                .setMtu(1500)
                .addAddress(CLIENT_IP, 32)
                .addDnsServer(DNS_IP)
                .addRoute(DNS_IP, 32)
            prefs.getStringSet(Prefs.EXCLUDED_APPS, emptySet()).orEmpty().forEach { pkg ->
                try { builder.addDisallowedApplication(pkg) } catch (_: Exception) { }
            }
            tunnel = builder.establish()
            if (tunnel == null) throw IllegalStateException("VPN arayüzü başlatılamadı")
            running.set(true)
            prefs.edit().putBoolean(Prefs.ACTIVE, true).apply()
            KalkanWidgetProvider.refresh(this)
            thread(name = "kalkan-dns", isDaemon = true) { packetLoop() }
        } catch (e: Exception) {
            prefs.edit().putBoolean(Prefs.ACTIVE, false).putString(Prefs.LAST_ERROR, e.message ?: "VPN başlatılamadı").apply()
            KalkanWidgetProvider.refresh(this)
            stopSelf()
        }
    }

    private fun packetLoop() {
        val fd = tunnel ?: return
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buffer = ByteArray(32767)
        while (running.get()) {
            try {
                val count = input.read(buffer)
                if (count <= 0) continue
                val packet = buffer.copyOf(count)
                val parsed = parseDnsPacket(packet) ?: continue
                val domain = readQuestionName(parsed.dns, parsed.dnsOffset, parsed.dnsLength)?.lowercase(Locale.ROOT)?.trimEnd('.') ?: ""
                val decision = shouldBlock(domain)
                val response = if (decision) {
                    blockedDnsReply(parsed.dns, parsed.dnsOffset, parsed.dnsLength)
                } else {
                    upstream(parsed.dns.copyOfRange(parsed.dnsOffset, parsed.dnsOffset + parsed.dnsLength))
                        ?: blockedDnsReply(parsed.dns, parsed.dnsOffset, parsed.dnsLength, nxdomain = true)
                }
                val replyPacket = wrapIpv4Udp(
                    src = parsed.dstAddress, dst = parsed.srcAddress,
                    srcPort = 53, dstPort = parsed.srcPort, payload = response
                )
                synchronized(output) { output.write(replyPacket) }
                recordQuery(domain, decision)
            } catch (_: Exception) {
                if (!running.get()) break
            }
        }
    }

    private fun parseDnsPacket(packet: ByteArray): Parsed? {
        if (packet.size < 28 || (packet[0].toInt() ushr 4 and 0xF) != 4) return null
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || packet.size < ihl + 8 || packet[9].toInt() and 0xFF != 17) return null
        val src = packet.copyOfRange(12, 16)
        val dst = packet.copyOfRange(16, 20)
        val srcPort = u16(packet, ihl)
        val dstPort = u16(packet, ihl + 2)
        val udpLen = u16(packet, ihl + 4)
        if (!dst.contentEquals(DNS_BYTES) || dstPort != 53 || udpLen < 8 || ihl + udpLen > packet.size) return null
        return Parsed(packet, ihl + 8, udpLen - 8, src, dst, srcPort)
    }

    private fun shouldBlock(host: String): Boolean {
        if (host.isBlank()) return false
        val allow = prefs.getString(Prefs.ALLOWLIST, "").orEmpty().lines().map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (allow.any { host == it || host.endsWith(".$it") }) return false
        val custom = prefs.getString(Prefs.BLOCKLIST, "").orEmpty().lines().map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        return custom.any { host == it || host.endsWith(".$it") } || DEFAULT_BLOCKED.any { host == it || host.endsWith(".$it") }
    }

    private fun upstream(query: ByteArray): ByteArray? {
        val resolver = when (prefs.getString(Prefs.RESOLVER, "quad9")) {
            "cloudflare" -> "1.1.1.1"
            "google" -> "8.8.8.8"
            "custom" -> prefs.getString(Prefs.CUSTOM_DNS, "1.1.1.1")!!.trim()
            else -> "9.9.9.9"
        }
        return try {
            val address = InetAddress.getByName(resolver)
            DatagramSocket().use { socket ->
                if (!protect(socket)) throw IllegalStateException("DNS soketi VPN dışına çıkarılamadı")
                socket.soTimeout = 2500
                socket.send(DatagramPacket(query, query.size, address, 53))
                val data = ByteArray(4096)
                val reply = DatagramPacket(data, data.size)
                socket.receive(reply)
                data.copyOf(reply.length)
            }
        } catch (_: SocketTimeoutException) { null } catch (_: Exception) { null }
    }

    private fun recordQuery(domain: String, blocked: Boolean) {
        synchronized(PREF_LOCK) {
            val total = prefs.getLong(Prefs.TOTAL, 0L) + 1
            val blockedCount = prefs.getLong(Prefs.BLOCKED, 0L) + if (blocked) 1 else 0
            val existing = prefs.getString(Prefs.LOGS, "").orEmpty().lines().filter { it.isNotBlank() }.toMutableList()
            if (domain.isNotBlank()) existing.add(0, "${if (blocked) "ENGELLENDİ" else "İZİN VERİLDİ"}  ·  $domain")
            prefs.edit().putLong(Prefs.TOTAL, total).putLong(Prefs.BLOCKED, blockedCount)
                .putString(Prefs.LOGS, existing.take(40).joinToString("\n")).apply()
        }
    }

    private fun blockedDnsReply(packet: ByteArray, offset: Int, length: Int, nxdomain: Boolean = false): ByteArray {
        val q = packet.copyOfRange(offset, offset + length)
        if (q.size < 12) return q
        val flags = u16(q, 2)
        val recursionDesired = flags and 0x0100
        put16(q, 2, 0x8080 or recursionDesired or (if (nxdomain) 3 else 0))
        put16(q, 6, 0) // no answer records; return a valid empty A/AAAA response
        put16(q, 8, 0)
        put16(q, 10, 0)
        return q
    }

    private fun readQuestionName(bytes: ByteArray, offset: Int, length: Int): String? {
        if (length < 17 || offset + length > bytes.size) return null
        var i = offset + 12
        val end = offset + length
        val labels = mutableListOf<String>()
        while (i < end) {
            val n = bytes[i++].toInt() and 0xFF
            if (n == 0) break
            if (n > 63 || i + n > end) return null
            labels += String(bytes, i, n, Charsets.US_ASCII)
            i += n
        }
        return labels.takeIf { it.isNotEmpty() }?.joinToString(".")
    }

    private fun wrapIpv4Udp(src: ByteArray, dst: ByteArray, srcPort: Int, dstPort: Int, payload: ByteArray): ByteArray {
        val udpLength = 8 + payload.size
        val packet = ByteArray(20 + udpLength)
        packet[0] = 0x45
        put16(packet, 2, packet.size)
        packet[8] = 64
        packet[9] = 17
        System.arraycopy(src, 0, packet, 12, 4)
        System.arraycopy(dst, 0, packet, 16, 4)
        put16(packet, 10, checksum(packet, 0, 20))
        put16(packet, 20, srcPort)
        put16(packet, 22, dstPort)
        put16(packet, 24, udpLength)
        System.arraycopy(payload, 0, packet, 28, payload.size)
        // A zero UDP checksum is permitted for IPv4.
        return packet
    }

    private fun stopFiltering() {
        running.set(false)
        try { tunnel?.close() } catch (_: Exception) { }
        tunnel = null
        prefs.edit().putBoolean(Prefs.ACTIVE, false).apply()
        KalkanWidgetProvider.refresh(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() { stopFiltering(); super.onDestroy() }
    override fun onRevoke() { stopFiltering(); stopSelf(); super.onRevoke() }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Kalkan koruması", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun notification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Kalkan etkin")
            .setContentText("DNS reklam ve izleyici filtrelemesi çalışıyor")
            .setOngoing(true).build()
    }

    private fun u16(data: ByteArray, i: Int) = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
    private fun put16(data: ByteArray, i: Int, value: Int) { data[i] = (value ushr 8).toByte(); data[i + 1] = value.toByte() }
    private fun checksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        while (i < offset + length) {
            val high = data[i].toInt() and 0xFF
            val low = if (i + 1 < offset + length) data[i + 1].toInt() and 0xFF else 0
            sum += (high shl 8) or low
            i += 2
        }
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv().toInt() and 0xFFFF
    }

    private data class Parsed(val dns: ByteArray, val dnsOffset: Int, val dnsLength: Int, val srcAddress: ByteArray, val dstAddress: ByteArray, val srcPort: Int)

    companion object {
        const val ACTION_STOP = "com.kalkan.guard.STOP"
        private const val CLIENT_IP = "10.111.0.1"
        private const val DNS_IP = "10.111.0.2"
        private val DNS_BYTES = byteArrayOf(10, 111, 0, 2)
        private const val CHANNEL_ID = "kalkan_vpn"
        private const val NOTIFICATION_ID = 201
        private val PREF_LOCK = Any()
        private val DEFAULT_BLOCKED = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
            "pagead2.googlesyndication.com", "ads.youtube.com", "adnxs.com", "advertising.com",
            "adform.net", "criteo.com", "criteo.net", "taboola.com", "outbrain.com",
            "scorecardresearch.com", "app-measurement.com", "adjust.com", "branch.io",
            "unityads.unity3d.com", "vungle.com", "applovin.com", "adsrvr.org", "smartadserver.com",
            "demdex.net", "casalemedia.com", "rubiconproject.com", "openx.net", "pubmatic.com"
        )
    }
}
