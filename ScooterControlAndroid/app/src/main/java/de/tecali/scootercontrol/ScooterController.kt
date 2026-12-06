package de.tecali.scootercontrol

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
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
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class AppLang { EN, DE }

enum class LinkState { OFFLINE, SCANNING, CONNECTING, CONNECTED }

enum class LocState { STANDBY, ACTIVE, NO_PERMISSION, GPS_OFF }

enum class Notice { BT_OFF, NO_PERMISSION, SCAN_FAILED, CONNECT_FAILED, LINK_LOST, NO_CHARACTERISTIC }

data class FoundDevice(
  val address: String,
  val name: String?,
  val rssi: Int,
  val device: BluetoothDevice,
)

data class CharChoice(val key: String, val label: String)

private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

private val SKIP_SERVICES: Set<UUID> = setOf(
  UUID.fromString("00001800-0000-1000-8000-00805f9b34fb"),
  UUID.fromString("00001801-0000-1000-8000-00805f9b34fb"),
)

const val MAX_RECONNECT = 4

@SuppressLint("MissingPermission")
class ScooterController(private val app: Application) {

  private val prefs = app.getSharedPreferences("scooter_prefs", Context.MODE_PRIVATE)
  private val main = Handler(Looper.getMainLooper())
  private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

  var lang by mutableStateOf(loadLang())
    private set

  var link by mutableStateOf(LinkState.OFFLINE)
    private set
  var notice by mutableStateOf<Notice?>(null)
  var noticeCode by mutableStateOf(0)
    private set
  var reconnectAttempt by mutableStateOf(0)
    private set
  var deviceName by mutableStateOf<String?>(null)
    private set
  var devices by mutableStateOf<List<FoundDevice>>(emptyList())
    private set
  var charChoices by mutableStateOf<List<CharChoice>>(emptyList())
    private set
  var selectedCharKey by mutableStateOf<String?>(null)
    private set

  var ready by mutableStateOf(false)
    private set

  var speedKmh by mutableStateOf<Double?>(null)
    private set
  var gpsKmh by mutableStateOf<Double?>(null)
    private set
  var frames by mutableStateOf<Map<Int, FrameInfo>>(emptyMap())
    private set
  var logLines by mutableStateOf<List<String>>(emptyList())
    private set

  var speedCmd by mutableStateOf(prefs.getString("speedCmd", "1D") ?: "1D")
  var speedOffset by mutableStateOf(prefs.getString("speedOffset", "5") ?: "5")
  var speedBytes by mutableStateOf(prefs.getString("speedBytes", "2") ?: "2")
  var speedDiv by mutableStateOf(prefs.getString("speedDiv", "10") ?: "10")

  var telemetry by mutableStateOf(ScooterTelemetry())
    private set
  var demoTelemetry by mutableStateOf(false)
    private set

  // SoFlow-Statusframe D5 15 1D …: Tempo Byte 5–6, Spannung Byte 7–8, Strom Byte 9–10, jeweils ÷ 10.
  var voltCmd by mutableStateOf(prefs.getString("voltCmd_v2", "1D") ?: "1D")
  var voltOffset by mutableStateOf(prefs.getString("voltOffset_v2", "7") ?: "7")
  var voltBytes by mutableStateOf(prefs.getString("voltBytes_v2", "2") ?: "2")
  var voltDiv by mutableStateOf(prefs.getString("voltDiv_v2", "10") ?: "10")
  var curCmd by mutableStateOf(prefs.getString("curCmd_v2", "1D") ?: "1D")
  var curOffset by mutableStateOf(prefs.getString("curOffset_v2", "9") ?: "9")
  var curBytes by mutableStateOf(prefs.getString("curBytes_v2", "2") ?: "2")
  var curDiv by mutableStateOf(prefs.getString("curDiv_v2", "10") ?: "10")
  var curSigned by mutableStateOf(prefs.getBoolean("curSigned_v2", true))
  // Akkustand: 1 Byte an Position 19 im selben Frame, Wert direkt in Prozent.
  var batCmd by mutableStateOf(prefs.getString("batCmd", "1D") ?: "1D")
  var batOffset by mutableStateOf(prefs.getString("batOffset", "19") ?: "19")

  /** Modell, nach dem sich der km/h-Bereich richtet (zuletzt benutzter Roller). */
  var model by mutableStateOf(ScooterModels.byId(prefs.getString("lastModelId", null)) ?: ScooterModels.generic)
    private set
  /** Gespeichertes Modell des gerade verbundenen Geräts, null wenn unbekannt. */
  var connectedModel by mutableStateOf<ScooterModel?>(null)
    private set
  var needsModelPick by mutableStateOf(false)
    private set
  var suggestedModel by mutableStateOf<ScooterModel?>(null)
    private set
  var savedScooters by mutableStateOf(loadSavedScooters())
    private set
  var connectedAddress by mutableStateOf<String?>(null)
    private set

  var limitValue by mutableStateOf(prefs.getInt("limitValue", 22).coerceIn(model.minKmh, model.maxKmh))
    private set
  var lastSentLimit by mutableStateOf<Int?>(null)
    private set
  var sentTick by mutableStateOf(0)
    private set
  var lastMode by mutableStateOf<String?>(null)
    private set

  var idleTimeoutSec by mutableStateOf(prefs.getInt("idleTimeoutSec", 25).coerceIn(1, 120))
    private set
  var autoResetKmh by mutableStateOf(prefs.getInt("autoResetLimitKmh", 22).coerceIn(model.minKmh, model.maxKmh))
    private set
  var rideActive by mutableStateOf(false)
    private set
  var isMoving by mutableStateOf(false)
    private set
  var idleSeconds by mutableStateOf(0)
    private set
  var locState by mutableStateOf(LocState.STANDBY)
    private set
  var lastLocation by mutableStateOf("-")
    private set

  private val btAdapter: BluetoothAdapter? =
    (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
  private val locationManager: LocationManager =
    app.getSystemService(Context.LOCATION_SERVICE) as LocationManager

  private var gatt: BluetoothGatt? = null
  private var selectedChar: BluetoothGattCharacteristic? = null
  private var writableChars: List<BluetoothGattCharacteristic> = emptyList()
  private val notifyQueue = ArrayDeque<BluetoothGattCharacteristic>()
  private val writeQueue = ArrayDeque<ByteArray>()
  private var writeBusy = false
  private var discoveryStarted = false
  private var userDisconnect = false
  private var lastDevice: FoundDevice? = null

  private val found = LinkedHashMap<String, FoundDevice>()
  private val parser = FrameParser()
  private val framesBuf = HashMap<Int, FrameInfo>()
  private val recentFrames = HashMap<Int, ArrayDeque<List<Int>>>()
  private val logBuf = ArrayDeque<String>()
  private var publishPending = false

  private var anchorLocation: Location? = null
  private var lastMovementMs = 0L
  private var idleSinceMs: Long? = null
  private var lastAppliedLimit: Int? = null

  private val stopScanRunnable = Runnable { stopScan() }
  private val connectTimeout = Runnable {
    log("ERR connect timeout")
    onConnectFailed(-1)
  }
  private val discoveryFallback = Runnable {
    gatt?.let { startDiscovery(it) }
  }
  private val notifyWatchdog = Runnable {
    if (gatt != null && link == LinkState.CONNECTING) finishSetup()
  }
  private val writeWatchdog = Runnable {
    writeBusy = false
    pumpWrites()
  }
  private val reconnectRunnable = Runnable {
    lastDevice?.let { openGatt(it) }
  }
  private val demoRunnable = object : Runnable {
    private var v = 41.2f
    private var a = 2.0f
    override fun run() {
      if (!demoTelemetry) return
      val rnd = java.util.Random()
      a = (a + (rnd.nextFloat() - 0.45f) * 2.5f).coerceIn(-3f, 18f)
      v = (v - a * 0.004f + (rnd.nextFloat() - 0.5f) * 0.1f).coerceIn(33f, 42f)
      val pct = Math.round((v - 33f) / (42f - 33f) * 100f).coerceIn(0, 100)
      telemetry = ScooterTelemetry(voltageV = v, currentA = a, batteryPct = pct)
      main.postDelayed(this, 500L)
    }
  }

  private val watchdog = object : Runnable {
    override fun run() {
      if (rideActive) {
        tick()
        main.postDelayed(this, 1000L)
      }
    }
  }

  private fun loadLang(): AppLang {
    return when (prefs.getString("lang", null)) {
      "de" -> AppLang.DE
      "en" -> AppLang.EN
      else -> if (Locale.getDefault().language == "de") AppLang.DE else AppLang.EN
    }
  }

  fun toggleLang() {
    lang = if (lang == AppLang.EN) AppLang.DE else AppLang.EN
    prefs.edit().putString("lang", if (lang == AppLang.DE) "de" else "en").apply()
  }

  private fun loadSavedScooters(): List<SavedScooter> {
    val addrs = prefs.getStringSet("savedAddrs", emptySet()) ?: emptySet()
    return addrs.mapNotNull { a ->
      val id = prefs.getString("model_$a", null) ?: return@mapNotNull null
      SavedScooter(a, id, prefs.getString("btname_$a", null))
    }.sortedBy { it.model.fullName }
  }

  fun savedFor(address: String): SavedScooter? = savedScooters.firstOrNull { it.address == address }

  private fun applyModel(m: ScooterModel) {
    model = m
    prefs.edit().putString("lastModelId", m.id).apply()
    val l = limitValue.coerceIn(m.minKmh, m.maxKmh)
    if (l != limitValue) {
      limitValue = l
      prefs.edit().putInt("limitValue", l).apply()
    }
    val r = autoResetKmh.coerceIn(m.minKmh, m.maxKmh)
    if (r != autoResetKmh) setAutoReset(r)
  }

  /** Merkt sich, welcher E-Roller hinter dem verbundenen Bluetooth-Gerät steckt. */
  fun assignModel(m: ScooterModel) {
    val addr = connectedAddress ?: return
    val addrs = HashSet(prefs.getStringSet("savedAddrs", emptySet()) ?: emptySet())
    addrs.add(addr)
    val edit = prefs.edit()
      .putStringSet("savedAddrs", addrs)
      .putString("model_$addr", m.id)
    val bt = lastDevice?.name
    if (bt != null) edit.putString("btname_$addr", bt)
    edit.apply()
    savedScooters = loadSavedScooters()
    connectedModel = m
    needsModelPick = false
    applyModel(m)
    log("Saved " + addr + " as " + m.fullName)
  }

  fun changeModel() {
    if (connectedAddress != null) needsModelPick = true
  }

  fun forgetScooter(address: String) {
    val addrs = HashSet(prefs.getStringSet("savedAddrs", emptySet()) ?: emptySet())
    addrs.remove(address)
    prefs.edit()
      .putStringSet("savedAddrs", addrs)
      .remove("model_$address")
      .remove("btname_$address")
      .apply()
    savedScooters = loadSavedScooters()
    if (connectedAddress == address) {
      connectedModel = null
      needsModelPick = link == LinkState.CONNECTED
    }
    log("Forgot " + address)
  }

  /** Verbindet direkt mit einem gespeicherten Roller, ohne erst die ganze Liste zu durchsuchen. */
  fun connectSaved(s: SavedScooter) {
    if (link != LinkState.OFFLINE && link != LinkState.SCANNING) return
    if (!hasBtPermissions()) {
      notice = Notice.NO_PERMISSION
      return
    }
    val adapter = btAdapter
    if (adapter == null || !adapter.isEnabled) {
      notice = Notice.BT_OFF
      return
    }
    val dev = try {
      adapter.getRemoteDevice(s.address)
    } catch (e: Exception) {
      log("ERR address: " + e.message)
      return
    }
    if (link == LinkState.SCANNING) {
      stopScanQuietly()
      link = LinkState.OFFLINE
    }
    connect(found[s.address] ?: FoundDevice(s.address, s.btName, 0, dev))
  }

  fun setDemo(on: Boolean) {
    demoTelemetry = on
    main.removeCallbacks(demoRunnable)
    if (on) {
      main.post(demoRunnable)
      log("Demo telemetry on")
    } else {
      telemetry = ScooterTelemetry()
      log("Demo telemetry off")
    }
  }

  private fun ui(block: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post { block() }
  }

  fun log(line: String) {
    ui {
      logBuf.addFirst(timeFmt.format(Date()) + "  " + line)
      while (logBuf.size > 120) logBuf.removeLast()
      schedulePublish()
    }
  }

  fun clearLog() {
    logBuf.clear()
    logLines = emptyList()
  }

  private fun schedulePublish() {
    if (publishPending) return
    publishPending = true
    main.postDelayed({
      publishPending = false
      frames = HashMap(framesBuf)
      logLines = logBuf.toList()
      val known = savedScooters.map { it.address }.toSet()
      devices = found.values.sortedWith(compareByDescending<FoundDevice> { it.address in known }.thenByDescending { it.rssi })
    }, 300L)
  }

  private fun granted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED

  fun hasBtPermissions(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      granted(Manifest.permission.BLUETOOTH_SCAN) && granted(Manifest.permission.BLUETOOTH_CONNECT)
    } else {
      granted(Manifest.permission.ACCESS_FINE_LOCATION)
    }

  private fun hasConnectPermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || granted(Manifest.permission.BLUETOOTH_CONNECT)

  fun hasFineLocation(): Boolean = granted(Manifest.permission.ACCESS_FINE_LOCATION)

  fun hasRidePermissions(): Boolean {
    if (!hasFineLocation()) return false
    if (!hasConnectPermission()) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      !granted(Manifest.permission.POST_NOTIFICATIONS)
    ) {
      return false
    }
    return true
  }

  fun isBluetoothOn(): Boolean = btAdapter?.isEnabled == true

  private fun keyOf(c: BluetoothGattCharacteristic): String =
    c.service.uuid.toString() + "/" + c.uuid.toString()

  private fun shortUuid(u: UUID): String {
    val s = u.toString().uppercase(Locale.US)
    return if (s.endsWith("-0000-1000-8000-00805F9B34FB")) s.substring(4, 8) else s.substring(0, 8) + "..."
  }

  fun startScan() {
    if (link != LinkState.OFFLINE) return
    if (!hasBtPermissions()) {
      notice = Notice.NO_PERMISSION
      return
    }
    val adapter = btAdapter
    if (adapter == null || !adapter.isEnabled) {
      notice = Notice.BT_OFF
      return
    }
    val scanner = adapter.bluetoothLeScanner
    if (scanner == null) {
      notice = Notice.BT_OFF
      return
    }
    notice = null
    found.clear()
    devices = emptyList()
    try {
      val settings = ScanSettings.Builder()
        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
        .build()
      scanner.startScan(null, settings, scanCallback)
      link = LinkState.SCANNING
      main.removeCallbacks(stopScanRunnable)
      main.postDelayed(stopScanRunnable, 25_000L)
      log("Scan started")
    } catch (e: Exception) {
      notice = Notice.SCAN_FAILED
      noticeCode = 0
      log("ERR scan: " + e.message)
    }
  }

  fun stopScan() {
    main.removeCallbacks(stopScanRunnable)
    if (link != LinkState.SCANNING) return
    stopScanQuietly()
    link = LinkState.OFFLINE
    log("Scan stopped")
  }

  private fun stopScanQuietly() {
    main.removeCallbacks(stopScanRunnable)
    try {
      btAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
    } catch (e: Exception) {
      log("ERR stopScan: " + e.message)
    }
  }

  private val scanCallback = object : ScanCallback() {
    override fun onScanResult(callbackType: Int, result: ScanResult) {
      handleScanResult(result)
    }

    override fun onScanFailed(errorCode: Int) {
      ui {
        log("ERR scan failed ($errorCode)")
        if (link == LinkState.SCANNING) link = LinkState.OFFLINE
        notice = Notice.SCAN_FAILED
        noticeCode = errorCode
      }
    }
  }

  private fun handleScanResult(r: ScanResult) {
    val address: String = r.device.address ?: return
    val fromRecord = r.scanRecord?.deviceName
    val name: String? = if (!fromRecord.isNullOrBlank()) fromRecord else deviceNameOrNull(r.device)
    val old = found[address]
    found[address] = FoundDevice(address, name ?: old?.name, r.rssi, r.device)
    schedulePublish()
  }

  private fun deviceNameOrNull(d: BluetoothDevice): String? {
    return try {
      d.name
    } catch (e: SecurityException) {
      null
    }
  }

  fun connect(d: FoundDevice) {
    if (!hasBtPermissions() || !hasConnectPermission()) {
      notice = Notice.NO_PERMISSION
      return
    }
    stopScanQuietly()
    lastDevice = d
    reconnectAttempt = 0
    userDisconnect = false
    notice = null
    openGatt(d)
  }

  private fun openGatt(d: FoundDevice) {
    closeGatt()
    resetSession()
    deviceName = d.name ?: d.address
    connectedAddress = d.address
    connectedModel = savedFor(d.address)?.model
    needsModelPick = false
    link = LinkState.CONNECTING
    main.removeCallbacks(connectTimeout)
    main.postDelayed(connectTimeout, 15_000L)
    try {
      gatt = d.device.connectGatt(app, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
      log("Connecting to " + (deviceName ?: ""))
    } catch (e: Exception) {
      log("ERR connect: " + e.message)
      onConnectFailed(-2)
    }
  }

  fun disconnect() {
    userDisconnect = true
    main.removeCallbacks(reconnectRunnable)
    cancelSetupTimers()
    closeGatt()
    resetSession()
    reconnectAttempt = 0
    needsModelPick = false
    link = LinkState.OFFLINE
    log("Disconnected")
  }

  private fun closeGatt() {
    val g = gatt ?: return
    gatt = null
    try {
      g.disconnect()
    } catch (e: Exception) {
      log("ERR disconnect: " + e.message)
    }
    main.postDelayed({ safeClose(g) }, 700L)
  }

  private fun safeClose(g: BluetoothGatt) {
    try {
      g.close()
    } catch (e: Exception) {
      log("ERR close: " + e.message)
    }
  }

  private fun cancelSetupTimers() {
    main.removeCallbacks(connectTimeout)
    main.removeCallbacks(discoveryFallback)
    main.removeCallbacks(notifyWatchdog)
    main.removeCallbacks(writeWatchdog)
  }

  private fun resetSession() {
    parser.reset()
    framesBuf.clear()
    recentFrames.clear()
    frames = emptyMap()
    speedKmh = null
    if (!demoTelemetry) telemetry = ScooterTelemetry()
    ready = false
    selectedChar = null
    selectedCharKey = null
    writableChars = emptyList()
    charChoices = emptyList()
    notifyQueue.clear()
    writeQueue.clear()
    writeBusy = false
    discoveryStarted = false
  }

  private fun onConnectFailed(code: Int) {
    cancelSetupTimers()
    val g = gatt
    gatt = null
    if (g != null) safeClose(g)
    val wasReady = ready
    resetSession()
    if (userDisconnect) {
      link = LinkState.OFFLINE
      return
    }
    log("Link down (status $code)")
    val dev = lastDevice
    if (dev != null && reconnectAttempt < MAX_RECONNECT) {
      reconnectAttempt += 1
      link = LinkState.CONNECTING
      main.removeCallbacks(reconnectRunnable)
      main.postDelayed(reconnectRunnable, 1500L * reconnectAttempt)
    } else {
      link = LinkState.OFFLINE
      reconnectAttempt = 0
      notice = if (wasReady) Notice.LINK_LOST else Notice.CONNECT_FAILED
      noticeCode = code
    }
  }

  private fun onConnState(g: BluetoothGatt, status: Int, newState: Int) {
    if (g !== gatt) {
      safeClose(g)
      return
    }
    if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
      log("Link up")
      discoveryStarted = false
      val asked = try {
        g.requestMtu(185)
      } catch (e: Exception) {
        false
      }
      if (asked) {
        main.postDelayed(discoveryFallback, 1500L)
      } else {
        startDiscovery(g)
      }
    } else {
      onConnectFailed(status)
    }
  }

  private fun startDiscovery(g: BluetoothGatt) {
    if (g !== gatt || discoveryStarted) return
    discoveryStarted = true
    main.removeCallbacks(discoveryFallback)
    val ok = try {
      g.discoverServices()
    } catch (e: Exception) {
      false
    }
    if (!ok) {
      log("ERR discoverServices")
      onConnectFailed(-3)
    }
  }

  private fun onServices(g: BluetoothGatt, status: Int) {
    if (g !== gatt) return
    if (status != BluetoothGatt.GATT_SUCCESS) {
      log("ERR services ($status)")
      onConnectFailed(status)
      return
    }

    val writable = ArrayList<BluetoothGattCharacteristic>()
    val notifiers = ArrayList<BluetoothGattCharacteristic>()
    for (service in g.services) {
      if (service.uuid in SKIP_SERVICES) continue
      for (ch in service.characteristics) {
        val p = ch.properties
        val canWrite = BluetoothGattCharacteristic.PROPERTY_WRITE or
          BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE
        val canNotify = BluetoothGattCharacteristic.PROPERTY_NOTIFY or
          BluetoothGattCharacteristic.PROPERTY_INDICATE
        if ((p and canWrite) != 0) writable.add(ch)
        if ((p and canNotify) != 0) notifiers.add(ch)
      }
    }

    val saved = prefs.getString("charKey", null)
    val notifyServices = notifiers.map { it.service.uuid }.toSet()
    val chosen: BluetoothGattCharacteristic? =
      writable.firstOrNull { keyOf(it) == saved }
        ?: writable.firstOrNull { it.service.uuid in notifyServices }
        ?: writable.firstOrNull()

    writableChars = writable
    charChoices = writable.map { CharChoice(keyOf(it), shortUuid(it.uuid)) }
    selectedChar = chosen
    selectedCharKey = if (chosen != null) keyOf(chosen) else null
    log("Services ok: " + writable.size + " writable, " + notifiers.size + " notify")

    notifyQueue.clear()
    for (n in notifiers) notifyQueue.addLast(n)
    nextNotify(g)
  }

  private fun nextNotify(g: BluetoothGatt) {
    while (true) {
      val c = notifyQueue.removeFirstOrNull()
      if (c == null) {
        finishSetup()
        return
      }
      try {
        g.setCharacteristicNotification(c, true)
        val cccd = c.getDescriptor(CCCD_UUID)
        if (cccd != null) {
          val value = if ((c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
          } else {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
          }
          if (writeDescriptor(g, cccd, value)) {
            main.removeCallbacks(notifyWatchdog)
            main.postDelayed(notifyWatchdog, 3000L)
            return
          }
        }
      } catch (e: Exception) {
        log("ERR notify: " + e.message)
      }
    }
  }

  @Suppress("DEPRECATION")
  private fun writeDescriptor(g: BluetoothGatt, d: BluetoothGattDescriptor, value: ByteArray): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      g.writeDescriptor(d, value) == BluetoothStatusCodes.SUCCESS
    } else {
      d.value = value
      g.writeDescriptor(d)
    }
  }

  private fun finishSetup() {
    main.removeCallbacks(notifyWatchdog)
    main.removeCallbacks(connectTimeout)
    reconnectAttempt = 0
    ready = selectedChar != null
    link = LinkState.CONNECTED
    val known = connectedModel
    if (known != null) {
      applyModel(known)
      needsModelPick = false
      log("Known scooter: " + known.fullName)
    } else {
      suggestedModel = ScooterModels.guess(lastDevice?.name)
      needsModelPick = true
    }
    if (ready) {
      notice = null
      log("Ready")
    } else {
      notice = Notice.NO_CHARACTERISTIC
      log("No writable characteristic found")
    }
  }

  fun chooseChar(key: String) {
    val c = writableChars.firstOrNull { keyOf(it) == key } ?: return
    selectedChar = c
    selectedCharKey = key
    ready = gatt != null && link == LinkState.CONNECTED
    if (ready) notice = null
    prefs.edit().putString("charKey", key).apply()
    log("Using characteristic " + c.uuid.toString())
  }

  private val gattCallback = object : BluetoothGattCallback() {
    override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
      ui { onConnState(g, status, newState) }
    }

    override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
      ui { startDiscovery(g) }
    }

    override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
      ui { onServices(g, status) }
    }

    override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
      ui {
        if (g === gatt) nextNotify(g)
      }
    }

    override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
      ui { onWriteDone(status) }
    }

    @Deprecated("Deprecated in Java")
    override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
      @Suppress("DEPRECATION")
      val data = characteristic.value
      if (data != null) handleIncoming(data)
    }

    override fun onCharacteristicChanged(
      g: BluetoothGatt,
      characteristic: BluetoothGattCharacteristic,
      value: ByteArray,
    ) {
      handleIncoming(value)
    }
  }

  fun sendCmd(c: Cmd) {
    val payload = hexToBytes(c.hex)
    if (payload == null) {
      log("ERR invalid hex: " + c.hex)
      return
    }
    if (sendBytes(payload, c.name) && Commands.modes.contains(c)) lastMode = c.name
  }

  fun sendHex(hex: String): Boolean {
    val payload = hexToBytes(hex)
    if (payload == null) {
      log("ERR invalid hex")
      return false
    }
    return sendBytes(payload, null)
  }

  fun setSpeedLimit(kmh: Int, auto: Boolean = false) {
    val v = kmh.coerceIn(model.minKmh, model.maxKmh)
    limitValue = v
    prefs.edit().putInt("limitValue", v).apply()
    val label = if (auto) "auto limit $v km/h" else "limit $v km/h"
    if (sendBytes(speedLimitFrame(v), label)) {
      lastSentLimit = v
      sentTick += 1
      lastAppliedLimit = v
      if (!auto && !isMoving) idleSinceMs = System.currentTimeMillis()
    }
  }

  private fun sendBytes(payload: ByteArray, label: String?): Boolean {
    if (!ready || gatt == null || selectedChar == null) {
      log("ERR not connected")
      return false
    }
    writeQueue.addLast(payload)
    log("TX " + bytesToHex(payload) + (if (label != null) " ($label)" else ""))
    pumpWrites()
    return true
  }

  private fun pumpWrites() {
    if (writeBusy) return
    val payload = writeQueue.removeFirstOrNull() ?: return
    val g = gatt
    val c = selectedChar
    if (g == null || c == null) {
      writeQueue.clear()
      return
    }
    writeBusy = true
    if (doWrite(g, c, payload)) {
      main.removeCallbacks(writeWatchdog)
      main.postDelayed(writeWatchdog, 600L)
    } else {
      writeBusy = false
      writeQueue.clear()
      log("ERR write failed")
    }
  }

  @Suppress("DEPRECATION")
  private fun doWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, payload: ByteArray): Boolean {
    val type = if ((c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) {
      BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
    } else {
      BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
    }
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        g.writeCharacteristic(c, payload, type) == BluetoothStatusCodes.SUCCESS
      } else {
        c.writeType = type
        c.value = payload
        g.writeCharacteristic(c)
      }
    } catch (e: SecurityException) {
      false
    }
  }

  private fun onWriteDone(status: Int) {
    main.removeCallbacks(writeWatchdog)
    writeBusy = false
    if (status != BluetoothGatt.GATT_SUCCESS) log("ERR write status $status")
    pumpWrites()
  }

  private fun handleIncoming(data: ByteArray) {
    ui {
      log("RX " + bytesToHex(data))
      for (frame in parser.feed(data)) onFrame(frame)
    }
  }

  private fun onFrame(frame: List<Int>) {
    if (frame.size < 7) return
    val cmd = frame[2]
    val prev = framesBuf[cmd]?.count ?: 0
    framesBuf[cmd] = FrameInfo(intsToHex(frame), prev + 1)
    val recent = recentFrames.getOrPut(cmd) { ArrayDeque() }
    recent.addLast(frame)
    while (recent.size > 40) recent.removeFirst()
    schedulePublish()

    if (!demoTelemetry) {
      val vs = parseValueSource(voltCmd, voltOffset, voltBytes, voltDiv, false)
      val cs = parseValueSource(curCmd, curOffset, curBytes, curDiv, curSigned)
      val bs = parseValueSource(batCmd, batOffset, "1", "1", false)
      val volt = extractValue(frame, vs)
      val cur = extractValue(frame, cs)
      val bat = extractValue(frame, bs)?.let { if (it in 0.0..100.0) it.toInt() else null }
      if (volt != null || cur != null || bat != null) {
        val next = ScooterTelemetry(
          voltageV = volt?.toFloat() ?: telemetry.voltageV,
          currentA = cur?.toFloat() ?: telemetry.currentA,
          batteryPct = bat ?: telemetry.batteryPct,
        )
        if (next != telemetry) telemetry = next
      }
    }

    val source = parseSpeedSource(speedCmd, speedOffset, speedBytes, speedDiv)
    val v = extractSpeed(frame, source) ?: return
    if (speedKmh != v) speedKmh = v
    if (v >= 1.0 && rideActive) markMovingNow()
    evaluateMovement()
  }

  val recentFrameCount: Int get() = recentFrames.values.maxOfOrNull { it.size } ?: 0

  private fun recentSnapshot(): Map<Int, List<List<Int>>> = recentFrames.mapValues { it.value.toList() }

  fun voltageCandidates(): List<ValueCandidate> = findVoltageCandidates(recentSnapshot())

  fun currentCandidates(): List<ValueCandidate> = findCurrentCandidates(recentSnapshot())

  fun applyVoltage(c: ValueCandidate) {
    if (demoTelemetry) setDemo(false)
    voltCmd = c.cmdHex
    voltOffset = c.offset.toString()
    voltBytes = c.bytes.toString()
    voltDiv = c.divText
    saveSpeedSource()
    log("Voltage source CMD " + c.cmdHex + " offset " + c.offset + " bytes " + c.bytes + " div " + c.divText)
  }

  fun applyCurrent(c: ValueCandidate) {
    if (demoTelemetry) setDemo(false)
    curCmd = c.cmdHex
    curOffset = c.offset.toString()
    curBytes = c.bytes.toString()
    curDiv = c.divText
    curSigned = true
    saveSpeedSource()
    log("Current source CMD " + c.cmdHex + " offset " + c.offset + " bytes " + c.bytes + " div " + c.divText)
  }

  fun saveSpeedSource() {
    prefs.edit()
      .putString("speedCmd", speedCmd)
      .putString("speedOffset", speedOffset)
      .putString("speedBytes", speedBytes)
      .putString("speedDiv", speedDiv)
      .putString("voltCmd_v2", voltCmd)
      .putString("voltOffset_v2", voltOffset)
      .putString("voltBytes_v2", voltBytes)
      .putString("voltDiv_v2", voltDiv)
      .putString("curCmd_v2", curCmd)
      .putString("curOffset_v2", curOffset)
      .putString("curBytes_v2", curBytes)
      .putString("curDiv_v2", curDiv)
      .putBoolean("curSigned_v2", curSigned)
      .putString("batCmd", batCmd)
      .putString("batOffset", batOffset)
      .apply()
  }

  fun setIdleTimeout(sec: Int) {
    idleTimeoutSec = sec.coerceIn(1, 120)
    prefs.edit().putInt("idleTimeoutSec", idleTimeoutSec).apply()
  }

  fun setAutoReset(kmh: Int) {
    autoResetKmh = kmh.coerceIn(model.minKmh, model.maxKmh)
    prefs.edit().putInt("autoResetLimitKmh", autoResetKmh).apply()
  }

  fun startRide() {
    if (rideActive) return
    rideActive = true
    isMoving = false
    lastMovementMs = 0L
    anchorLocation = null
    idleSinceMs = System.currentTimeMillis()
    idleSeconds = 0
    startLocation()
    CopDetectionService.start(app)
    main.removeCallbacks(watchdog)
    main.postDelayed(watchdog, 1000L)
    log("Ride started")
    evaluateMovement()
  }

  fun stopRide() {
    if (!rideActive) return
    rideActive = false
    isMoving = false
    idleSinceMs = null
    idleSeconds = 0
    anchorLocation = null
    gpsKmh = null
    main.removeCallbacks(watchdog)
    try {
      locationManager.removeUpdates(locationListener)
    } catch (e: Exception) {
      log("ERR location stop: " + e.message)
    }
    locState = LocState.STANDBY
    CopDetectionService.stop(app)
    log("Ride stopped")
  }

  private fun startLocation() {
    if (!hasFineLocation()) {
      locState = LocState.NO_PERMISSION
      return
    }
    try {
      if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
        locState = LocState.GPS_OFF
        return
      }
      locationManager.requestLocationUpdates(
        LocationManager.GPS_PROVIDER,
        1000L,
        0f,
        locationListener,
        Looper.getMainLooper(),
      )
      locState = LocState.ACTIVE
    } catch (e: Exception) {
      locState = LocState.NO_PERMISSION
      log("ERR location: " + e.message)
    }
  }

  private val locationListener = object : LocationListener {
    override fun onLocationChanged(location: Location) {
      onLocation(location)
    }

    override fun onProviderEnabled(provider: String) {
      if (rideActive) startLocation()
    }

    override fun onProviderDisabled(provider: String) {
      if (rideActive) locState = LocState.GPS_OFF
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
    }
  }

  private fun onLocation(loc: Location) {
    if (!rideActive) return
    lastLocation = String.format(Locale.US, "%.5f, %.5f", loc.latitude, loc.longitude)
    gpsKmh = if (loc.hasSpeed()) loc.speed * 3.6 else null

    val highSpeed = loc.hasSpeed() && loc.speed > 1.2f
    var movedByDistance = false
    val anchor = anchorLocation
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
    if (highSpeed || movedByDistance) markMovingNow()
    evaluateMovement()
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

  private fun tick() {
    evaluateMovement()
    val since = idleSinceMs
    if (since == null) {
      idleSeconds = 0
      return
    }
    val now = System.currentTimeMillis()
    idleSeconds = ((now - since) / 1000L).toInt()
    if (ready && (now - since) >= idleTimeoutSec * 1000L) {
      val target = autoResetKmh
      if (lastAppliedLimit != target) {
        log("Idle " + idleTimeoutSec + "s -> limit " + target + " km/h")
        setSpeedLimit(target, auto = true)
      }
      idleSinceMs = System.currentTimeMillis()
    }
  }
}
