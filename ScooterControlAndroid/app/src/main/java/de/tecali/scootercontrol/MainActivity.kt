package de.tecali.scootercontrol

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.le.ScanResult
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ctrl = ScooterController.get(this)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = ThemeColors.Primary,
                    onPrimary = ThemeColors.Bg,
                    background = ThemeColors.Bg,
                    onBackground = ThemeColors.Text,
                    surface = ThemeColors.Card,
                    onSurface = ThemeColors.Text,
                    outline = ThemeColors.Glow
                )
            ) {
                ScooterScreen(ctrl)
            }
        }
    }
}

fun btPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

fun ridePermissions(): Array<String> {
    val list = mutableListOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        list.add(Manifest.permission.BLUETOOTH_SCAN)
        list.add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        list.add(Manifest.permission.POST_NOTIFICATIONS)
    }
    return list.toTypedArray()
}

@SuppressLint("MissingPermission")
fun ScanResult.nameOrNull(): String? =
    try {
        device.name ?: scanRecord?.deviceName
    } catch (e: SecurityException) {
        scanRecord?.deviceName
    }

@Composable
fun ScooterScreen(ctrl: ScooterController) {
    val de = ctrl.lang == AppLang.DE
    var customHex by remember { mutableStateOf("") }
    var showUnnamed by remember { mutableStateOf(false) }

    val btLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        if (res.values.all { it }) ctrl.startScan()
    }

    val rideLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        ctrl.startRide()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ThemeColors.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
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
                NeonPillButton(text = if (de) "EN" else "DE") { ctrl.toggleLang() }
            }
        }

        item {
            NeonCard {
                SectionHdr("COP DETECTION RIDE")
                Text(
                    text = when {
                        !ctrl.rideActive -> if (de) "Status: INAKTIV – erst starten" else "Status: INACTIVE – start first"
                        ctrl.isMoving -> if (de) "Status: BEWEGUNG ERKANNT" else "Status: MOVEMENT DETECTED"
                        else -> if (de) "Status: STILLSTAND (10s Reset auf 22 km/h)" else "Status: IDLE (10s reset to 22 km/h)"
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
                NeonPillButton(
                    text = if (ctrl.rideActive) "Stop Cop Detection Ride" else "Start Cop Detection Ride",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (ctrl.rideActive) ctrl.stopRide() else rideLauncher.launch(ridePermissions())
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
                    if (ctrl.writableChars.size > 1) {
                        Text(
                            text = if (de) "Schreib-Characteristic:" else "Write characteristic:",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = ThemeColors.Text.copy(alpha = 0.8f)
                        )
                        ctrl.writableChars.forEach { ch ->
                            val id = ch.uuid.toString().uppercase()
                            Text(
                                text = (if (id == ctrl.selectedCharUuid) "● " else "○ ") + id.take(8),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = ThemeColors.Primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { ctrl.selectChar(ch) }
                                    .padding(vertical = 4.dp)
                            )
                        }
                    }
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
                            btLauncher.launch(btPermissions())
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

                    ctrl.scanResults.forEach { res ->
                        val name = res.nameOrNull()
                        if (showUnnamed || name != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { ctrl.connect(res.device) }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = name ?: res.device.address,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = ThemeColors.Primary
                                )
                                Text(
                                    text = "${res.rssi} dBm",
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
        }

        item {
            NeonCard {
                SectionHdr(if (de) "LIVE-DATEN" else "LIVE DATA")
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    SpeedGauge(ctrl.speedKmh)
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
                                text = "CMD %02X x%d: %s".format(cmd, f.count, spacedHex(f.hex)),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = ThemeColors.Text
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HexField(ctrl.speedCmd, "CMD", Modifier.weight(1f)) {
                        ctrl.speedCmd = it
                        ctrl.saveSpeedSource()
                    }
                    HexField(ctrl.speedOffset, "Byte", Modifier.weight(1f)) {
                        ctrl.speedOffset = it
                        ctrl.saveSpeedSource()
                    }
                    HexField(ctrl.speedBytes, "Bytes", Modifier.weight(1f)) {
                        ctrl.speedBytes = it
                        ctrl.saveSpeedSource()
                    }
                    HexField(ctrl.speedDiv, "Div", Modifier.weight(1f)) {
                        ctrl.speedDiv = it
                        ctrl.saveSpeedSource()
                    }
                }
            }
        }

        item {
            NeonCard {
                SectionHdr(if (de) "TEMPOLIMIT" else "SPEED LIMIT")
                SpeedSlider(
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
                HexField(customHex, "HEX", Modifier.fillMaxWidth()) { customHex = it }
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
                    Text(
                        text = "> LOG",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = ThemeColors.Primary
                    )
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
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = ThemeColors.Glow,
                spotColor = ThemeColors.Glow
            )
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
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.4f
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(ThemeColors.Card)
            .border(1.dp, ThemeColors.Primary.copy(alpha = alpha), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = ThemeColors.Primary.copy(alpha = alpha)
        )
    }
}

@Composable
fun CommandGrid(items: List<Cmd>, enabled: Boolean, onCmd: (Cmd) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { rowItems ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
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
fun fieldColors(): TextFieldColors =
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = ThemeColors.Text,
        unfocusedTextColor = ThemeColors.Text,
        focusedBorderColor = ThemeColors.Primary,
        unfocusedBorderColor = ThemeColors.Glow,
        cursorColor = ThemeColors.Primary,
        focusedLabelColor = ThemeColors.Primary,
        unfocusedLabelColor = ThemeColors.Text
    )

@Composable
fun HexField(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = ThemeColors.Text),
        colors = fieldColors(),
        singleLine = true,
        modifier = modifier
    )
}

@Composable
fun SpeedGauge(speed: Double?) {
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
                text = speed?.let { "%.1f".format(it) } ?: "--",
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
fun SpeedSlider(
    value: Int,
    range: IntRange,
    enabled: Boolean,
    onCommit: (Int) -> Unit
) {
    var draft by remember(value) { mutableStateOf(value) }
    val span = (range.last - range.first).toFloat()
    val fraction = ((draft - range.first) / span).coerceIn(0f, 1f)
    val alpha = if (enabled) 1f else 0.4f

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(ThemeColors.Bg)
            .border(1.dp, ThemeColors.Primary.copy(alpha = alpha), RoundedCornerShape(24.dp))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val w = size.width.toFloat()
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        draft = (range.first + (o.x / w).coerceIn(0f, 1f) * span).roundToInt()
                    },
                    onDragEnd = { onCommit(draft) },
                    onDragCancel = { },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        draft = (range.first + (change.position.x / w).coerceIn(0f, 1f) * span).roundToInt()
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(maxWidth * fraction.coerceAtLeast(0.18f))
                .background(
                    Brush.horizontalGradient(
                        listOf(ThemeColors.Primary.copy(alpha = 0.5f), ThemeColors.Primary)
                    )
                )
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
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
