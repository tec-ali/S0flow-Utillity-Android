package de.tecali.scootercontrol

import java.util.Locale

/** Live-Werte vom Scooter. Leistung wird nicht gespeichert, sondern aus Volt × Ampere berechnet. */
data class ScooterTelemetry(
  val voltageV: Float? = null,
  val currentA: Float? = null,
)

object TelemetryFormatter {
  const val EMPTY = "—"
  const val EMPTY_POWER = "— W"

  fun voltage(t: ScooterTelemetry): String =
    t.voltageV?.let { String.format(Locale.US, "%.1f", it) + " V" } ?: EMPTY

  fun current(t: ScooterTelemetry): String =
    t.currentA?.let { String.format(Locale.US, "%.1f", it) + " A" } ?: EMPTY

  fun power(t: ScooterTelemetry): String =
    if (t.voltageV != null && t.currentA != null) {
      String.format(Locale.US, "%.1f W", t.voltageV * t.currentA)
    } else {
      EMPTY_POWER
    }
}

/**
 * Wo ein Messwert im Frame steht. [cmd] == null bedeutet: Wert ist nicht eingerichtet.
 * [signed] liest 2 Byte als Zweierkomplement (z. B. negativer Strom beim Rekuperieren).
 */
data class ValueSource(val cmd: Int?, val offset: Int, val bytes: Int, val div: Double, val signed: Boolean)

fun parseValueSource(cmd: String, offset: String, bytes: String, div: String, signed: Boolean): ValueSource = ValueSource(
  cmd = cmd.trim().toIntOrNull(16),
  offset = offset.trim().toIntOrNull() ?: -1,
  bytes = bytes.trim().toIntOrNull() ?: 2,
  div = div.trim().replace(",", ".").toDoubleOrNull() ?: 1.0,
  signed = signed,
)

fun extractValue(frame: List<Int>, src: ValueSource): Double? {
  val want = src.cmd ?: return null
  if (frame.size < 3 || src.offset < 0 || src.div == 0.0) return null
  if (src.bytes != 1 && src.bytes != 2) return null
  if (frame.size < src.offset + src.bytes) return null
  if (frame[0] != 0xD5 && frame[2] != want) return null

  var raw = 0
  for (i in 0 until src.bytes) raw = (raw shl 8) or frame[src.offset + i]
  if (src.signed) {
    val bits = src.bytes * 8
    if (raw >= (1 shl (bits - 1))) raw -= (1 shl bits)
  }
  val v = raw / src.div
  return if (v.isNaN() || v.isInfinite()) null else v
}

data class VoltCandidate(val cmd: Int, val offset: Int, val div: Int, val value: Double)

/**
 * Sucht in den zuletzt empfangenen Frames nach 2-Byte-Werten, die wie eine Akkuspannung aussehen
 * (20–60 V bei Teiler 10 oder 100). Kopf (Byte 0–2), Länge/Befehl und Prüfsumme werden übersprungen.
 * Die Geschwindigkeits-Position wird ausgelassen.
 */
fun findVoltageCandidates(frames: Map<Int, FrameInfo>, speed: SpeedSource): List<VoltCandidate> {
  val out = ArrayList<VoltCandidate>()
  for ((cmd, info) in frames) {
    val bytes = hexToBytes(info.hex) ?: continue
    val f = bytes.map { it.toInt() and 0xFF }
    for (off in 3 until f.size - 2) {
      if (speed.cmd == cmd && (off == speed.offset || off + 1 == speed.offset)) continue
      val raw = (f[off] shl 8) or f[off + 1]
      for (div in intArrayOf(100, 10)) {
        val v = raw.toDouble() / div
        if (v in 20.0..60.0) out.add(VoltCandidate(cmd, off, div, v))
      }
    }
  }
  return out.sortedWith(compareByDescending<VoltCandidate> { it.div == 100 }.thenBy { it.cmd }.thenBy { it.offset }).take(12)
}
