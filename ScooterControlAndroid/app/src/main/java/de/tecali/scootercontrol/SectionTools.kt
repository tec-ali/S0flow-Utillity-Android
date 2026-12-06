package de.tecali.scootercontrol

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun SpeedSourceCard(ctrl: ScooterController, de: Boolean) {
  var saved by remember { mutableStateOf(false) }
  val decoded = ctrl.speedKmh
  CollapsibleCard(title = tr(de, "SPEED SOURCE", "TEMPOQUELLE")) {
    TText(
      text = tr(
        de,
        "Where the speed sits in the scooter's data frames. Command byte in hex, byte position in the frame, 1 or 2 bytes, divisor to get km/h.",
        "Wo das Tempo in den Datenframes des Scooters steckt. Befehlsbyte in Hex, Position im Frame, 1 oder 2 Bytes, Teiler für km/h.",
      ),
      size = 11,
      color = Neon.Dim,
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      NeonField(
        value = ctrl.speedCmd,
        onValueChange = { v ->
          ctrl.speedCmd = v.filter { c -> c.isLetterOrDigit() }.take(2)
          saved = false
        },
        label = "CMD (hex)",
        modifier = Modifier.weight(1f),
      )
      NeonField(
        value = ctrl.speedOffset,
        onValueChange = { v ->
          ctrl.speedOffset = v.filter { c -> c.isDigit() }.take(2)
          saved = false
        },
        label = "OFFSET",
        modifier = Modifier.weight(1f),
        keyboardType = KeyboardType.Number,
      )
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      NeonField(
        value = ctrl.speedBytes,
        onValueChange = { v ->
          ctrl.speedBytes = v.filter { c -> c.isDigit() }.take(1)
          saved = false
        },
        label = "BYTES (1/2)",
        modifier = Modifier.weight(1f),
        keyboardType = KeyboardType.Number,
      )
      NeonField(
        value = ctrl.speedDiv,
        onValueChange = { v ->
          ctrl.speedDiv = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)
          saved = false
        },
        label = tr(de, "DIVISOR", "TEILER"),
        modifier = Modifier.weight(1f),
        keyboardType = KeyboardType.Decimal,
      )
    }
    TText(
      text = tr(de, "decoded now: ", "aktuell gelesen: ") + (if (decoded == null) "--" else fmt1(decoded)) + " km/h",
      size = 12,
      color = Neon.Bright,
    )
    NeonButton(
      text = if (saved) tr(de, "SAVED", "GESPEICHERT") else tr(de, "SAVE", "SPEICHERN"),
      onClick = {
        ctrl.saveSpeedSource()
        saved = true
      },
      modifier = Modifier.fillMaxWidth(),
      selected = saved,
    )
  }
}

@Composable
fun FramesCard(ctrl: ScooterController, de: Boolean) {
  val frames = ctrl.frames
  CollapsibleCard(title = tr(de, "LIVE FRAMES", "LIVE-FRAMES"), badge = frames.size.toString()) {
    if (frames.isEmpty()) {
      TText(
        text = tr(de, "No frames received yet.", "Noch keine Frames empfangen."),
        size = 12,
        color = Neon.Dim,
      )
    } else {
      for (entry in frames.entries.sortedBy { e -> e.key }) {
        FrameRow(cmd = entry.key, info = entry.value)
      }
    }
  }
}

@Composable
private fun FrameRow(cmd: Int, info: FrameInfo) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TText(text = "CMD " + byteHex(cmd), size = 12, bold = true, color = Neon.Bright)
      TText(text = "x" + info.count, size = 11, color = Neon.Dim)
    }
    TText(text = spacedHex(info.hex), size = 11, color = Neon.Text)
  }
}

@Composable
fun HexSendCard(ctrl: ScooterController, de: Boolean) {
  var text by rememberSaveable { mutableStateOf("") }
  var result by remember { mutableStateOf<Boolean?>(null) }
  CollapsibleCard(title = tr(de, "CUSTOM HEX", "EIGENER HEX-BEFEHL")) {
    TText(
      text = tr(
        de,
        "Complete frame including checksum, for example D706A30001AA. Spaces are fine.",
        "Kompletter Frame mit Prüfsumme, zum Beispiel D706A30001AA. Leerzeichen sind erlaubt.",
      ),
      size = 11,
      color = Neon.Dim,
    )
    NeonField(
      value = text,
      onValueChange = { v ->
        text = v
        result = null
      },
      label = "HEX",
    )
    NeonButton(
      text = tr(de, "SEND", "SENDEN"),
      onClick = { result = ctrl.sendHex(text) },
      modifier = Modifier.fillMaxWidth(),
      enabled = ctrl.ready && text.isNotBlank(),
    )
    AnimatedVisibility(
      visible = result != null,
      enter = fadeIn() + expandVertically(),
      exit = fadeOut() + shrinkVertically(),
    ) {
      val ok = result == true
      TText(
        text = if (ok) "OK" else tr(de, "INVALID HEX", "UNGÜLTIGER HEX"),
        size = 12,
        color = if (ok) Neon.Bright else Neon.Warn,
      )
    }
  }
}

@Composable
fun LogCard(ctrl: ScooterController, de: Boolean) {
  val lines = ctrl.logLines
  CollapsibleCard(title = "LOG", badge = lines.size.toString()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.End,
    ) {
      NeonButton(
        text = tr(de, "CLEAR", "LEEREN"),
        onClick = { ctrl.clearLog() },
        enabled = lines.isNotEmpty(),
      )
    }
    if (lines.isEmpty()) {
      TText(text = tr(de, "Log is empty.", "Log ist leer."), size = 12, color = Neon.Dim)
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (line in lines.take(60)) {
          val color = if (line.contains("ERR")) {
            Neon.Warn
          } else if (line.contains("TX")) {
            Neon.Bright
          } else {
            Neon.Dim
          }
          TText(text = line, size = 10, color = color)
        }
      }
    }
  }
}
