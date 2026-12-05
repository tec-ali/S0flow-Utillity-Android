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
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.UUID

class ScooterController private constructor(context: Context) {

    companion object {
        @Volatile
        private var instance: ScooterController? = null

        fun get(context: Context): ScooterController =
            instance ?: synchronized(this) {
                instance ?: ScooterController(context).also { instance = it }
            }

        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private val appContext: Context = context.applicationContext
    private val prefs = appContext.getSharedPreferences("scooter_prefs", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    var lang by mutableStateOf(if (prefs.getString("lang", "en") == "de") AppLang.DE else AppLang.EN)
    var stateText by mutableStateOf("Bluetooth ready")
    var isScanning by mutableStateOf(false)
    var scanResults by mutableStateOf<List<ScanResult>>(emptyList())
    var isConnected by mutableStateOf(false)
    var connectedName by mutableStateOf<String?>(null)
    var writableChars by mutableStateOf<List<BluetoothGattCharacteristic>>(emptyList())
    var selectedCharUuid by mutableStateOf<String?>(null)

    var speedKmh by mutableStateOf<Double?>(null)
    var frames by mutableStateOf<Map<Int, FrameInfo>>(emptyMap())
    var logLines by mutableStateOf<List<String>>(emptyList())

    var speedCmd by mutableStateOf(prefs.getString("speedCmd", "1D") ?: "1D")
    var speedOffset by mutableStateOf(prefs.getString("speedOffset", "5") ?: "5")
    var speedBytes by mutableStateOf(prefs.getString("speedBytes", "2") ?: "2")
    var speedDiv by mutableStateOf(prefs.getString("speedDiv", "10") ?: "10")

    var limitValue by mutableStateOf(22)
    var lastSentLimit by mutableStateOf<Int?>(null)

    var rideActive by mutableStateOf(false)
    var isMoving by mutableStateOf(false)
    var locationStatus by mutableStateOf("Standby")
    var lastLocation by mutableStateOf("-")

    private val btAdapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private var gatt: BluetoothGatt? = null
    private var selectedChar: BluetoothGattCharacteristic? = null
    private val rxBuffer = ArrayList<Int>()
    private val descQueue = ArrayDeque<BluetoothGattDescriptor>()
    private var descBusy = false

    private val fusedLocation = LocationServices.getFusedLocationProviderClient(appContext)
    private var previousLocation: Location? = null
    private var lastMovementMs: Long = 0L
    private var idleSinceMs: Long? = null
    private var lastAppliedLimit: Int? = null

    private val idleResetLimit = 22
    private val idleTimeoutMs = 10_000L

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post { block() }
    }

    // ---------- helpers ----------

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

    fun addLog(line: String) {
        onMain { logLines = (listOf(line) + logLines).take(200) }
    }

    fun hasBtPermissions(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // ---------- scanning ----------

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val others = scanResults.filterNot { it.device.address == result.device.address }
            scanResults = (others + result).sortedByDescending { it.rssi }
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            addLog("Scan failed: $errorCode")
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val scanner = btAdapter?.bluetoothLeScanner
        if (scanner == null) {
            stateText = "Bluetooth is off"
            return
        }
        if (!hasBtPermissions()) return
        scanResults = emptyList()
        isScanning = true
        try {
            scanner.startScan(scanCallback)
        } catch (e: Exception) {
            isScanning = false
            addLog("Scan error: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        val scanner = btAdapter?.bluetoothLeScanner
        if (scanner != null && hasBtPermissions()) {
            try {
                scanner.stopScan(scanCallback)
            } catch (e: Exception) {
                addLog("Stop scan error: ${e.message}")
            }
        }
        isScanning = false
    }

    // ---------- connection ----------

    private fun resetConnectionState() {
        gatt = null
        selectedChar = null
        selectedCharUuid = null
        writableChars = emptyList()
        isConnected = false
        connectedName = null
        speedKmh = null
        descQueue.clear()
        descBusy = false
        rxBuffer.clear()
    }

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        if (!hasBtPermissions()) return
        stopScan()
        try {
            gatt?.close()
        } catch (e: Exception) {
            addLog("Close error: ${e.message}")
        }
        resetConnectionState()
        frames = emptyMap()
        val nm = try { device.name } catch (e: SecurityException) { null }
        connectedName = nm ?: device.address
        stateText = "Connecting..."
        addLog("Connecting to $connectedName ...")
        gatt = device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (e: Exception) {
            addLog("Disconnect error: ${e.message}")
        }
        resetConnectionState()
        stateText = "Disconnected"
        addLog("Disconnected")
    }

    fun selectChar(c: BluetoothGattCharacteristic) {
        selectedChar = c
        selectedCharUuid = c.uuid.toString().uppercase()
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun pumpDescriptors(g: BluetoothGatt) {
        if (descBusy) return
        val d = descQueue.removeFirstOrNull() ?: return
        descBusy = true
        val enable = if ((d.characteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0)
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        else
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        val ok = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(d, enable) == BluetoothStatusCodes.SUCCESS
            } else {
                d.value = enable
                g.writeDescriptor(d)
            }
        } catch (e: Exception) {
            false
        }
        if (!ok) {
            descBusy = false
            pumpDescriptors(g)
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            onMain {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    isConnected = true
                    stateText = "Connected"
                    addLog("Connected")
                    try {
                        g.discoverServices()
                    } catch (e: Exception) {
                        addLog("Discover error: ${e.message}")
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    addLog("Disconnected (status $status)")
                    try {
                        g.close()
                    } catch (e: Exception) {
                        addLog("Close error: ${e.message}")
                    }
                    if (gatt === g) resetConnectionState()
                    stateText = "Disconnected"
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            onMain {
                val writables = mutableListOf<BluetoothGattCharacteristic>()
                descQueue.clear()
                descBusy = false
                for (service in g.services) {
                    for (ch in service.characteristics) {
                        val p = ch.properties
                        val canNotify = (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                            (p and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                        if (canNotify) {
                            try {
                                g.setCharacteristicNotification(ch, true)
                            } catch (e: Exception) {
                                addLog("Notify error: ${e.message}")
                            }
                            ch.getDescriptor(CCCD_UUID)?.let { descQueue.addLast(it) }
                        }
                        val canWrite = (p and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                            (p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                        if (canWrite) writables.add(ch)
                    }
                }
                writableChars = writables
                if (selectedChar == null && writables.isNotEmpty()) selectChar(writables.first())
                addLog("Services ready, ${writables.size} writable characteristic(s)")
                pumpDescriptors(g)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            onMain {
                descBusy = false
                pumpDescriptors(g)
            }
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            val v = ch.value ?: return
            onMain { handleIncoming(v) }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            onMain { handleIncoming(value) }
        }
    }

    // ---------- sending ----------

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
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
        val writeType = if ((c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0)
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        else
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        val ok = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(c, payload, writeType) == BluetoothStatusCodes.SUCCESS
            } else {
                c.writeType = writeType
                c.value = payload
                g.writeCharacteristic(c)
            }
        } catch (e: Exception) {
            false
        }
        addLog((if (ok) "TX " else "TX FAILED ") + bytesToHex(payload) + (label?.let { " ($it)" } ?: ""))
    }

    // ---------- receiving ----------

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
            repeat(start) { rxBuffer.removeAt(0) }
            if (rxBuffer.size < 2) return

            val len = if (rxBuffer[0] == 0xD5) 21 else rxBuffer[1]
            if (len < 4 || len > 64) {
                rxBuffer.removeAt(0)
                continue
            }
            if (rxBuffer.size < len) return

            val frame = ArrayList<Int>(len)
            repeat(len) { frame.add(rxBuffer.removeAt(0)) }
            handleFrame(frame)
        }
    }

    private fun handleFrame(frame: List<Int>) {
        if (frame.size < 4) return
        val cmd = frame[2]
        val prev = frames[cmd]?.count ?: 0
        val hex = bytesToHex(ByteArray(frame.size) { frame[it].toByte() })
        frames = frames + (cmd to FrameInfo(hex, prev + 1))
        applySpeed(cmd, frame)
    }

    private fun applySpeed(cmd: Int, frame: List<Int>) {
        val off = speedOffset.trim().toIntOrNull() ?: 5
        val n = speedBytes.trim().toIntOrNull() ?: 2
        val div = speedDiv.trim().replace(",", ".").toDoubleOrNull() ?: 10.0
        if ((n != 1 && n != 2) || div == 0.0 || off < 0 || frame.size < off + n) return

        val wantCmd = speedCmd.trim().toIntOrNull(16)
        if (wantCmd != null && wantCmd != cmd && frame[0] != 0xD5) return

        var raw = 0
        for (i in 0 until n) raw = (raw shl 8) or frame[off + i]
        val calc = raw.toDouble() / div
        speedKmh = calc
        if (calc >= 0.5 && rideActive) markMovingNow()
        evaluateMovement()
    }

    // ---------- cop detection ride ----------

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            if (!rideActive) return
            val loc = result.lastLocation ?: return
            lastLocation = "%.5f, %.5f".format(loc.latitude, loc.longitude)
            var moved = loc.speed > 0.4f
            previousLocation?.let { prev ->
                val dist = loc.distanceTo(prev)
                val dt = (loc.time - prev.time).coerceAtLeast(100L) / 1000.0
                if (dist / dt > 0.4 || dist > 1.5f) moved = true
            }
            previousLocation = loc
            if (moved) markMovingNow()
            evaluateMovement()
        }
    }

    private val watchdog = object : Runnable {
        override fun run() {
            checkIdleReset()
            main.postDelayed(this, 1000L)
        }
    }

    init {
        main.post(watchdog)
    }

    @SuppressLint("MissingPermission")
    fun startRide() {
        if (!hasLocationPermission()) {
            locationStatus = if (lang == AppLang.DE) "Standortfreigabe fehlt" else "Missing location permission"
            addLog("Ride not started: location permission missing")
            return
        }
        rideActive = true
        idleSinceMs = System.currentTimeMillis()
        previousLocation = null
        locationStatus = if (lang == AppLang.DE) "Aktiv (Foreground Service)" else "Active (Foreground Service)"
        CopDetectionService.start(appContext)
        addLog("Cop Detection Ride started")
        try {
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
                .setMinUpdateIntervalMillis(500L)
                .build()
            fusedLocation.requestLocationUpdates(req, locationCallback, Looper.getMainLooper())
        } catch (e: Exception) {
            addLog("Location error: ${e.message}")
        }
        evaluateMovement()
    }

    fun stopRide() {
        rideActive = false
        isMoving = false
        idleSinceMs = null
        previousLocation = null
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
        val bleMove = (speedKmh ?: 0.0) >= 0.5
        val gpsMove = (System.currentTimeMillis() - lastMovementMs) < 2000L
        if (bleMove || gpsMove) {
            isMoving = true
            idleSinceMs = null
        } else {
            isMoving = false
            if (idleSinceMs == null) idleSinceMs = System.currentTimeMillis()
        }
    }

    private fun checkIdleReset() {
        if (!rideActive) return
        evaluateMovement()
        val since = idleSinceMs ?: return
        if (isConnected && selectedChar != null && (System.currentTimeMillis() - since) >= idleTimeoutMs) {
            if (lastAppliedLimit != idleResetLimit) {
                sendHex(speedLimitHex(idleResetLimit), "auto-reset $idleResetLimit km/h")
                lastAppliedLimit = idleResetLimit
                limitValue = idleResetLimit
                lastSentLimit = idleResetLimit
            }
            idleSinceMs = System.currentTimeMillis()
        }
    }

    fun noteManualLimit(kmh: Int) {
        lastAppliedLimit = kmh
        if (!isMoving) idleSinceMs = System.currentTimeMillis()
    }
}
