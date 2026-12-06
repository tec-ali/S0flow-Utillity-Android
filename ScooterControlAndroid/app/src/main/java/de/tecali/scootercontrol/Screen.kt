package de.tecali.scootercontrol

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private fun scanPermissions(): Array<String> {
  return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
  } else {
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
  }
}

private fun ridePermissions(): Array<String> {
  val list = ArrayList<String>()
  list.add(Manifest.permission.ACCESS_FINE_LOCATION)
  list.add(Manifest.permission.ACCESS_COARSE_LOCATION)
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    list.add(Manifest.permission.BLUETOOTH_CONNECT)
  }
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    list.add(Manifest.permission.POST_NOTIFICATIONS)
  }
  return list.toTypedArray()
}

@Composable
fun ScooterScreen(ctrl: ScooterController) {
  val de = ctrl.lang == AppLang.DE

  val scanLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
    onResult = { _ ->
      if (ctrl.hasBtPermissions()) {
        ctrl.startScan()
      } else {
        ctrl.notice = Notice.NO_PERMISSION
      }
    },
  )
  val rideLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
    onResult = { _ ->
      ctrl.startRide()
    },
  )

  val onScan: () -> Unit = {
    if (ctrl.hasBtPermissions()) {
      ctrl.startScan()
    } else {
      scanLauncher.launch(scanPermissions())
    }
  }
  val onStartRide: () -> Unit = {
    if (ctrl.hasRidePermissions()) {
      ctrl.startRide()
    } else {
      rideLauncher.launch(ridePermissions())
    }
  }

  LaunchedEffect(Unit) {
    delay(2200L)
    BootState.played = true
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Neon.Bg),
  ) {
    AmbientBackground()
    Column(
      modifier = Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Reveal(0) { BootHeader(de = de, onToggleLang = { ctrl.toggleLang() }) }
      Reveal(1) { ConnectionCard(ctrl = ctrl, de = de, onScan = onScan) }
      Reveal(2) { SpeedCard(ctrl = ctrl, de = de) }
      Reveal(3) { ModesCard(ctrl = ctrl, de = de) }
      Reveal(4) { ExtrasCard(ctrl = ctrl, de = de) }
      Reveal(5) { RideCard(ctrl = ctrl, de = de, onStart = onStartRide) }
      Reveal(6) { SpeedSourceCard(ctrl = ctrl, de = de) }
      Reveal(7) { FramesCard(ctrl = ctrl, de = de) }
      Reveal(8) { HexSendCard(ctrl = ctrl, de = de) }
      Reveal(9) { LogCard(ctrl = ctrl, de = de) }
      Spacer(Modifier.height(24.dp))
    }
  }
}
