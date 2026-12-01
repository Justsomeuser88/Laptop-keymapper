package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.KeymapperApp
import com.example.MainActivity
import com.example.R
import com.example.data.model.InputSourceType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

class UsbBridgeService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engine by lazy { (application as KeymapperApp).runtimeEngine }

    private var tcpServerSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null
    private var tcpJob: Job? = null
    private var udpJob: Job? = null
    private var activePort: Int = DEFAULT_PORT

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopBridge()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SELF_PING -> {
                runLoopbackPingTest()
                return START_STICKY
            }
            else -> {
                activePort = intent?.getIntExtra(EXTRA_PORT, DEFAULT_PORT) ?: DEFAULT_PORT
                promoteForeground()
                startBridgeListeners(activePort)
            }
        }
        return START_STICKY
    }

    private fun promoteForeground() {
        ensureNotificationChannel()
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_bridge_title))
            .setContentText("USB ADB Socket listening on 127.0.0.1:$activePort")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        getString(R.string.notification_channel_hud),
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
        }
    }

    private fun startBridgeListeners(port: Int) {
        if (tcpJob?.isActive == true) return
        engine.setUsbBridgeStatus(running = true, clientConnected = false, port = port)
        engine.appendLog(InputSourceType.USB_ADB_BRIDGE, "USB Bridge listening on 127.0.0.1:$port (TCP/UDP)")

        tcpJob = serviceScope.launch {
            try {
                val server = ServerSocket(port, 4, InetAddress.getByName("127.0.0.1"))
                server.reuseAddress = true
                tcpServerSocket = server

                while (isActive && !server.isClosed) {
                    val client = server.accept()
                    client.tcpNoDelay = true
                    engine.setUsbBridgeStatus(running = true, clientConnected = true, port = port)
                    engine.appendLog(InputSourceType.USB_ADB_BRIDGE, "Laptop USB Bridge CONNECTED")
                    handleTcpClient(client, port)
                }
            } catch (_: Exception) {
                // Socket closed cleanly on stop
            } finally {
                engine.setUsbBridgeStatus(running = false, clientConnected = false, port = port)
            }
        }

        udpJob = serviceScope.launch {
            try {
                val udp = DatagramSocket(port + 1, InetAddress.getByName("127.0.0.1"))
                udpSocket = udp
                val buffer = ByteArray(256)
                val packet = DatagramPacket(buffer, buffer.size)
                while (isActive && !udp.isClosed) {
                    udp.receive(packet)
                    val line = String(packet.data, 0, packet.length, Charsets.US_ASCII).trim()
                    if (line.isNotEmpty()) {
                        processProtocolLine(line, null)
                    }
                }
            } catch (_: Exception) {
                // UDP closed cleanly
            }
        }
    }

    private fun handleTcpClient(socket: Socket, port: Int) {
        try {
            socket.use { s ->
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.US_ASCII))
                val writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.US_ASCII))
                var line: String? = null
                while (serviceScope.isActive && reader.readLine().also { line = it } != null) {
                    val raw = line?.trim().orEmpty()
                    if (raw.isNotEmpty()) {
                        processProtocolLine(raw, writer)
                    }
                }
            }
        } catch (_: Exception) {
            // Client disconnected
        } finally {
            engine.panicReleaseAll()
            engine.setUsbBridgeStatus(running = true, clientConnected = false, port = port)
            engine.appendLog(InputSourceType.USB_ADB_BRIDGE, "Laptop USB Bridge disconnected")
        }
    }

    private fun processProtocolLine(line: String, writer: BufferedWriter?) {
        val parts = line.split('|')
        if (parts.isEmpty()) return
        when (parts[0]) {
            "K" -> {
                // K|<androidKeyCode>|<1=down,0=up>|<clientTsMs>
                val keyCode = parts.getOrNull(1)?.toIntOrNull() ?: return
                val isDown = (parts.getOrNull(2)?.toIntOrNull() ?: 0) == 1
                engine.handleKeyEvent(keyCode, isDown, InputSourceType.USB_ADB_BRIDGE)
            }
            "M" -> {
                // M|<dx>|<dy>|<clientTsMs>
                val dx = parts.getOrNull(1)?.toFloatOrNull() ?: 0f
                val dy = parts.getOrNull(2)?.toFloatOrNull() ?: 0f
                engine.handleMouseDelta(dx, dy, InputSourceType.USB_ADB_BRIDGE)
            }
            "P" -> {
                // P|<clientTsMs> -> echo A|<clientTsMs> immediately for exact RTT measurement
                val ts = parts.getOrNull(1) ?: "0"
                writer?.let {
                    try {
                        it.write("A|$ts\n")
                        it.flush()
                    } catch (_: Exception) {
                    }
                }
            }
            "R" -> {
                // R|<measuredRttMs>
                val rtt = parts.getOrNull(1)?.toFloatOrNull() ?: return
                engine.recordLatencySample(rtt, InputSourceType.USB_ADB_BRIDGE)
            }
            "L" -> {
                val locked = (parts.getOrNull(1)?.toIntOrNull() ?: 0) == 1
                engine.toggleMouseLock(locked)
            }
        }
    }

    private fun runLoopbackPingTest() {
        serviceScope.launch {
            try {
                val startNs = System.nanoTime()
                Socket("127.0.0.1", activePort).use { sock ->
                    sock.tcpNoDelay = true
                    sock.soTimeout = 1000
                    val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.US_ASCII))
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.US_ASCII))
                    writer.write("P|${System.currentTimeMillis()}\n")
                    writer.flush()
                    val resp = reader.readLine()
                    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000f
                    if (resp != null && resp.startsWith("A|")) {
                        engine.recordLatencySample(elapsedMs, InputSourceType.USB_ADB_BRIDGE)
                        engine.appendLog(
                            InputSourceType.USB_ADB_BRIDGE,
                            "Loopback TCP ping verified (${String.format("%.2f", elapsedMs)} ms)",
                            elapsedMs
                        )
                    }
                }
            } catch (e: Exception) {
                engine.appendLog(InputSourceType.USB_ADB_BRIDGE, "Ping failed: Start USB Bridge first")
            }
        }
    }

    private fun stopBridge() {
        tcpJob?.cancel()
        udpJob?.cancel()
        runCatching { tcpServerSocket?.close() }
        runCatching { udpSocket?.close() }
        tcpServerSocket = null
        udpSocket = null
        engine.setUsbBridgeStatus(running = false, clientConnected = false, port = activePort)
    }

    override fun onDestroy() {
        stopBridge()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val DEFAULT_PORT = 27189
        const val EXTRA_PORT = "extra_port"
        const val ACTION_START = "com.example.action.START_USB_BRIDGE"
        const val ACTION_STOP = "com.example.action.STOP_USB_BRIDGE"
        const val ACTION_SELF_PING = "com.example.action.PING_USB_BRIDGE"
        private const val CHANNEL_ID = "pc_keymapper_hud_channel"
        private const val NOTIFICATION_ID = 4202

        fun start(context: Context, port: Int = DEFAULT_PORT) {
            val intent = Intent(context, UsbBridgeService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PORT, port)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, UsbBridgeService::class.java).apply { action = ACTION_STOP }
            )
        }

        fun sendSelfPing(context: Context) {
            context.startService(
                Intent(context, UsbBridgeService::class.java).apply { action = ACTION_SELF_PING }
            )
        }
    }
}
