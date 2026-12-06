package de.tecali.scootercontrol

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

fun linkText(s: LinkState, de: Boolean): String = when (s) {
  LinkState.OFFLINE -> tr(de, "OFFLINE", "GETRENNT")
  LinkState.SCANNING -> tr(de, "SCANNING", "SUCHE LÄUFT")
  LinkState.CONNECTING -> tr(de, "CONNECTING", "VERBINDE")
  LinkState.CONNECTED -> tr(de, "CONNECTED", "VERBUNDEN")
}

fun locText(s: LocState, de: Boolean): String = when (s) {
  LocState.STANDBY -> tr(de, "GPS standby", "GPS bereit")
  LocState.ACTIVE -> tr(de, "GPS active", "GPS aktiv")
  LocState.NO_PERMISSION -> tr(de, "GPS: no permission (BLE speed only)", "GPS: keine Berechtigung (nur BLE-Tempo)")
  LocState.GPS_OFF -> tr(de, "GPS is off - turn on location", "GPS ist aus - Standort einschalten")
}

fun noticeText(n: Notice, code: Int, de: Boolean): String = when (n) {
  Notice.BT_OFF -> tr(
    de,
    "Bluetooth is off. Turn it on and scan again.",
    "Bluetooth ist aus. Schalte es ein und suche erneut.",
  )
  Notice.NO_PERMISSION -> tr(
    de,
    "Permission missing. Allow Bluetooth and location in the app settings.",
    "Berechtigung fehlt. Erlaube Bluetooth und Standort in den App-Einstellungen.",
  )
  Notice.SCAN_FAILED -> tr(
    de,
    "Scan failed (code $code).",
    "Suche fehlgeschlagen (Code $code).",
  )
  Notice.CONNECT_FAILED -> tr(
    de,
    "Could not connect (code $code). Move closer and check that the scooter is on and not connected to another phone.",
    "Verbindung fehlgeschlagen (Code $code). Geh näher ran und prüfe, ob der Scooter an ist und nicht mit einem anderen Handy verbunden ist.",
  )
  Notice.LINK_LOST -> tr(
    de,
    "Connection lost (code $code).",
    "Verbindung abgebrochen (Code $code).",
  )
  Notice.NO_CHARACTERISTIC -> tr(
    de,
    "Connected, but no writable characteristic found. Commands cannot be sent.",
    "Verbunden, aber keine beschreibbare Characteristic gefunden. Befehle können nicht gesendet werden.",
  )
}

private fun launch(context: Context, intent: Intent) {
  try {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
  } catch (e: Exception) {
  }
}

fun openAppSettings(context: Context) {
  val uri = Uri.fromParts("package", context.packageName, null)
  launch(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
}

fun openBluetoothSettings(context: Context) {
  launch(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
}
