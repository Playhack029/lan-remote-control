package com.example.lanremote

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.media.RingtoneManager
import android.media.projection.MediaProjectionManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.util.Base64
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var tvIpInfo: TextView
    private lateinit var tvServerStatus: TextView
    private lateinit var tvRemoteLog: TextView
    private lateinit var etTargetIp: EditText
    private lateinit var etPackageName: EditText
    private lateinit var ivScreenshot: ImageView

    private var serverSocket: ServerSocket? = null
    private var isServerRunning = false
    private val serverPort = 8888

    private val screenCaptureLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                tvServerStatus.text = "Status: Izin berbagi layar diberikan."
            } else {
                tvServerStatus.text = "Status: Izin berbagi layar dibatalkan."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvIpInfo = findViewById(R.id.tvIpInfo)
        tvServerStatus = findViewById(R.id.tvServerStatus)
        tvRemoteLog = findViewById(R.id.tvRemoteLog)
        etTargetIp = findViewById(R.id.etTargetIp)
        etPackageName = findViewById(R.id.etPackageName)
        ivScreenshot = findViewById(R.id.ivScreenshot)

        tvIpInfo.text = "IP Wi-Fi Lokal: ${getLocalIpAddress()} (Port $serverPort)"

        findViewById<Button>(R.id.btnEnableAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnStartServer).setOnClickListener {
            startTargetServer()
        }

        findViewById<Button>(R.id.btnShareScreen).setOnClickListener {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
        }

        findViewById<Button>(R.id.btnBack).setOnClickListener { sendCommand("NAV:BACK") }
        findViewById<Button>(R.id.btnHome).setOnClickListener { sendCommand("NAV:HOME") }
        findViewById<Button>(R.id.btnRecents).setOnClickListener { sendCommand("NAV:RECENTS") }
        findViewById<Button>(R.id.btnStatus).setOnClickListener { sendCommand("STATUS") }
        findViewById<Button>(R.id.btnRing).setOnClickListener { sendCommand("RING") }
        findViewById<Button>(R.id.btnScreenshot).setOnClickListener { sendCommand("SCREENSHOT") }

        findViewById<Button>(R.id.btnOpenApp).setOnClickListener {
            val pkg = etPackageName.text.toString().trim()
            if (pkg.isNotEmpty()) {
                sendCommand("OPEN:$pkg")
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isServerRunning = false
        try { serverSocket?.close() } catch (_: Exception) {}
    }

    private fun startTargetServer() {
        if (isServerRunning) {
            tvServerStatus.text = "Status: Server sudah berjalan di port $serverPort"
            return
        }
        isServerRunning = true
        tvServerStatus.text = "Status: Menunggu koneksi di ${getLocalIpAddress()}:$serverPort ..."

        thread {
            try {
                serverSocket = ServerSocket(serverPort)
                while (isServerRunning) {
                    val client = serverSocket?.accept() ?: break
                    handleClient(client)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvServerStatus.text = "Status: Server berhenti (${e.message})"
                }
            }
        }
    }

    private fun handleClient(socket: Socket) {
        thread {
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val writer = PrintWriter(socket.getOutputStream(), true)
                val cmd = reader.readLine()?.trim() ?: return@thread
                val response = executeCommand(cmd)
                writer.println(response)
                socket.close()
            } catch (_: Exception) {}
        }
    }

    private fun executeCommand(cmd: String): String {
        val service = RemoteAccessibilityService.instance
        return when {
            cmd.startsWith("NAV:") -> {
                val action = cmd.removePrefix("NAV:")
                if (service != null && service.performNav(action)) "OK: Navigasi $action"
                else "ERR: Aksesibilitas belum aktif"
            }
            cmd.startsWith("TAP:") -> {
                val parts = cmd.removePrefix("TAP:").split(",")
                if (parts.size == 2 && service != null) {
                    val ok = service.performTap(parts[0].toFloat(), parts[1].toFloat())
                    if (ok) "OK: Tap" else "ERR: Gagal tap"
                } else "ERR: Format atau Aksesibilitas"
            }
            cmd.startsWith("SWIPE:") -> {
                val parts = cmd.removePrefix("SWIPE:").split(",")
                if (parts.size == 4 && service != null) {
                    val ok = service.performSwipe(
                        parts[0].toFloat(), parts[1].toFloat(),
                        parts[2].toFloat(), parts[3].toFloat()
                    )
                    if (ok) "OK: Swipe" else "ERR: Gagal swipe"
                } else "ERR: Format atau Aksesibilitas"
            }
            cmd == "SCREENSHOT" -> {
                if (service != null) service.captureScreenshotBase64()
                else "ERR: Aksesibilitas belum aktif"
            }
            cmd.startsWith("OPEN:") -> {
                val pkg = cmd.removePrefix("OPEN:").trim()
                val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(launchIntent)
                    "OK: Membuka $pkg"
                } else "ERR: Aplikasi $pkg tidak ditemukan"
            }
            cmd.startsWith("CLIP:") -> {
                val text = cmd.removePrefix("CLIP:")
                runOnUiThread {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("remote", text))
                }
                "OK: Clipboard diperbarui"
            }
            cmd == "RING" -> {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                RingtoneManager.getRingtone(applicationContext, uri)?.play()
                "OK: Memutar suara alarm"
            }
            cmd == "STATUS" -> getDeviceStatus()
            else -> "ERR: Perintah tidak dikenal ($cmd)"
        }
    }

    private fun getDeviceStatus(): String {
        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val temp = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1) / 10.0
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024 * 1024 * 1024)
        return "Baterai: $level% | Suhu: ${temp}C | Sisa Storage: ${freeGb} GB"
    }

    private fun sendCommand(command: String) {
        val ip = etTargetIp.text.toString().trim()
        if (ip.isEmpty()) {
            tvRemoteLog.text = "Isi IP HP Target terlebih dahulu."
            return
        }
        tvRemoteLog.text = "Mengirim '$command' ke $ip..."
        thread {
            try {
                val socket = Socket(ip, serverPort)
                val writer = PrintWriter(socket.getOutputStream(), true)
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                writer.println(command)
                val reply = reader.readLine() ?: "Tidak ada balasan"
                socket.close()
                runOnUiThread {
                    if (reply.startsWith("IMG:")) {
                        try {
                            val b64 = reply.removePrefix("IMG:")
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            ivScreenshot.setImageBitmap(bmp)
                            ivScreenshot.visibility = View.VISIBLE
                            tvRemoteLog.text = "Respon: Screenshot berhasil diterima (${bytes.size / 1024} KB)"
                        } catch (e: Exception) {
                            tvRemoteLog.text = "Gagal decode gambar: ${e.message}"
                        }
                    } else {
                        tvRemoteLog.text = "Respon: $reply"
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvRemoteLog.text = "Gagal terhubung: ${e.message}"
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getLocalIpAddress(): String {
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val ip = wm.connectionInfo.ipAddress
        return String.format(
            Locale.getDefault(),
            "%d.%d.%d.%d",
            ip and 0xff,
            ip shr 8 and 0xff,
            ip shr 16 and 0xff,
            ip shr 24 and 0xff
        )
    }
}
