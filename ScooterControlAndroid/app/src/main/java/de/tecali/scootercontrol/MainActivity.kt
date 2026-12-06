package de.tecali.scootercontrol

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import java.util.UUID
import kotlin.math.roundToInt

object ThemeColors {
    val Primary = Color(0xFF0088FF)
    val Glow = Color(0x590088FF)
    val GlowStrong = Color(0xBF0088FF)
    val Text = Color(0xFFB0D4FF)
    val Bg = Color(0xFF03060C)
    val Card = Color(0xFF050B14)
}

enum class AppLang { EN, DE }

data class Cmd(val name: String, val hex: String)

object Commands {
    val bluetooth = listOf(
        Cmd("Bluetooth on", "D706A60001AD"),
        Cmd("Bluetooth off", "D706A60002AE")
    )
    val modes = listOf(
        Cmd("Eco", "D706A30000A9"),
        Cmd("Normal", "D706A30001AA"),
        Cmd("Sport", "D706A30002AB"),
        Cmd("Mode 4", "D706A30003AC"),
        Cmd("Mode 5", "D706A30004AD"),
        Cmd("Mode 6", "D706A30005AE"),
        Cmd("Mode 7", "D706A30006AF"),
        Cmd("Mode 8", "D706A30007B0"),
        Cmd("Mode 9", "D706A30008B1"),
        Cmd("Mode -", "D706A30009B2")
    )
    val lock = listOf(
        Cmd("Lock", "D707A0000101A9"),
        Cmd("Unlock", "D707A0000301AB")
    )
}

fun speedLimitHex(kmh: Int): String {
    val v = kmh * 10
    val hi = (v ushr 8) and 0xFF
    val lo = v and 0xFF
    val sum = (0x07 + 0xA9 + hi + lo) and 0xFF
    return String.format("D707A900%02X%02X%02X", hi, lo, sum)
}

fun hexToBytes(hex: String): ByteArray? {
    val clean = hex.filter { it in "0123456789abcdefABCDEF" }
    if (clean.isEmpty() || clean.length % 2 != 0) return null
    return ByteArray(clean.length / 2) { idx ->
        clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
    }
}

fun bytesToHex(bytes: ByteArray): String =
    bytes.joinToString("") { String.format("%02X", it.toInt() and 0xFF) }

fun spacedHex(hex: String): String =
    hex.chunked(2).joinToString(" ")

data class FrameInfo(val hex: String, val count: Int, val valid: Boolean)

class ScooterController(private val appContext: Context) {
    private val prefs = appContext.getSharedPreferences("scooter_prefs", Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())

    var lang by mutableStateOf(
        if (prefs.getString("lang", "en") == "de") AppLang.DE else AppLang.EN
    )
    var stateText by mutableStateOf("Bluetooth ready")
    var isScanning by mutableStateOf(false)
    var scanResults by mutableStateOf<List<ScanResult>>(emptyList())
    var connectedName by mutableStateOf<String?>(null)
    var isConnected by mutableStateOf(false)
    var selectedCharUuid by mutableStateOf<String?>(null)
    var writableChars by mutableStateOf<List<BluetoothGattCharacteristic>>(emptyList())

    var speedKmh by mutableStateOf<Double?>(null)
    var frames by mutableStateOf>(emptyMap())
    var logLines by mutableStateOf<List<String>>(emptyList())

    var speedCmd by mutableStateOf(prefs.getString("speedCmd", "1D") ?: "1D")
    var speedOffset by mutableStateOf(prefs.getString("speedOffset", "5") ?: "5")
    var speedBytes by mutableStateOf(prefs.getString("speedBytes", "2") ?: "2")
    var speedDiv by mutableStateOf(prefs.getString("speedDiv", "10") ?: "10")

    var limitValue by mutableStateOf(prefs.getInt("limitValue", 22))
    var lastSentLimit by mutableStateOf<Int?>(null)

    var idleTimeoutSec by mutableStateOf(prefs.getInt("idleTimeoutSec", 25).coerceIn(1, 120))
    var autoResetLimitKmh by mutableStateOf(prefs.getInt("autoResetLimitKmh", 22).coerceIn(8, 30))

    var rideActive by mutableStateOf(false)
    var isMoving by mutableStateOf(false)
    var locationStatus by mutableStateOf("Standby")
    var lastLocation by mutableStateOf("-")

    private val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val btAdapter: BluetoothAdapter? = btManager.adapter
    private var gatt: BluetoothGatt? = null
    private var selectedChar: BluetoothGattCharacteristic? = null
    private val rxBuffer = ArrayList<Int>()

    private val fusedLocation = LocationServices.getFusedLocationProviderClient(appContext)
    private var anchorLocation: Location? = null
    private var lastMovementMs: Long = 0L
    private var idleSinceMs: Long? = null
    private var lastAppliedLimit: Int? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            if (!rideActive) return
            val loc = result.lastLocation ?: return
            lastLocation = String.format("%.5f, %.5f", loc.latitude, loc.longitude)

            val highSpeed = loc.hasSpeed() && loc.speed > 1.2f
            val anchor = anchorLocation
            var movedByDistance = false
            if (anchor == null) {
                anchorLocation = loc
            } else {
                val dist = loc.distanceTo(anchor)
                val threshold = if (loc.hasAccuracy() && loc.accuracy <= 10f) 7f else 12f
                if (dist >= threshold) {
                    movedByDistance = true
                    anchorLocation = loc
                }
            }

            if (highSpeed || movedByDistance) {
                markMovingNow()
            }
            evaluateMovement()
        }
    }

    private val watchdogRunnable = object : Runnable {
        override fun run() {
            checkIdleReset()
            mainHandler.postDelayed(this, 1000L)
        }
    }

    init {
        mainHandler.post(watchdogRunnable)
    }

    fun toggleLang() {
        lang = if (lang == AppLang.EN) AppLang.DE else AppLang.EN
        prefs.edit().putString("lang", if (lang == AppLang.DE) "de" else "en").apply()
    }

    fun saveSpeedSource() {
        prefs.edit()
            .putString("speedCmd", speedCmd)
            .putString("speedOffset", speedOffset)
            .putString("speedBytes", speedBytes)
            .putString("speedDiv", speedDiv)
            .apply()
    }

    fun saveAutoLimiterSettings(timeoutSec: Int, resetKmh: Int) {
        val cleanTimeout = timeoutSec.coerceIn(1, 120)
        val cleanReset = resetKmh.coerceIn(8, 30)
        idleTimeoutSec = cleanTimeout
        autoResetLimitKmh = cleanReset
        prefs.edit()
            .putInt("idleTimeoutSec", cleanTimeout)
            .putInt("autoResetLimitKmh", cleanReset)
            .apply()
    }

    fun addLog(line: String) {
        mainHandler.post {
            logLines = (listOf(line) + logLines).take(200)
        }
    }

    fun hasBtPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun startScan() {
        val scanner = btAdapter?.bluetoothLeScanner ?: return
        if (!hasBtPermissions()) return
        scanResults = emptyList()
        isScanning = true
        scanner.startScan(scanCallback)
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        val scanner = btAdapter?.bluetoothLeScanner
        if (scanner != null && hasBtPermissions()) {
            try { scanner.stopScan(scanCallback) } catch (_: Exception) {}
        }
        isScanning = false
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val prev = scanResults.filterNot { it.device.address == result.device.address }
            scanResults = (prev + result).sortedByDescending { it.rssi }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        if (!hasBtPermissions()) return
        stopScan()
        rxBuffer.clear()
        frames = emptyMap()
        speedKmh = null
        connectedName = device.name ?: device.address
        addLog("Connecting to ${connectedName}...")
        gatt = device.connectGatt(appContext, false, gattCallback)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        gatt?.let {
            if (hasBtPermissions()) {
                it.disconnect()
                it.close()
            }
        }
        gatt = null
        isConnected = false
        connectedName = null
        selectedChar = null
        selectedCharUuid = null
        writableChars = emptyList()
        speedKmh = null
        addLog("Disconnected")
    }

    @SuppressLint("MissingPermission")
    fun startCopDetectionRide() {
        rideActive = true
        idleSinceMs = System.currentTimeMillis()
        anchorLocation = null
        locationStatus = if (lang == AppLang.DE) "Aktiv (Grobtoleranz)" else "Active (Coarse filter)"
        CopDetectionService.start(appContext)
        addLog("Cop Detection Ride started")

        if (hasLocationPermission()) {
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1500L)
                .setMinUpdateIntervalMillis(1000L)
                .build()
            fusedLocation.requestLocationUpdates(req, locationCallback, Looper.getMainLooper())
        } else {
            locationStatus = if (lang == AppLang.DE) "Standortfreigabe fehlt" else "Missing location permission"
        }
        evaluateMovement()
    }

    fun stopCopDetectionRide() {
        rideActive = false
        isMoving = false
        idleSinceMs = null
        anchorLocation = null
        locationStatus = "Standby"
        fusedLocation.removeLocationUpdates(locationCallback)
        CopDetectionService.stop(appContext)
        addLog("Cop Detection Ride stopped")
    }

    private fun markMovingNow() {
        lastMovementMs = System.currentTimeMillis()
        isMoving = true
        idleSinceMs = null
    }

    private fun evaluateMovement() {
        if (!rideActive) {
            isMoving = false
            idleSinceMs = null
            return
        }
        val bleMove = (speedKmh ?: 0.0) >= 1.0
        val gpsMove = lastMovementMs > 0L && (System.currentTimeMillis() - lastMovementMs) < 2500L
        if (bleMove || gpsMove) {
            isMoving = true
            idleSinceMs = null
        } else {
            isMoving = false
            if (idleSinceMs == null) idleSinceMs = System.currentTimeMillis()
        }
    }

    private fun checkIdleReset() {
        if (!rideActive) {
            isMoving = false
            idleSinceMs = null
            return
        }
        evaluateMovement()
        val since = idleSinceMs ?: return
        val timeoutMs = idleTimeoutSec.coerceIn(1, 120) * 1000L
        if (isConnected && selectedChar != null && (System.currentTimeMillis() - since) >= timeoutMs) {
            val targetLimit = autoResetLimitKmh.coerceIn(8, 30)
            if (lastAppliedLimit != targetLimit) {
                sendHex(speedLimitHex(targetLimit), "auto-reset $targetLimit km/h")
                lastAppliedLimit = targetLimit
                limitValue = targetLimit
                lastSentLimit = targetLimit
            }
            idleSinceMs = System.currentTimeMillis()
        }
    }

    fun noteManualLimit(kmh: Int) {
        lastAppliedLimit = kmh
        prefs.edit().putInt("limitValue", kmh).apply()
        if (!isMoving) idleSinceMs = System.currentTimeMillis()
    }

    @SuppressLint("MissingPermission")
    fun sendHex(hex: String, label: String? = null) {
        val g = gatt
        val c = selectedChar
        if (g == null || c == null || !isConnected || !hasBtPermissions()) {
            addLog("Not connected or no characteristic selected")
            return
        }
        val payload = hexToBytes(hex)
        if (payload == null) {
            addLog("Invalid hex: $hex")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val writeType = if ((c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0)
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            else
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            g.writeCharacteristic(c, payload, writeType)
        } else {
            c.value = payload
            g.writeCharacteristic(c)
        }
        addLog("TX ${bytesToHex(payload)}" + (label?.let { " ($it)" } ?: ""))
    }

    private fun handleIncoming(data: ByteArray) {
        addLog("RX ${bytesToHex(data)}")
        for (b in data) rxBuffer.add(b.toInt() and 0xFF)
        if (rxBuffer.size > 1024) rxBuffer.clear()

        while (rxBuffer.size >= 2) {
            val start = rxBuffer.indexOfFirst { it == 0xD5 || it == 0xD7 }
            if (start < 0) {
                rxBuffer.clear()
                return
            }
            if (start > 0) repeat(start) { rxBuffer.removeAt(0) }
            if (rxBuffer.size < 2) return

            val header = rxBuffer[0]
            val len = if (header == 0xD5) 21 else rxBuffer[1]
            if (len < 4 || len > 64) {
                rxBuffer.removeAt(0)
                continue
            }
            if (rxBuffer.size < len) return

            val frame = (0 until len).map { rxBuffer.removeAt(0) }
            handleFrame(frame)
        }
    }

    private fun handleFrame(frame: List<Int>) {
        if (frame.size < 7) return
        val cmd = frame[2]
        val prevCount = frames[cmd]?.count ?: 0
        val updated = FrameInfo(
            hex = bytesToHex(frame.map { it.toByte() }.toByteArray()),
            count = prevCount + 1,
            valid = true
        )
        mainHandler.post {
            frames = frames + (cmd to updated)
            applySpeed(cmd, frame)
        }
    }

    private fun applySpeed(cmd: Int, frame: List<Int>) {
        val off = speedOffset.trim().toIntOrNull() ?: 5
        val n = speedBytes.trim().toIntOrNull() ?: 2
        val div = speedDiv.trim().replace(",", ".").toDoubleOrNull() ?: 10.0
        if (n != 1 && n != 2 || div == 0.0 || off < 0 || frame.size < off + n) return

        val wantCmd = speedCmd.trim().toIntOrNull(16)
        if (wantCmd != null && wantCmd != cmd && frame[0] != 0xD5) return

        var raw = 0
        for (i in 0 until n) raw = (raw shl 8) or frame[off + i]
        val calc = raw.toDouble() / div
        speedKmh = calc
        if (calc >= 1.0 && rideActive) markMovingNow()
        evaluateMovement()
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                mainHandler.post {
                    isConnected = true
                    stateText = "Connected"
                }
                addLog("Connected")
                if (hasBtPermissions()) g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                mainHandler.post {
                    isConnected = false
                    speedKmh = null
                }
                addLog("Disconnected")
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (!hasBtPermissions()) return
            val writables = mutableListOf<BluetoothGattCharacteristic>()
            for (service in g.services) {
                for (ch in service.characteristics) {
                    val props = ch.properties
                    if ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                        (props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                    ) {
                        g.setCharacteristicNotification(ch, true)
                        val cccd = ch.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
                        if (cccd != null) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                            } else {
                                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                                g.writeDescriptor(cccd)
                            }
                        }
                    }
                    if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                        (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                    ) {
                        writables.add(ch)
                    }
                }
            }
            mainHandler.post {
                writableChars = writables
                if (selectedChar == null && writables.isNotEmpty()) {
                    selectedChar = writables.first()
                    selectedCharUuid = writables.first().uuid.toString().uppercase()
                }
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            ch.value?.let { handleIncoming(it) }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            handleIncoming(value)
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val controller = ScooterController(applicationContext)
        setContent {
            ScooterScreen(controller)
        }
    }
}

@Composable
fun ScooterScreen(ctrl: ScooterController) {
    val de = ctrl.lang == AppLang.DE
    var customHex by remember { mutableStateOf("") }
    var showUnnamed by remember { mutableStateOf(false) }
    var timeoutSliderSec by remember(ctrl.idleTimeoutSec) { mutableFloatStateOf(ctrl.idleTimeoutSec.toFloat()) }
    var resetLimitDraft by remember(ctrl.autoResetLimitKmh) { mutableStateOf(ctrl.autoResetLimitKmh.toString()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) {
            ctrl.startScan()
        }
    }

    val ridePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        ctrl.startCopDetectionRide()
    }

    fun requestAllRidePermsAndStart() {
        val perms = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        ridePermLauncher.launch(perms.toTypedArray())
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ThemeColors.Bg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "> SCOOTER_CTRL █",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = ThemeColors.Primary
                )
                NeonPillButton(text = if (de) "EN" else "DE") {
                    ctrl.toggleLang()
                }
            }
        }

        item {
            NeonCard {
                SectionHdr(if (de) "VERBINDUNG" else "CONNECTION")
                Text(
                    text = ctrl.stateText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = ThemeColors.Text
                )
                if (ctrl.isConnected) {
                    Text(
                        text = "${if (de) "Verbunden" else "Connected"}: ${ctrl.connectedName ?: "Scooter"}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = ThemeColors.Text
                    )
                    NeonPillButton(
                        text = if (de) "Trennen" else "Disconnect",
                        modifier = Modifier.fillMaxWidth()
                    ) { ctrl.disconnect() }
                } else {
                    NeonPillButton(
                        text = if (ctrl.isScanning) {
                            if (de) "Suche stoppen" else "Stop scanning"
                        } else {
                            if (de) "Nach Geräten suchen" else "Scan for devices"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (ctrl.isScanning) {
                            ctrl.stopScan()
                        } else if (ctrl.hasBtPermissions()) {
                            ctrl.startScan()
                        } else {
                            val req = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
                            } else {
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                            }
                            permissionLauncher.launch(req)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = showUnnamed,
                            onCheckedChange = { showUnnamed = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = ThemeColors.Primary)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (de) "Unbenannte Geräte anzeigen" else "Show unnamed devices",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = ThemeColors.Text
                        )
                    }

                    @SuppressLint("MissingPermission")
                    val visible = ctrl.scanResults.filter {
                        showUnnamed || it.device.name != null || it.scanRecord?.deviceName != null
                    }
                    visible.forEach { res ->
                        val name = res.device.name ?: res.scanRecord?.deviceName ?: "Unknown"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { ctrl.connect(res.device) }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                name,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = ThemeColors.Primary
                            )
                            Text(
                                "${res.rssi} dBm",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = ThemeColors.Text
                            )
                        }
                        HorizontalDivider(color = ThemeColors.Glow)
                    }
                }
            }
        }

        item {
            NeonCard {
                SectionHdr(if (de) "TEMPOLIMIT" else "SPEED LIMIT")
                SpeedSliderAndroid(
                    value = ctrl.limitValue,
                    range = 8..30,
                    enabled = ctrl.isConnected
                ) { kmh ->
                    ctrl.limitValue = kmh
                    ctrl.sendHex(speedLimitHex(kmh), "limit $kmh km/h")
                    ctrl.noteManualLimit(kmh)
                    ctrl.lastSentLimit = kmh
                }
                ctrl.lastSentLimit?.let { sent ->
                    Text(
                        text = if (de) "Gesendet: $sent km/h" else "Sent: $sent km/h",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = ThemeColors.Text.copy(alpha = 0.8f)
                    )
                }
            }
        }

        item {
            NeonCard {
                SectionHdr(if (de) "FAHRMODUS" else "POWER MODE")
                CommandGrid(Commands.modes, ctrl.isConnected) { ctrl.sendHex(it.hex, it.name) }
            }
        }

        item {
            NeonCard {
                SectionHdr("COP DETECTION RIDE")
                Text(
                    text = when {
                        !ctrl.rideActive -> if (de) "Status: INAKTIV" else "Status: INACTIVE"
                        ctrl.isMoving -> if (de) "Status: BEWEGUNG" else "Status: MOVING"
                        else -> if (de) "Status: STILLSTAND (${ctrl.idleTimeoutSec}s -> ${ctrl.autoResetLimitKmh} km/h)"
                        else "Status: IDLE (${ctrl.idleTimeoutSec}s -> ${ctrl.autoResetLimitKmh} km/h)"
                    },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (ctrl.rideActive) ThemeColors.Primary else ThemeColors.Text
                )
                Text(
                    text = "${if (de) "Standort" else "Location"}: ${ctrl.locationStatus} · ${ctrl.lastLocation}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = ThemeColors.Text.copy(alpha = 0.8f)
                )

                val currentSec = timeoutSliderSec.roundToInt().coerceIn(1, 120)
                Text(
                    text = if (de) "Stillstand-Zeit: ${currentSec}s (1–120s)" else "Idle time: ${currentSec}s (1–120s)",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ThemeColors.Primary
                )
                Slider(
                    value = timeoutSliderSec,
                    onValueChange = { timeoutSliderSec = it },
                    onValueChangeFinished = {
                        ctrl.saveAutoLimiterSettings(
                            timeoutSliderSec.roundToInt(),
                            resetLimitDraft.trim().toIntOrNull() ?: ctrl.autoResetLimitKmh
                        )
                    },
                    valueRange = 1f..120f,
                    steps = 118,
                    colors = SliderDefaults.colors(
                        thumbColor = ThemeColors.Primary,
                        activeTrackColor = ThemeColors.Primary,
                        inactiveTrackColor = ThemeColors.Glow
                    )
                )

                OutlinedTextField(
                    value = resetLimitDraft,
                    onValueChange = { resetLimitDraft = it },
                    label = {
                        Text(
                            if (de) "Reset km/h (8-30)" else "Reset km/h (8-30)",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                NeonPillButton(
                    text = if (de) "Auto-Limiter speichern" else "Save auto limiter",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val lim = resetLimitDraft.trim().toIntOrNull() ?: ctrl.autoResetLimitKmh
                    ctrl.saveAutoLimiterSettings(timeoutSliderSec.roundToInt(), lim)
                }

                NeonPillButton(
                    text = if (ctrl.rideActive) "Stop Cop Detection Ride" else "Start Cop Detection Ride",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (ctrl.rideActive) {
                        ctrl.stopCopDetectionRide()
                    } else {
                        requestAllRidePermsAndStart()
                    }
                }
            }
        }

        item {
            NeonCard {
                SectionHdr(if (de) "LIVE-DATEN" else "LIVE DATA")
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    SpeedGaugeAndroid(ctrl.speedKmh)
                }
                if (ctrl.frames.isEmpty()) {
                    Text(
                        text = if (de) "Noch keine Status-Frames empfangen." else "No status frames received yet.",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = ThemeColors.Text.copy(alpha = 0.7f)
                    )
                } else {
                    ctrl.frames.keys.sorted().forEach { cmd ->
                        ctrl.frames[cmd]?.let { f ->
                            Text(
                                text = String.format("CMD %02X x%d: %s", cmd, f.count, spacedHex(f.hex)),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = ThemeColors.Text
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ctrl.speedCmd,
                        onValueChange = { ctrl.speedCmd = it; ctrl.saveSpeedSource() },
                        label = { Text("CMD", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = ctrl.speedOffset,
                        onValueChange = { ctrl.speedOffset = it; ctrl.saveSpeedSource() },
                        label = { Text("Byte", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = ctrl.speedBytes,
                        onValueChange = { ctrl.speedBytes = it; ctrl.saveSpeedSource() },
                        label = { Text("Bytes", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = ctrl.speedDiv,
                        onValueChange = { ctrl.speedDiv = it; ctrl.saveSpeedSource() },
                        label = { Text("Div", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
            }
        }

        item {
            NeonCard {
                SectionHdr("BLUETOOTH")
                CommandGrid(Commands.bluetooth, ctrl.isConnected) { ctrl.sendHex(it.hex, it.name) }
            }
        }

        item {
            NeonCard {
                SectionHdr(if (de) "SPERRE" else "LOCK")
                CommandGrid(Commands.lock, ctrl.isConnected) { ctrl.sendHex(it.hex, it.name) }
            }
        }

        item {
            NeonCard {
                SectionHdr(if (de) "EIGENES HEX" else "CUSTOM HEX")
                OutlinedTextField(
                    value = customHex,
                    onValueChange = { customHex = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                NeonPillButton(
                    text = if (de) "Senden" else "Send",
                    enabled = ctrl.isConnected,
                    modifier = Modifier.fillMaxWidth()
                ) { ctrl.sendHex(customHex) }
            }
        }

        item {
            NeonCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHdr("LOG")
                    Text(
                        text = if (de) "Löschen" else "Clear",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ThemeColors.Primary,
                        modifier = Modifier.clickable { ctrl.logLines = emptyList() }
                    )
                }
                ctrl.logLines.take(35).forEach { line ->
                    Text(
                        text = line,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = ThemeColors.Text.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
fun NeonCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(16.dp), ambientColor = ThemeColors.Glow, spotColor = ThemeColors.Glow)
            .clip(RoundedCornerShape(16.dp))
            .background(ThemeColors.Card)
            .border(1.dp, ThemeColors.Glow, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
fun SectionHdr(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "> $title",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = ThemeColors.Primary
        )
        HorizontalDivider(color = ThemeColors.Glow)
    }
}

@Composable
fun NeonPillButton(
    text: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(ThemeColors.Card)
            .border(1.dp, ThemeColors.Primary.copy(alpha = if (enabled) 1f else 0.4f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = ThemeColors.Primary.copy(alpha = if (enabled) 1f else 0.4f)
        )
    }
}

@Composable
fun CommandGrid(items: List<Cmd>, enabled: Boolean, onCmd: (Cmd) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                rowItems.forEach { cmd ->
                    NeonPillButton(
                        text = cmd.name,
                        enabled = enabled,
                        modifier = Modifier.weight(1f)
                    ) { onCmd(cmd) }
                }
                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun SpeedGaugeAndroid(speed: Double?) {
    val fraction = ((speed ?: 0.0) / 35.0).coerceIn(0.0, 1.0).toFloat()
    Box(modifier = Modifier.size(210.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = ThemeColors.Glow,
                startAngle = 126f,
                sweepAngle = 288f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = ThemeColors.Primary,
                startAngle = 126f,
                sweepAngle = 288f * fraction,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = speed?.let { String.format("%.1f", it) } ?: "--",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 46.sp,
                color = ThemeColors.Primary
            )
            Text(
                text = "km/h",
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                color = ThemeColors.Text
            )
        }
    }
}

@Composable
fun SpeedSliderAndroid(
    value: Int,
    range: IntRange,
    enabled: Boolean,
    onCommit: (Int) -> Unit
) {
    var draft by remember(value) { mutableStateOf(value) }
    val fraction = ((draft - range.first).toFloat() / (range.last - range.first).toFloat()).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(ThemeColors.Bg)
            .border(1.dp, ThemeColors.Primary.copy(alpha = if (enabled) 1f else 0.4f), RoundedCornerShape(24.dp))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        draft = (range.first + f * (range.last - range.first)).toInt()
                    },
                    onDragEnd = { onCommit(draft) }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(maxWidth * fraction.coerceAtLeast(0.18f))
                .background(Brush.horizontalGradient(listOf(ThemeColors.Primary.copy(alpha = 0.5f), ThemeColors.Primary)))
        )
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("⚡", fontSize = 18.sp)
            Text(
                text = "$draft km/h",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Color.White
            )
        }
    }
}
