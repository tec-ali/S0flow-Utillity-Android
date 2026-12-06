package de.tecali.scootercontrol

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun ConnectionCard(ctrl: ScooterController, de: Boolean, onScan: () -> Unit) {
  val link = ctrl.link
  val busy = link == LinkState.SCANNING || link == LinkState.CONNECTING
  val dotColor = when (link) {
    LinkState.CONNECTED -> Neon.Bright
    LinkState.OFFLINE -> Neon.Dim
    else -> Neon.Primary
  }

  NeonCard {
    SectionHeader(title = tr(de, "LINK", "VERBINDUNG"))

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      StatusDot(color = dotColor, pulsing = busy)
      Column(modifier = Modifier.weight(1f)) {
        AnimatedContent(
          targetState = link,
          transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
          label = "linkText",
        ) { s ->
          TText(
            text = linkText(s, de),
            size = 15,
            bold = true,
            color = if (s == LinkState.CONNECTED) Neon.Bright else Neon.Text,
          )
        }
        val name = ctrl.deviceName
        if (name != null && link != LinkState.OFFLINE) {
          TText(text = name, size = 11, color = Neon.Dim, maxLines = 1)
        }
        if (link == LinkState.CONNECTING && ctrl.reconnectAttempt > 0) {
          TText(
            text = tr(de, "retry ", "Versuch ") + ctrl.reconnectAttempt + "/" + MAX_RECONNECT,
            size = 11,
            color = Neon.Warn,
          )
        }
      }
      if (link == LinkState.SCANNING) RadarPulse()
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      when (link) {
        LinkState.OFFLINE -> NeonButton(
          text = tr(de, "SCAN", "SUCHEN"),
          onClick = onScan,
          modifier = Modifier.weight(1f),
        )
        LinkState.SCANNING -> NeonButton(
          text = "STOP",
          onClick = { ctrl.stopScan() },
          modifier = Modifier.weight(1f),
        )
        else -> NeonButton(
          text = tr(de, "DISCONNECT", "TRENNEN"),
          onClick = { ctrl.disconnect() },
          modifier = Modifier.weight(1f),
        )
      }
    }

    NoticeBanner(ctrl = ctrl, de = de)

    AnimatedVisibility(
      visible = link == LinkState.SCANNING && ctrl.devices.isEmpty(),
      enter = fadeIn() + expandVertically(),
      exit = fadeOut() + shrinkVertically(),
    ) {
      TText(
        text = tr(
          de,
          "Looking for devices... the scooter must be switched on.",
          "Suche Geräte... der Scooter muss eingeschaltet sein.",
        ),
        size = 12,
        color = Neon.Dim,
      )
    }

    val showList = (link == LinkState.SCANNING || link == LinkState.OFFLINE) && ctrl.devices.isNotEmpty()
    AnimatedVisibility(
      visible = showList,
      enter = fadeIn() + expandVertically(),
      exit = fadeOut() + shrinkVertically(),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SubLabel(tr(de, "DEVICES - tap to connect", "GERÄTE - antippen zum Verbinden"))
        for (d in ctrl.devices) {
          key(d.address) {
            DeviceItem(d = d, de = de, onClick = { ctrl.connect(d) })
          }
        }
      }
    }

    AnimatedVisibility(
      visible = link == LinkState.CONNECTED && ctrl.charChoices.size > 1,
      enter = fadeIn() + expandVertically(),
      exit = fadeOut() + shrinkVertically(),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SubLabel(tr(de, "WRITE CHARACTERISTIC", "SCHREIB-CHARACTERISTIC"))
        ChoiceGrid(
          items = ctrl.charChoices,
          selectedKey = ctrl.selectedCharKey,
          onPick = { ctrl.chooseChar(it) },
        )
      }
    }
  }
}

@Composable
private fun DeviceItem(d: FoundDevice, de: Boolean, onClick: () -> Unit) {
  val visible = remember { MutableTransitionState(false).apply { targetState = true } }
  AnimatedVisibility(
    visibleState = visible,
    enter = fadeIn(tween(260)) + expandVertically(),
  ) {
    NeonRow(onClick = onClick) {
      Column(modifier = Modifier.weight(1f)) {
        TText(
          text = d.name ?: tr(de, "(no name)", "(ohne Name)"),
          size = 14,
          bold = true,
          maxLines = 1,
        )
        TText(text = d.address, size = 11, color = Neon.Dim, maxLines = 1)
      }
      TText(text = d.rssi.toString() + " dBm", size = 11, color = Neon.Dim)
      SignalBars(rssi = d.rssi)
    }
  }
}

@Composable
private fun NoticeBanner(ctrl: ScooterController, de: Boolean) {
  val context = LocalContext.current
  val shape = RoundedCornerShape(10.dp)
  AnimatedContent(
    targetState = ctrl.notice,
    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
    label = "notice",
  ) { n ->
    if (n == null) {
      Spacer(Modifier.height(0.dp))
    } else {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(shape)
          .background(Neon.Warn.copy(alpha = 0.10f))
          .border(1.dp, Neon.Warn.copy(alpha = 0.6f), shape)
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        TText(text = noticeText(n, ctrl.noticeCode, de), size = 12, color = Neon.Warn)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (n == Notice.BT_OFF) {
            NeonButton(text = "BLUETOOTH", onClick = { openBluetoothSettings(context) })
          }
          if (n == Notice.NO_PERMISSION) {
            NeonButton(
              text = tr(de, "SETTINGS", "EINSTELLUNGEN"),
              onClick = { openAppSettings(context) },
            )
          }
          NeonButton(text = "OK", onClick = { ctrl.notice = null })
        }
      }
    }
  }
}
