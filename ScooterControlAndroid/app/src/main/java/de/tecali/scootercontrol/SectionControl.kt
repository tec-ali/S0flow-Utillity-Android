package de.tecali.scootercontrol

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign

@Composable
fun SpeedCard(ctrl: ScooterController, de: Boolean) {
  NeonCard {
    SectionHeader(
      title = tr(de, "SPEED", "TEMPO"),
      trailing = {
        TText(
          text = if (ctrl.ready) "LIVE" else tr(de, "NO DATA", "KEINE DATEN"),
          size = 11,
          color = if (ctrl.ready) Neon.Bright else Neon.Dim,
        )
      },
    )

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
      SpeedGauge(
        speed = ctrl.speedKmh,
        limit = ctrl.limitValue,
        live = ctrl.ready,
        limitLabel = "LIMIT",
      )
    }

    AnimatedVisibility(
      visible = ctrl.rideActive,
      enter = fadeIn() + expandVertically(),
      exit = fadeOut() + shrinkVertically(),
    ) {
      val gps = ctrl.gpsKmh
      TText(
        text = "GPS " + (if (gps == null) "--" else fmt1(gps)) + " km/h",
        modifier = Modifier.fillMaxWidth(),
        size = 12,
        color = Neon.Dim,
        align = TextAlign.Center,
      )
    }

    SubLabel(tr(de, "SPEED LIMIT - swipe or tap", "TEMPOLIMIT - wischen oder tippen"))
    ValueSlider(
      value = ctrl.limitValue,
      min = SPEED_MIN,
      max = SPEED_MAX,
      enabled = ctrl.ready,
      format = { v -> "$v km/h" },
      onCommit = { v -> ctrl.setSpeedLimit(v) },
      showBolt = true,
    )
    SentIndicator(ctrl = ctrl, de = de)
  }
}

@Composable
private fun SentIndicator(ctrl: ScooterController, de: Boolean) {
  AnimatedContent(
    targetState = Pair(ctrl.lastSentLimit, ctrl.sentTick),
    transitionSpec = {
      (slideInVertically(tween(260)) { h -> h / 2 } + fadeIn(tween(260))) togetherWith
        (slideOutVertically(tween(200)) { h -> -h / 2 } + fadeOut(tween(160)))
    },
    label = "sentIndicator",
  ) { p ->
    val v = p.first
    TText(
      text = if (v == null) {
        tr(de, "no limit sent yet", "noch kein Limit gesendet")
      } else {
        tr(de, "sent: ", "gesendet: ") + v + " km/h"
      },
      size = 12,
      color = if (v == null) Neon.Dim else Neon.Bright,
    )
  }
}

@Composable
fun ModesCard(ctrl: ScooterController, de: Boolean) {
  NeonCard {
    SectionHeader(title = tr(de, "RIDE MODE", "FAHRMODUS"))
    CommandGrid(
      items = Commands.modes,
      enabled = ctrl.ready,
      selected = ctrl.lastMode,
      onCmd = { c -> ctrl.sendCmd(c) },
    )
    AnimatedVisibility(
      visible = !ctrl.ready,
      enter = fadeIn() + expandVertically(),
      exit = fadeOut() + shrinkVertically(),
    ) {
      TText(
        text = tr(
          de,
          "Connect to the scooter to send commands.",
          "Mit dem Scooter verbinden, um Befehle zu senden.",
        ),
        size = 11,
        color = Neon.Dim,
      )
    }
  }
}

@Composable
fun ExtrasCard(ctrl: ScooterController, de: Boolean) {
  NeonCard {
    SectionHeader(title = "SCOOTER")
    SubLabel("BLUETOOTH")
    CommandGrid(
      items = Commands.bluetooth,
      enabled = ctrl.ready,
      selected = null,
      onCmd = { c -> ctrl.sendCmd(c) },
    )
    SubLabel(tr(de, "LOCK", "SCHLOSS"))
    CommandGrid(
      items = Commands.lock,
      enabled = ctrl.ready,
      selected = null,
      onCmd = { c -> ctrl.sendCmd(c) },
    )
  }
}
