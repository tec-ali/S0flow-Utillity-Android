package de.tecali.scootercontrol

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

fun linkText(s: LinkState, de: Boolean): String = when (s) {
  LinkState.OFFLINE -> tr(de, "Disconnected", "Getrennt")
  LinkState.SCANNING -> tr(de, "Searching…", "Suche läuft…")
  LinkState.CONNECTING -> tr(de, "Connecting…", "Verbinde…")
  LinkState.CONNECTED -> tr(de, "Connected", "Verbunden")
}

fun locText(s: LocState, de: Boolean): String = when (s) {
  LocState.STANDBY -> tr(de, "GPS ready", "GPS bereit")
  LocState.ACTIVE -> tr(de, "GPS active", "GPS aktiv")
  LocState.NO_PERMISSION -> tr(de, "No location permission, Bluetooth speed only", "Keine Standort-Freigabe, nur Bluetooth-Tempo")
  LocState.GPS_OFF -> tr(de, "Location is off, turn it on", "Standort ist aus, bitte einschalten")
}

fun noticeText(n: Notice, code: Int, de: Boolean): String = when (n) {
  Notice.BT_OFF -> tr(de, "Bluetooth is off. Turn it on and search again.", "Bluetooth ist aus. Schalte es ein und suche erneut.")
  Notice.NO_PERMISSION -> tr(de, "Permission missing. Allow Bluetooth and location in the app settings.", "Berechtigung fehlt. Erlaube Bluetooth und Standort in den App-Einstellungen.")
  Notice.SCAN_FAILED -> tr(de, "Search failed (code $code).", "Suche fehlgeschlagen (Code $code).")
  Notice.CONNECT_FAILED -> tr(
    de,
    "Could not connect (code $code). Move closer and check that the scooter is on and not connected to another phone.",
    "Verbindung fehlgeschlagen (Code $code). Geh näher ran und prüfe, ob der Scooter an ist und nicht mit einem anderen Handy verbunden ist.",
  )
  Notice.LINK_LOST -> tr(de, "Connection lost (code $code).", "Verbindung abgebrochen (Code $code).")
  Notice.NO_CHARACTERISTIC -> tr(de, "Connected, but no writable characteristic found.", "Verbunden, aber keine beschreibbare Characteristic gefunden.")
}

private fun launch(context: Context, intent: Intent) {
  try {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
  } catch (e: Exception) {
  }
}

fun openAppSettings(context: Context) {
  launch(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
}

fun openBluetoothSettings(context: Context) {
  launch(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
}

@Composable
private fun PageColumn(content: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
}

@Composable
fun HomePage(ctrl: ScooterController, de: Boolean, go: (Page) -> Unit) {
  val p = LocalPalette.current
  PageColumn {
    Reveal(0) {
      val shape = RoundedCornerShape(18.dp)
      Pressable(onClick = { go(Page.CONNECTION) }, modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(p.card)
            .border(1.dp, p.line, shape)
            .padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          StatusDot(
            color = if (ctrl.ready) p.a else p.sub,
            pulsing = ctrl.link == LinkState.SCANNING || ctrl.link == LinkState.CONNECTING,
          )
          Column(modifier = Modifier.weight(1f)) {
            TText(linkText(ctrl.link, de), size = 16, weight = FontWeight.SemiBold)
            TText(
              if (ctrl.link == LinkState.OFFLINE) {
                val first = ctrl.savedScooters.firstOrNull()
                if (first != null) tr(de, "Tap to connect · ", "Tippen zum Verbinden · ") + modelLabel(first.model, de)
                else tr(de, "Tap to connect", "Tippen zum Verbinden")
              } else {
                val m = ctrl.connectedModel
                if (m != null) modelLabel(m, de) + " · " + (ctrl.deviceName ?: "") else (ctrl.deviceName ?: "")
              },
              size = 13,
              color = p.sub,
              maxLines = 1,
            )
          }
          TText("›", size = 22, color = p.sub)
        }
      }
    }
    Reveal(1) {
      Card {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          SpeedGauge(speed = ctrl.speedKmh, limit = ctrl.limitValue, live = ctrl.ready, gaugeMax = maxOf(GAUGE_MAX, ctrl.model.maxKmh + 5f))
        }
        AnimatedVisibility(visible = ctrl.rideActive, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
          val gps = ctrl.gpsKmh
          TText(
            "GPS " + (if (gps == null) "--" else fmt1(gps)) + " km/h",
            modifier = Modifier.fillMaxWidth(),
            size = 13,
            color = p.sub,
            align = TextAlign.Center,
          )
        }
      }
    }
    if (ctrl.needsModelPick) {
      Reveal(1) {
        Pressable(onClick = { go(Page.CONNECTION) }, modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(p.a.copy(alpha = 0.12f))
              .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Filled.Info, p.a, size = 22.dp)
            TText(
              tr(de, "Which e-scooter is this? Tap to choose your model.", "Welcher E-Roller ist das? Tippe, um dein Modell zu wählen."),
              modifier = Modifier.weight(1f),
              size = 14,
              weight = FontWeight.Medium,
            )
            TText("›", size = 22, color = p.sub)
          }
        }
      }
    }
    Reveal(2) { TelemetryCard(ctrl, de) }
    Reveal(3) {
      Card(title = tr(de, "Speed limit", "Tempolimit") + " · " + modelLabel(ctrl.model, de)) {
        ValueSlider(
          value = ctrl.limitValue,
          min = ctrl.model.minKmh,
          max = ctrl.model.maxKmh,
          enabled = ctrl.ready,
          format = { v -> "$v km/h" },
          onCommit = { v -> ctrl.setSpeedLimit(v) },
          showBolt = true,
        )
        AnimatedContent(
          targetState = Pair(ctrl.lastSentLimit, ctrl.sentTick),
          transitionSpec = { (slideInVertically { h -> h } + fadeIn()) togetherWith fadeOut() },
          label = "sent",
        ) { pair ->
          val v = pair.first
          TText(
            if (v == null) tr(de, "No limit sent yet", "Noch kein Limit gesendet") else tr(de, "Sent: ", "Gesendet: ") + v + " km/h",
            size = 13,
            color = if (v == null) p.sub else p.a,
          )
        }
      }
    }
    Reveal(4) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        QuickTile(
          icon = Icons.Filled.LocationOn,
          title = "Cop Mode",
          value = if (ctrl.rideActive) tr(de, "On", "An") else tr(de, "Off", "Aus"),
          on = ctrl.rideActive,
          modifier = Modifier.weight(1f),
        ) { go(Page.COP) }
        QuickTile(
          icon = Icons.Filled.Settings,
          title = tr(de, "Ride mode", "Fahrmodus"),
          value = ctrl.lastMode ?: "–",
          on = ctrl.lastMode != null,
          modifier = Modifier.weight(1f),
        ) { go(Page.MODES) }
      }
    }
  }
}

@Composable
private fun QuickTile(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  value: String,
  on: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val p = LocalPalette.current
  val circle by animateColorAsState(if (on) p.a else p.a.copy(alpha = 0.12f), tween(250), label = "tile")
  val shape = RoundedCornerShape(18.dp)
  Pressable(onClick = onClick, modifier = modifier) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(p.card)
        .border(1.dp, p.line, shape)
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier.size(38.dp).clip(CircleShape).background(circle),
        contentAlignment = Alignment.Center,
      ) {
        Icon(icon, if (on) Color.White else p.a, size = 18.dp)
      }
      TText(title, size = 13, color = p.sub)
      TText(value, size = 18, weight = FontWeight.SemiBold, maxLines = 1)
    }
  }
}

@Composable
fun ConnectionPage(ctrl: ScooterController, de: Boolean, onScan: () -> Unit) {
  val p = LocalPalette.current
  val link = ctrl.link
  PageColumn {
    Reveal(0) {
      Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            AnimatedContent(
              targetState = link,
              transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
              label = "linkTitle",
            ) { s -> TText(linkText(s, de), size = 20, weight = FontWeight.Bold) }
            val name = ctrl.deviceName
            if (name != null && link != LinkState.OFFLINE) TText(name, size = 14, color = p.sub, maxLines = 1)
            if (link == LinkState.CONNECTING && ctrl.reconnectAttempt > 0) {
              TText(tr(de, "Retry ", "Versuch ") + ctrl.reconnectAttempt + "/" + MAX_RECONNECT, size = 13, color = p.warn)
            }
          }
          AnimatedVisibility(visible = link == LinkState.SCANNING, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            RadarPulse(p.a)
          }
        }
        when (link) {
          LinkState.OFFLINE -> Btn(tr(de, "Search for scooter", "Scooter suchen"), onScan, icon = Icons.Filled.Search, primary = true)
          LinkState.SCANNING -> Btn(tr(de, "Stop search", "Suche stoppen"), { ctrl.stopScan() }, icon = Icons.Filled.Close)
          else -> Btn(tr(de, "Disconnect", "Trennen"), { ctrl.disconnect() }, icon = Icons.Filled.Close)
        }
        AnimatedVisibility(visible = ctrl.notice != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
          val n = ctrl.notice
          if (n != null) NoticeBanner(ctrl, de, n)
        }
      }
    }
    if (link == LinkState.CONNECTED) {
      Reveal(1) {
        val known = ctrl.connectedModel
        if (ctrl.needsModelPick || known == null) {
          Card(title = tr(de, "Which e-scooter is this?", "Welcher E-Roller ist das?")) {
            TText(
              tr(
                de,
                "Pick your model once. The app remembers this Bluetooth device and shows the model next time.",
                "Wähle dein Modell einmal aus. Die App merkt sich dieses Bluetooth-Gerät und zeigt beim nächsten Mal das Modell an.",
              ),
              size = 13,
              color = p.sub,
            )
            ModelPicker(de, ctrl.connectedModel?.id ?: ctrl.suggestedModel?.id, ctrl.suggestedModel?.id) { m -> ctrl.assignModel(m) }
          }
        } else {
          Card(title = tr(de, "Your e-scooter", "Dein E-Roller")) {
            InfoRow(tr(de, "Model", "Modell"), modelLabel(known, de))
            InfoRow(tr(de, "Speed range", "Tempobereich"), "${known.minKmh}–${known.maxKmh} km/h")
            InfoRow("Bluetooth", ctrl.connectedAddress ?: "")
            Btn(tr(de, "Change model", "Modell ändern"), { ctrl.changeModel() }, icon = Icons.Filled.Edit)
          }
        }
      }
    }
    if ((link == LinkState.SCANNING || link == LinkState.OFFLINE) && ctrl.savedScooters.isNotEmpty()) {
      Reveal(1) {
        Card(title = tr(de, "My e-scooters", "Meine E-Roller")) {
          for (s in ctrl.savedScooters) {
            key(s.address) {
              SavedRow(s, de, onConnect = { ctrl.connectSaved(s) }, onForget = { ctrl.forgetScooter(s.address) })
            }
          }
        }
      }
    }
    if (link == LinkState.SCANNING || link == LinkState.OFFLINE) {
      Reveal(2) {
        Card(title = tr(de, "Devices", "Geräte")) {
          if (ctrl.devices.isEmpty()) {
            TText(
              if (link == LinkState.SCANNING) tr(de, "Looking for devices… the scooter must be on.", "Suche Geräte… der Scooter muss an sein.")
              else tr(de, "No devices yet. Start a search.", "Noch keine Geräte. Starte eine Suche."),
              size = 14,
              color = p.sub,
            )
          }
          for (d in ctrl.devices) {
            key(d.address) { DeviceRow(d, de, ctrl.savedFor(d.address)?.model ?: ScooterModels.guess(d.name), ctrl.savedFor(d.address) != null) { ctrl.connect(d) } }
          }
        }
      }
    }
    if (link == LinkState.CONNECTED && ctrl.charChoices.size > 1) {
      Reveal(3) {
        Card(title = tr(de, "Write characteristic", "Schreib-Characteristic")) {
          ctrl.charChoices.chunked(3).forEach { rowItems ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              rowItems.forEach { c ->
                Btn(c.label, { ctrl.chooseChar(c.key) }, modifier = Modifier.weight(1f), selected = c.key == ctrl.selectedCharKey)
              }
              for (i in rowItems.size until 3) Box(Modifier.weight(1f))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DeviceRow(d: FoundDevice, de: Boolean, model: ScooterModel?, saved: Boolean, onClick: () -> Unit) {
  val p = LocalPalette.current
  val visible = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
  AnimatedVisibility(visibleState = visible, enter = fadeIn(tween(260)) + expandVertically()) {
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(p.raised)
          .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          if (model != null && saved) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              TText(modelLabel(model, de), size = 16, weight = FontWeight.SemiBold, color = p.a, maxLines = 1)
              Badge(tr(de, "Mine", "Meiner"))
            }
            TText((d.name ?: tr(de, "Unnamed", "Ohne Name")) + " · " + d.address, size = 12, color = p.sub, maxLines = 1)
          } else {
            TText(d.name ?: tr(de, "Unnamed", "Ohne Name"), size = 16, weight = FontWeight.SemiBold, maxLines = 1)
            TText(
              if (model != null) tr(de, "Maybe ", "Vermutlich ") + modelLabel(model, de) + " · " + d.address else d.address,
              size = 12,
              color = p.sub,
              maxLines = 1,
            )
          }
        }
        TText(d.rssi.toString() + " dBm", size = 12, color = p.sub)
        SignalBars(d.rssi)
      }
    }
  }
}

@Composable
private fun Badge(text: String) {
  val p = LocalPalette.current
  Box(
    modifier = Modifier
      .clip(RoundedCornerShape(8.dp))
      .background(p.a.copy(alpha = 0.15f))
      .padding(horizontal = 7.dp, vertical = 2.dp),
  ) { TText(text, size = 11, weight = FontWeight.SemiBold, color = p.a) }
}

@Composable
private fun SavedRow(s: SavedScooter, de: Boolean, onConnect: () -> Unit, onForget: () -> Unit) {
  val p = LocalPalette.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(p.raised)
      .padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      TText(modelLabel(s.model, de), size = 16, weight = FontWeight.SemiBold, maxLines = 1)
      TText((s.btName ?: "") + (if (s.btName != null) " · " else "") + s.address, size = 12, color = p.sub, maxLines = 1)
    }
    Btn(tr(de, "Connect", "Verbinden"), onConnect, primary = true, fill = false)
    Pressable(onClick = onForget) {
      Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Delete, p.sub, size = 18.dp) }
    }
  }
}

fun modelLabel(m: ScooterModel, de: Boolean): String =
  if (m.id == ScooterModels.generic.id) tr(de, "Other e-scooter", "Anderer E-Roller") else m.fullName

@Composable
fun ModelPicker(de: Boolean, selectedId: String?, suggestedId: String?, onPick: (ScooterModel) -> Unit) {
  val p = LocalPalette.current
  if (suggestedId != null) {
    val s = ScooterModels.byId(suggestedId)
    if (s != null) TText(tr(de, "Suggestion from the Bluetooth name: ", "Vorschlag anhand des Bluetooth-Namens: ") + modelLabel(s, de), size = 13, color = p.a)
  }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    ScooterModels.all.chunked(2).forEach { rowItems ->
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        rowItems.forEach { m ->
          Btn(modelLabel(m, de), { onPick(m) }, modifier = Modifier.weight(1f), selected = m.id == selectedId)
        }
        if (rowItems.size == 1) Box(Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun TelemetryCard(ctrl: ScooterController, de: Boolean) {
  val p = LocalPalette.current
  val t = ctrl.telemetry
  Card(title = tr(de, "Battery & power", "Akku & Leistung") + if (ctrl.demoTelemetry) " · DEMO" else "") {
    BatteryBar(de, t.batteryPct)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      TeleTile(tr(de, "Voltage", "Spannung"), TelemetryFormatter.voltage(t), Modifier.weight(1f))
      TeleTile(tr(de, "Current", "Strom"), TelemetryFormatter.current(t), Modifier.weight(1f))
      TeleTile(tr(de, "Power", "Leistung"), TelemetryFormatter.power(t), Modifier.weight(1f))
    }
    if (ctrl.voltCmd.isBlank() && ctrl.curCmd.isBlank() && ctrl.batCmd.isBlank() && !ctrl.demoTelemetry) {
      TText(
        tr(de, "Set up voltage and current under Data sources.", "Spannung und Strom unter Datenquellen einrichten."),
        size = 12,
        color = p.sub,
      )
    }
  }
}

@Composable
private fun BatteryBar(de: Boolean, pct: Int?) {
  val p = LocalPalette.current
  val low = (pct ?: 100) <= 15
  val color = if (pct == null) p.sub else if (low) p.warn else p.a
  val frac by animateFloatAsState(
    (pct ?: 0) / 100f,
    spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
    label = "battery",
  )
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      TText("🔋", size = 20)
      TText(tr(de, "Battery", "Akku"), modifier = Modifier.weight(1f), size = 14, color = p.sub)
      TText(TelemetryFormatter.battery(ScooterTelemetry(batteryPct = pct)), size = 22, weight = FontWeight.Bold, color = if (pct == null) p.sub else p.text)
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(10.dp)
        .clip(RoundedCornerShape(5.dp))
        .background(p.raised),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth(frac.coerceIn(0f, 1f))
          .height(10.dp)
          .clip(RoundedCornerShape(5.dp))
          .background(color),
      )
    }
  }
}

@Composable
private fun CandidateList(de: Boolean, list: List<ValueCandidate>, unit: String, frameCount: Int, onApply: (ValueCandidate) -> Unit) {
  val p = LocalPalette.current
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (frameCount < 3) {
      TText(
        tr(de, "Not enough data yet. Wait a few seconds while connected and try again.", "Noch zu wenig Daten. Ein paar Sekunden verbunden bleiben und nochmal suchen."),
        size = 13,
        color = p.warn,
      )
    } else if (list.isEmpty()) {
      TText(
        tr(
          de,
          "Nothing found. Check Live Frames whether the scooter sends data, or enter the values by hand.",
          "Nichts gefunden. Prüfe unter Live Frames, ob der Roller Daten sendet, oder trage die Werte von Hand ein.",
        ),
        size = 13,
        color = p.warn,
      )
    } else {
      TText(tr(de, "${list.size} found. Tap the one that fits:", "${list.size} gefunden. Tippe den passenden an:"), size = 13, color = p.sub)
      for (c in list.take(12)) {
        Pressable(onClick = { onApply(c) }, modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(p.raised)
              .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              TText(fmt1(c.value) + " " + unit, size = 17, weight = FontWeight.Bold)
              TText("CMD ${c.cmdHex} · Offset ${c.offset} · ${c.bytes} Byte · ÷${c.divText}", size = 12, color = p.sub, maxLines = 1)
              TText(fmt1(c.minValue) + " … " + fmt1(c.maxValue) + " " + unit, size = 11, color = p.sub)
            }
            TText(tr(de, "Use", "Übernehmen"), size = 14, weight = FontWeight.SemiBold, color = p.a)
          }
        }
      }
    }
  }
}

@Composable
private fun TeleTile(label: String, value: String, modifier: Modifier = Modifier) {
  val p = LocalPalette.current
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(p.raised)
      .padding(vertical = 12.dp, horizontal = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    TText(label, size = 12, color = p.sub, maxLines = 1)
    AnimatedContent(
      targetState = value,
      transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
      label = "tele",
    ) { v -> TText(v, size = 18, weight = FontWeight.Bold, maxLines = 1) }
  }
}

@Composable
fun CodesPage(ctrl: ScooterController, de: Boolean) {
  val p = LocalPalette.current
  var viewId by rememberSaveable { mutableStateOf(ctrl.model.id) }
  val view = ScooterModels.byId(viewId) ?: ctrl.model
  val active = view.id == ctrl.model.id
  val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
  PageColumn {
    Reveal(0) {
      Card(title = tr(de, "Model", "Modell")) {
        ModelPicker(de, view.id, null) { m -> viewId = m.id }
      }
    }
    Reveal(1) {
      Card(title = "km/h-Codes · " + modelLabel(view, de) + " (${view.minKmh}–${view.maxKmh} km/h)") {
        TText(
          if (active) tr(de, "Tap a code to copy it. Send sets the limit on the connected scooter.", "Code antippen zum Kopieren. Senden setzt das Limit am verbundenen Roller.")
          else tr(de, "Viewing only. Sending works for the model of your connected scooter.", "Nur Ansicht. Senden geht für das Modell deines verbundenen Rollers."),
          size = 13,
          color = p.sub,
        )
        for (c in speedCodes(view)) {
          key(view.id + c.kmh) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (active && ctrl.lastSentLimit == c.kmh) p.a.copy(alpha = 0.12f) else p.raised)
                .padding(start = 12.dp, top = 6.dp, end = 6.dp, bottom = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              TText("${c.kmh} km/h", modifier = Modifier.size(width = 70.dp, height = 22.dp), size = 15, weight = FontWeight.SemiBold)
              Pressable(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(c.hex)) }, modifier = Modifier.weight(1f)) {
                androidx.compose.foundation.text.BasicText(spacedHex(c.hex), style = monoStyle(13, color = p.text))
              }
              Btn(tr(de, "Send", "Senden"), { ctrl.setSpeedLimit(c.kmh) }, enabled = active && ctrl.ready, fill = false)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun NoticeBanner(ctrl: ScooterController, de: Boolean, n: Notice) {
  val p = LocalPalette.current
  val context = LocalContext.current
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(p.warn.copy(alpha = 0.12f))
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Icon(Icons.Filled.Warning, p.warn, size = 20.dp)
      TText(noticeText(n, ctrl.noticeCode, de), size = 14)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      if (n == Notice.BT_OFF) Btn("Bluetooth", { openBluetoothSettings(context) }, fill = false)
      if (n == Notice.NO_PERMISSION) Btn(tr(de, "Settings", "Einstellungen"), { openAppSettings(context) }, fill = false)
      Btn("OK", { ctrl.notice = null }, fill = false)
    }
  }
}

@Composable
fun CopPage(ctrl: ScooterController, de: Boolean, onStart: () -> Unit) {
  val p = LocalPalette.current
  val active = ctrl.rideActive
  val moving = ctrl.isMoving
  val circle by animateColorAsState(if (active) p.a else p.a.copy(alpha = 0.12f), tween(250), label = "copCircle")
  val pop by animateFloatAsState(
    if (active) 1.06f else 1f,
    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
    label = "copPop",
  )
  PageColumn {
    Reveal(0) {
      Card {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(52.dp)
              .graphicsLayer {
                scaleX = pop
                scaleY = pop
              }
              .clip(CircleShape)
              .background(circle),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Filled.LocationOn, if (active) Color.White else p.a, size = 24.dp)
          }
          Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            AnimatedContent(
              targetState = active,
              transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
              label = "copTitle",
            ) { a -> TText(if (a) tr(de, "Active", "Aktiv") else tr(de, "Off", "Aus"), size = 22, weight = FontWeight.Bold) }
            TText(tr(de, "Resets the limit when you stand still", "Setzt das Limit beim Stehenbleiben zurück"), size = 13, color = p.sub)
          }
        }
        AnimatedVisibility(visible = active, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TText(locText(ctrl.locState, de), size = 13, color = if (ctrl.locState == LocState.ACTIVE) p.a else p.warn)
            TText(
              if (moving) tr(de, "Moving", "In Bewegung")
              else tr(de, "Standing ", "Stillstand ") + ctrl.idleSeconds + " / " + ctrl.idleTimeoutSec + " s",
              size = 16,
              weight = FontWeight.SemiBold,
            )
            IdleBar(ctrl.idleSeconds.toFloat() / ctrl.idleTimeoutSec.coerceAtLeast(1).toFloat(), active = !moving)
            TText("Position: " + ctrl.lastLocation, size = 12, color = p.sub)
            if (!ctrl.ready) {
              TText(
                tr(de, "Scooter not connected, the limit cannot be reset.", "Scooter nicht verbunden, das Limit kann nicht zurückgesetzt werden."),
                size = 13,
                color = p.warn,
              )
            }
          }
        }
        Btn(
          if (active) tr(de, "Stop Cop Mode", "Cop Mode beenden") else tr(de, "Start Cop Mode", "Cop Mode starten"),
          { if (active) ctrl.stopRide() else onStart() },
          icon = if (active) Icons.Filled.Close else Icons.Filled.PlayArrow,
          primary = true,
        )
      }
    }
    Reveal(1) {
      Card(title = tr(de, "Idle time before reset", "Stillstand bis zum Reset")) {
        ValueSlider(
          value = ctrl.idleTimeoutSec, min = 1, max = 120, enabled = true,
          format = { v -> "$v s" }, onCommit = { v -> ctrl.setIdleTimeout(v) },
          height = 50.dp, tickStep = 0,
        )
      }
    }
    Reveal(2) {
      Card(title = tr(de, "Limit after reset", "Limit nach dem Reset")) {
        ValueSlider(
          value = ctrl.autoResetKmh, min = ctrl.model.minKmh, max = ctrl.model.maxKmh, enabled = true,
          format = { v -> "$v km/h" }, onCommit = { v -> ctrl.setAutoReset(v) },
          height = 50.dp, showBolt = true,
        )
      }
    }
    Reveal(3) {
      TText(
        tr(
          de,
          "GPS and Bluetooth speed detect movement. Cop Mode keeps running in the background (notification).",
          "GPS und Bluetooth-Tempo erkennen Bewegung. Cop Mode läuft im Hintergrund weiter (Benachrichtigung).",
        ),
        modifier = Modifier.padding(horizontal = 4.dp),
        size = 13,
        color = p.sub,
      )
    }
  }
}

@Composable
fun ModesPage(ctrl: ScooterController, de: Boolean) {
  val p = LocalPalette.current
  PageColumn {
    Reveal(0) {
      Card(title = tr(de, "Ride mode", "Fahrmodus")) {
        CommandGrid(Commands.modes, ctrl.ready, ctrl.lastMode) { c -> ctrl.sendCmd(c) }
      }
    }
    if (!ctrl.ready) {
      Reveal(1) {
        TText(tr(de, "Connect to the scooter to send commands.", "Mit dem Scooter verbinden, um Befehle zu senden."), size = 13, color = p.sub)
      }
    }
  }
}

@Composable
fun ScooterPage(ctrl: ScooterController, de: Boolean) {
  PageColumn {
    Reveal(0) {
      Card(title = "Bluetooth") { CommandGrid(Commands.bluetooth, ctrl.ready, null) { c -> ctrl.sendCmd(c) } }
    }
    Reveal(1) {
      Card(title = tr(de, "Lock", "Schloss")) { CommandGrid(Commands.lock, ctrl.ready, null) { c -> ctrl.sendCmd(c) } }
    }
  }
}

@Composable
fun SourcePage(ctrl: ScooterController, de: Boolean) {
  val p = LocalPalette.current
  var saved by remember { mutableStateOf(false) }
  var voltFound by remember { mutableStateOf<List<ValueCandidate>?>(null) }
  var curFound by remember { mutableStateOf<List<ValueCandidate>?>(null) }
  PageColumn {
    Reveal(0) {
      Card {
        TText(
          tr(
            de,
            "Where the speed sits in the scooter's data frames: command byte (hex), position in the frame, 1 or 2 bytes, divisor for km/h.",
            "Wo das Tempo in den Datenframes des Scooters steckt: Befehlsbyte (Hex), Position im Frame, 1 oder 2 Bytes, Teiler für km/h.",
          ),
          size = 13,
          color = p.sub,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Field("CMD (hex)", ctrl.speedCmd, { v -> ctrl.speedCmd = v.filter { c -> c.isLetterOrDigit() }.take(2); saved = false }, Modifier.weight(1f))
          Field("Offset", ctrl.speedOffset, { v -> ctrl.speedOffset = v.filter { c -> c.isDigit() }.take(2); saved = false }, Modifier.weight(1f), KeyboardType.Number)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Field("Bytes (1/2)", ctrl.speedBytes, { v -> ctrl.speedBytes = v.filter { c -> c.isDigit() }.take(1); saved = false }, Modifier.weight(1f), KeyboardType.Number)
          Field(tr(de, "Divisor", "Teiler"), ctrl.speedDiv, { v -> ctrl.speedDiv = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6); saved = false }, Modifier.weight(1f), KeyboardType.Decimal)
        }
        val decoded = ctrl.speedKmh
        InfoRow(tr(de, "Decoded now", "Aktuell gelesen"), (if (decoded == null) "--" else fmt1(decoded)) + " km/h")
        Btn(
          if (saved) tr(de, "Saved", "Gespeichert") else tr(de, "Save", "Speichern"),
          {
            ctrl.saveSpeedSource()
            saved = true
          },
          icon = if (saved) Icons.Filled.Check else null,
          primary = true,
        )
      }
    }
    Reveal(1) {
      Card(title = tr(de, "Voltage (V)", "Spannung (V)")) {
        TText(
          tr(de, "Leave CMD empty to switch it off. Value = raw / divisor.", "CMD leer lassen zum Abschalten. Wert = Rohwert / Teiler."),
          size = 13,
          color = p.sub,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Field("CMD (hex)", ctrl.voltCmd, { v -> ctrl.voltCmd = v.filter { c -> c.isLetterOrDigit() }.take(2); saved = false }, Modifier.weight(1f))
          Field("Offset", ctrl.voltOffset, { v -> ctrl.voltOffset = v.filter { c -> c.isDigit() }.take(2); saved = false }, Modifier.weight(1f), KeyboardType.Number)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Field("Bytes (1/2)", ctrl.voltBytes, { v -> ctrl.voltBytes = v.filter { c -> c.isDigit() }.take(1); saved = false }, Modifier.weight(1f), KeyboardType.Number)
          Field(tr(de, "Divisor", "Teiler"), ctrl.voltDiv, { v -> ctrl.voltDiv = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6); saved = false }, Modifier.weight(1f), KeyboardType.Decimal)
        }
        InfoRow(tr(de, "Read now", "Aktuell gelesen"), TelemetryFormatter.voltage(ctrl.telemetry))
        TText(
          tr(
            de,
            "Connect, wait a few seconds with the scooter switched on, then search. Pick the value that matches your battery (about 36–42 V for 36 V, 44–54 V for 48 V).",
            "Verbinden, ein paar Sekunden mit eingeschaltetem Roller warten, dann suchen. Nimm den Wert, der zu deinem Akku passt (ca. 36–42 V bei 36 V, 44–54 V bei 48 V).",
          ),
          size = 12,
          color = p.sub,
        )
        Btn(
          tr(de, "Find voltage automatically", "Spannung automatisch finden"),
          { voltFound = ctrl.voltageCandidates() },
          icon = Icons.Filled.Search,
          enabled = ctrl.link == LinkState.CONNECTED,
        )
        val vf = voltFound
        if (vf != null) {
          CandidateList(de, vf, "V", ctrl.recentFrameCount) { c ->
            ctrl.applyVoltage(c)
            voltFound = null
            saved = true
          }
        }
      }
    }
    Reveal(2) {
      Card(title = tr(de, "Current (A)", "Strom (A)")) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Field("CMD (hex)", ctrl.curCmd, { v -> ctrl.curCmd = v.filter { c -> c.isLetterOrDigit() }.take(2); saved = false }, Modifier.weight(1f))
          Field("Offset", ctrl.curOffset, { v -> ctrl.curOffset = v.filter { c -> c.isDigit() }.take(2); saved = false }, Modifier.weight(1f), KeyboardType.Number)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Field("Bytes (1/2)", ctrl.curBytes, { v -> ctrl.curBytes = v.filter { c -> c.isDigit() }.take(1); saved = false }, Modifier.weight(1f), KeyboardType.Number)
          Field(tr(de, "Divisor", "Teiler"), ctrl.curDiv, { v -> ctrl.curDiv = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6); saved = false }, Modifier.weight(1f), KeyboardType.Decimal)
        }
        Segmented(
          items = listOf(SegItem(true, null, tr(de, "Signed (±)", "Mit Vorzeichen (±)")), SegItem(false, null, tr(de, "Unsigned", "Ohne Vorzeichen"))),
          selected = ctrl.curSigned,
          onPick = { v ->
            ctrl.curSigned = v
            saved = false
          },
        )
        InfoRow(tr(de, "Read now", "Aktuell gelesen"), TelemetryFormatter.current(ctrl.telemetry))
        InfoRow(tr(de, "Power (V × A)", "Leistung (V × A)"), TelemetryFormatter.power(ctrl.telemetry))
        TText(
          tr(
            de,
            "Current only shows up while it changes: put the scooter on its stand (wheel in the air), give some throttle for a few seconds, then search.",
            "Strom erkennt man nur, wenn er sich ändert: Roller aufbocken (Rad in der Luft), ein paar Sekunden Gas geben, dann suchen.",
          ),
          size = 12,
          color = p.sub,
        )
        Btn(
          tr(de, "Find current automatically", "Strom automatisch finden"),
          { curFound = ctrl.currentCandidates() },
          icon = Icons.Filled.Search,
          enabled = ctrl.link == LinkState.CONNECTED,
        )
        val cf = curFound
        if (cf != null) {
          CandidateList(de, cf, "A", ctrl.recentFrameCount) { c ->
            ctrl.applyCurrent(c)
            curFound = null
            saved = true
          }
        }
        Btn(
          if (saved) tr(de, "Saved", "Gespeichert") else tr(de, "Save", "Speichern"),
          {
            ctrl.saveSpeedSource()
            saved = true
          },
          icon = if (saved) Icons.Filled.Check else null,
          primary = true,
        )
      }
    }
    Reveal(3) {
      Card(title = tr(de, "Battery (%)", "Akku (%)")) {
        TText(
          tr(de, "One byte, value is the charge in percent. Leave CMD empty to switch it off.", "Ein Byte, der Wert ist direkt der Ladestand in Prozent. CMD leer lassen zum Abschalten."),
          size = 13,
          color = p.sub,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Field("CMD (hex)", ctrl.batCmd, { v -> ctrl.batCmd = v.filter { c -> c.isLetterOrDigit() }.take(2); saved = false }, Modifier.weight(1f))
          Field("Offset", ctrl.batOffset, { v -> ctrl.batOffset = v.filter { c -> c.isDigit() }.take(2); saved = false }, Modifier.weight(1f), KeyboardType.Number)
        }
        InfoRow(tr(de, "Read now", "Aktuell gelesen"), TelemetryFormatter.battery(ctrl.telemetry))
        Btn(
          if (saved) tr(de, "Saved", "Gespeichert") else tr(de, "Save", "Speichern"),
          {
            ctrl.saveSpeedSource()
            saved = true
          },
          icon = if (saved) Icons.Filled.Check else null,
          primary = true,
        )
      }
    }
    Reveal(4) {
      Card(title = tr(de, "Test data", "Testdaten")) {
        TText(
          tr(de, "Shows simulated voltage, current and battery so you can test the display without a scooter.", "Zeigt simulierte Spannung, Strom und Akku, damit du die Anzeige ohne Scooter testen kannst."),
          size = 13,
          color = p.sub,
        )
        Segmented(
          items = listOf(SegItem(false, null, tr(de, "Off", "Aus")), SegItem(true, null, tr(de, "On", "An"))),
          selected = ctrl.demoTelemetry,
          onPick = { v -> ctrl.setDemo(v) },
        )
      }
    }
  }
}

@Composable
fun FramesPage(ctrl: ScooterController, de: Boolean) {
  val p = LocalPalette.current
  val frames = ctrl.frames
  Reveal(0) {
    Card(title = tr(de, "Received frames", "Empfangene Frames") + " (" + frames.size + ")") {
      if (frames.isEmpty()) TText(tr(de, "No frames received yet.", "Noch keine Frames empfangen."), size = 14, color = p.sub)
      for (entry in frames.entries.sortedBy { e -> e.key }) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(p.raised)
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            TText("CMD " + byteHex(entry.key), modifier = Modifier.weight(1f), size = 14, weight = FontWeight.SemiBold, color = p.a)
            TText("×" + entry.value.count, size = 12, color = p.sub)
          }
          androidx.compose.foundation.text.BasicText(spacedHex(entry.value.hex), style = monoStyle(12, color = p.text))
        }
      }
    }
  }
}

@Composable
fun HexPage(ctrl: ScooterController, de: Boolean) {
  val p = LocalPalette.current
  var text by rememberSaveable { mutableStateOf("") }
  var result by remember { mutableStateOf<Boolean?>(null) }
  Reveal(0) {
    Card {
      TText(
        tr(de, "Complete frame including checksum, e.g. D706A30001AA. Spaces are fine.", "Kompletter Frame mit Prüfsumme, z. B. D706A30001AA. Leerzeichen sind erlaubt."),
        size = 13,
        color = p.sub,
      )
      Field("Hex", text, { v ->
        text = v
        result = null
      })
      Btn(
        tr(de, "Send", "Senden"),
        { result = ctrl.sendHex(text) },
        icon = Icons.Filled.Edit,
        primary = true,
        enabled = ctrl.ready && text.isNotBlank(),
      )
      AnimatedVisibility(visible = result != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        val ok = result == true
        TText(if (ok) tr(de, "Sent", "Gesendet") else tr(de, "Invalid hex", "Ungültiger Hex"), size = 14, weight = FontWeight.Medium, color = if (ok) p.a else p.warn)
      }
    }
  }
}

@Composable
fun LogPage(ctrl: ScooterController, de: Boolean) {
  val p = LocalPalette.current
  val lines = ctrl.logLines
  Reveal(0) {
    Card {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Caption(lines.size.toString() + " " + tr(de, "entries", "Einträge"), modifier = Modifier.weight(1f))
        Btn(tr(de, "Clear", "Leeren"), { ctrl.clearLog() }, enabled = lines.isNotEmpty(), fill = false)
      }
      if (lines.isEmpty()) TText(tr(de, "Log is empty.", "Log ist leer."), size = 14, color = p.sub)
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (line in lines.take(80)) {
          val c = if (line.contains("ERR")) p.warn else if (line.contains("TX")) p.a else p.sub
          androidx.compose.foundation.text.BasicText(line, style = monoStyle(11, color = c))
        }
      }
    }
  }
}

@Composable
fun DesignPage(ctrl: ScooterController, theme: ThemeStore, de: Boolean) {
  val p = LocalPalette.current
  PageColumn {
    Reveal(0) {
      Card(title = tr(de, "Color", "Farbe")) {
        Row(modifier = Modifier.fillMaxWidth()) {
          for (ac in Accent.entries) {
            val sel = theme.accent == ac
            val ring by animateFloatAsState(
              if (sel) 1f else 0f,
              spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
              label = "ring",
            )
            Pressable(onClick = { theme.pickAccent(ac) }, modifier = Modifier.weight(1f)) {
              Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                  Box(
                    modifier = Modifier
                      .size(58.dp)
                      .graphicsLayer {
                        scaleX = 0.7f + 0.3f * ring
                        scaleY = 0.7f + 0.3f * ring
                        alpha = ring
                      }
                      .border(2.5.dp, ac.color, CircleShape),
                  )
                  Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(ac.color),
                    contentAlignment = Alignment.Center,
                  ) {
                    Box(
                      modifier = Modifier.graphicsLayer {
                        scaleX = ring
                        scaleY = ring
                      },
                    ) { Icon(Icons.Filled.Check, Color.White, size = 20.dp) }
                  }
                }
                TText(ac.label(de), size = 13, weight = if (sel) FontWeight.SemiBold else FontWeight.Normal, color = if (sel) p.text else p.sub)
              }
            }
          }
        }
      }
    }
    Reveal(1) {
      Card(title = tr(de, "Appearance", "Darstellung")) {
        Segmented(
          items = listOf(SegItem(false, null, "☀  " + tr(de, "Light", "Hell")), SegItem(true, null, "☾  " + tr(de, "Dark", "Dunkel"))),
          selected = theme.dark,
          onPick = { v -> theme.pickDark(v) },
        )
      }
    }
    Reveal(2) {
      Card(title = tr(de, "Language", "Sprache")) {
        Segmented(
          items = listOf(SegItem(true, null, "Deutsch"), SegItem(false, null, "English")),
          selected = de,
          onPick = { v -> if (v != (ctrl.lang == AppLang.DE)) ctrl.toggleLang() },
        )
      }
    }
  }
}

private fun appVersion(ctx: Context): String = try {
  ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "2.0"
} catch (e: Exception) {
  "2.0"
}

@Composable
fun CreditsPage(de: Boolean) {
  val p = LocalPalette.current
  var shown by remember { mutableStateOf(false) }
  androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
  val s by animateFloatAsState(if (shown) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow), label = "credits")
  val ctx = LocalContext.current
  val version = remember { appVersion(ctx) }
  PageColumn {
    Card {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 14.dp)
          .graphicsLayer { alpha = s.coerceIn(0f, 1f) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(
          modifier = Modifier
            .size(128.dp)
            .graphicsLayer {
              scaleX = 0.5f + 0.5f * s
              scaleY = 0.5f + 0.5f * s
              rotationZ = -25f * (1f - s)
            },
          contentAlignment = Alignment.Center,
        ) {
          Box(Modifier.size(128.dp).clip(CircleShape).background(p.a.copy(alpha = 0.12f)))
          Box(Modifier.size(90.dp).clip(CircleShape).background(p.a), contentAlignment = Alignment.Center) {
            TText("tA", size = 36, weight = FontWeight.Black, color = Color.White)
          }
        }
        TText("tec-Ali", size = 32, weight = FontWeight.Bold)
        TText(tr(de, "Design & development", "Design & Entwicklung"), size = 15, color = p.sub)
      }
    }
    Reveal(1) {
      Card(title = "App") {
        InfoRow("Name", "Scooter Control")
        InfoRow("Version", version)
        InfoRow(tr(de, "Made by", "Erstellt von"), "tec-Ali")
      }
    }
    Reveal(2) { TText("© 2026 tec-Ali", size = 13, color = p.sub) }
  }
}
