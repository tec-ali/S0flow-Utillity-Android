package de.tecali.scootercontrol

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun RideCard(ctrl: ScooterController, de: Boolean, onStart: () -> Unit) {
  val active = ctrl.rideActive
  NeonCard {
    SectionHeader(
      title = tr(de, "COP DETECTION RIDE", "COP-DETECTION-FAHRT"),
      trailing = { StatusDot(color = if (active) Neon.Bright else Neon.Dim, pulsing = active) },
    )
    TText(
      text = tr(
        de,
        "Resets the speed limit automatically when you stand still for the idle time. GPS and Bluetooth speed detect movement. Keeps running with the screen off.",
        "Setzt das Tempolimit automatisch zurück, wenn du die eingestellte Zeit stehst. GPS und Bluetooth-Tempo erkennen Bewegung. Läuft auch bei ausgeschaltetem Bildschirm.",
      ),
      size = 11,
      color = Neon.Dim,
    )

    AnimatedVisibility(
      visible = active,
      enter = fadeIn() + expandVertically(),
      exit = fadeOut() + shrinkVertically(),
    ) {
      RideStatus(ctrl = ctrl, de = de)
    }

    SubLabel(tr(de, "IDLE TIME BEFORE RESET", "STILLSTAND BIS ZUM RESET"))
    ValueSlider(
      value = ctrl.idleTimeoutSec,
      min = 1,
      max = 120,
      enabled = true,
      format = { v -> "$v s" },
      onCommit = { v -> ctrl.setIdleTimeout(v) },
      height = 48.dp,
      tickStep = 0,
    )

    SubLabel(tr(de, "LIMIT AFTER RESET", "LIMIT NACH DEM RESET"))
    ValueSlider(
      value = ctrl.autoResetKmh,
      min = SPEED_MIN,
      max = SPEED_MAX,
      enabled = true,
      format = { v -> "$v km/h" },
      onCommit = { v -> ctrl.setAutoReset(v) },
      height = 48.dp,
      tickStep = 1,
      showBolt = true,
    )

    NeonButton(
      text = if (active) tr(de, "STOP RIDE", "FAHRT BEENDEN") else tr(de, "START RIDE", "FAHRT STARTEN"),
      onClick = {
        if (active) {
          ctrl.stopRide()
        } else {
          onStart()
        }
      },
      modifier = Modifier.fillMaxWidth(),
      selected = active,
    )
  }
}

@Composable
private fun RideStatus(ctrl: ScooterController, de: Boolean) {
  val moving = ctrl.isMoving
  val statusText = if (moving) {
    tr(de, "MOVING", "IN BEWEGUNG")
  } else {
    tr(de, "STANDING ", "STILLSTAND ") + ctrl.idleSeconds + " s / " + ctrl.idleTimeoutSec + " s"
  }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    TText(
      text = locText(ctrl.locState, de),
      size = 12,
      color = if (ctrl.locState == LocState.ACTIVE) Neon.Bright else Neon.Warn,
    )
    TText(text = statusText, size = 13, bold = true, color = if (moving) Neon.Bright else Neon.Text)
    IdleBar(
      progress = ctrl.idleSeconds.toFloat() / ctrl.idleTimeoutSec.toFloat(),
      active = !moving,
    )
    TText(text = "Position: " + ctrl.lastLocation, size = 11, color = Neon.Dim)
    AnimatedVisibility(
      visible = !ctrl.ready,
      enter = fadeIn() + expandVertically(),
      exit = fadeOut() + shrinkVertically(),
    ) {
      TText(
        text = tr(
          de,
          "Scooter not connected - the limit cannot be reset.",
          "Scooter nicht verbunden - das Limit kann nicht zurückgesetzt werden.",
        ),
        size = 11,
        color = Neon.Warn,
      )
    }
  }
}
