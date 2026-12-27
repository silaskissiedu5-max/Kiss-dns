package com.kisslead.kissdns

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

class KissDnsVpnService : VpnService() {
    companion object {
        const val ACTION_START = "com.kisslead.kissdns.START"
        const val ACTION_STOP = "com.kisslead.kissdns.STOP"
        private const val CHANNEL = "kiss_dns_status"
        private const val DOH_URL = "https://cloudflare-dns.com/dns-query"
        private const val MTU = 1500
    }

    private val running = AtomicBoolean(false)
    private var tun: ParcelFileDescriptor? = null
    private var worker: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopVpn()
            ACTION_START -> startVpn()
            else -> startVpn()
        }
        return START_STICKY
    }

    private fun startVpn() {
        if (running.get()) return
        createNotificationChannel()
        startForeground(1001, notification())
        try {
            tun = Builder()
                .setSession("KISS DNS")
                .setMtu(MTU)
                .addAddress("10.77.0.1", 32)
                .addDnsServer("10.77.0.2")
                .addRoute("10.77.0.2", 32)
                .establish()
            if (tun == null) throw IllegalStateException("Android did not create the VPN interface")
            running.set(true)
            worker = Thread { packetLoop() }.apply { name = "KISS-DNS-PacketLoop"; start() }
        } catch (e: Exception) {
            stopVpn()
        }
    }

    private fun packetLoop() {
        val input = FileInputStream(tun!!.fileDescriptor)
        val output = FileOutputStream(tun!!.fileDescriptor)
        val buffer = ByteArray(MTU)
        while (running.get()) {
            try {
                val count = input.read(buffer)
                if (count <= 0) continue
                val packet = buffer.copyOf(count)
                val dns = extractDnsQuery(packet) ?: continue
                val answer = resolveOverHttps(dns) ?: continue
                val response = buildUdpResponse(packet, answer) ?: continue
                output.write(response)
            } catch (_: Exception) {
                if (running.get()) Thread.sleep(100)
            }
        }
    }

    private fun extractDnsQuery(packet: ByteArray): ByteArray? {
        if (packet.size < 28 || (packet[0].toInt() ushr 4 and 0xF) != 4) return null
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || packet.size < ihl + 8 || packet[9].toInt() != 17) return null
        if (packet[16] != 10.toByte() || packet[17] != 77.toByte() || packet[18] != 0.toByte() || packet[19] != 2.toByte()) return null
        val destinationPort = u16(packet, ihl + 2)
        if (destinationPort != 53) return null
        val udpLength = u16(packet, ihl + 4)
        if (udpLength < 8 || ihl + udpLength > packet.size) return null
        return packet.copyOfRange(ihl + 8, ihl + udpLength)
    }

    private fun resolveOverHttps(query: ByteArray): ByteArray? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(DOH_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 7000
                readTimeout = 7000
                doOutput = true
                setRequestProperty("Accept", "application/dns-message")
                setRequestProperty("Content-Type", "application/dns-message")
            }
            connection.outputStream.use { it.write(query) }
            if (connection.responseCode != 200) null
            else connection.inputStream.use { it.readBytes().takeIf { bytes -> bytes.size in 12..4096 } }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun buildUdpResponse(request: ByteArray, dns: ByteArray): ByteArray? {
        if (request.size < 28) return null
        val ipHeader = (request[0].toInt() and 0x0F) * 4
        if (ipHeader < 20 || request.size < ipHeader + 8) return null
        val udpHeader = 8
        val total = ipHeader + udpHeader + dns.size
        if (total > MTU) return null
        val out = ByteArray(total)
        out[0] = 0x45
        out[1] = 0
        put16(out, 2, total)
        put16(out, 4, 0)
        put16(out, 6, 0x4000)
        out[8] = 64
        out[9] = 17
        System.arraycopy(request, 16, out, 12, 4)
        System.arraycopy(request, 12, out, 16, 4)
        put16(out, 10, checksum(out, 0, 20))
        put16(out, 20, u16(request, ipHeader + 2))
        put16(out, 22, u16(request, ipHeader))
        put16(out, 24, udpHeader + dns.size)
        put16(out, 26, 0)
        System.arraycopy(dns, 0, out, 28, dns.size)
        return out
    }

    private fun u16(b: ByteArray, p: Int): Int = ((b[p].toInt() and 255) shl 8) or (b[p + 1].toInt() and 255)
    private fun put16(b: ByteArray, p: Int, v: Int) {
        b[p] = (v ushr 8).toByte(); b[p + 1] = v.toByte()
    }
    private fun checksum(b: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        while (i < offset + length) {
            val hi = b[i].toInt() and 255
            val lo = if (i + 1 < offset + length) b[i + 1].toInt() and 255 else 0
            sum += (hi shl 8) or lo
            i += 2
        }
        while ((sum ushr 16) != 0L) sum = (sum and 0xffff) + (sum ushr 16)
        return sum.inv().toInt() and 0xffff
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "KISS DNS status", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun notification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this)
        return builder.setContentTitle("KISS DNS is active")
            .setContentText("DNS requests are routed through encrypted DNS-over-HTTPS.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()
    }

    private fun stopVpn() {
        running.set(false)
        try { tun?.close() } catch (_: Exception) {}
        tun = null
        worker?.interrupt()
        worker = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }
}
