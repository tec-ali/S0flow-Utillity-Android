package de.tecali.scootercontrol

import java.util.Locale

/** Live-Werte vom Scooter. Leistung wird nicht gespeichert, sondern aus Volt × Ampere berechnet. */
data class ScooterTelemetry(
  val voltageV: Float? = null,
  val currentA: Float? = null,
  /** Akkustand in Prozent (0–100), so wie der Roller ihn meldet. */
  val batteryPct: Int? = null,
)

object TelemetryFormatter {
  const val EMPTY = "—"
  const val EMPTY_POWER = "— W"

  fun voltage(t: ScooterTelemetry): String =
    t.voltageV?.let { String.format(Locale.US, "%.1f", it) + " V" } ?: EMPTY

  fun current(t: ScooterTelemetry): String =
    t.currentA?.let { String.format(Locale.US, "%.1f", it) + " A" } ?: EMPTY

  fun battery(t: ScooterTelemetry): String = t.batteryPct?.let { "$it %" } ?: EMPTY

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
  if (frame[2] != want) return null

  var raw = 0
  for (i in 0 until src.bytes) raw = (raw shl 8) or frame[src.offset + i]
  if (src.signed) {
    val bits = src.bytes * 8
    if (raw >= (1 shl (bits - 1))) raw -= (1 shl bits)
  }
  val v = raw / src.div
  return if (v.isNaN() || v.isInfinite()) null else v
}

/** Ein möglicher Fundort für einen Messwert, aus echten Frames ermittelt. */
data class ValueCandidate(
  val cmd: Int,
  val offset: Int,
  val bytes: Int,
  val div: Double,
  val value: Double,
  val minValue: Double,
  val maxValue: Double,
) {
  val cmdHex: String get() = byteHex(cmd)
  val divText: String get() = if (div == Math.rint(div)) div.toInt().toString() else div.toString()
}

private fun usableLen(frames: List<List<Int>>): Int = frames.minOfOrNull { it.size } ?: 0

/**
 * Sucht Werte, die wie eine Akkuspannung aussehen:
 * im Bereich 20–100 V und über mehrere Frames hinweg nahezu konstant.
 */
fun findVoltageCandidates(framesByCmd: Map<Int, List<List<Int>>>): List<ValueCandidate> {
  val out = ArrayList<ValueCandidate>()
  for ((cmd, frames) in framesByCmd) {
    if (frames.size < 3) continue
    val len = usableLen(frames)
    if (len < 5) continue
    for (bytes in intArrayOf(2, 1)) {
      val divs = if (bytes == 2) doubleArrayOf(100.0, 10.0) else doubleArrayOf(1.0)
      for (offset in 3 until (len - bytes + 1)) {
        for (div in divs) {
          val src = ValueSource(cmd, offset, bytes, div, false)
          val vals = frames.mapNotNull { extractValue(it, src) }
          if (vals.size != frames.size) continue
          val lo = vals.min()
          val hi = vals.max()
          if (lo < 20 || hi > 100 || hi - lo > 1.5) continue
          out.add(ValueCandidate(cmd, offset, bytes, div, vals.last(), lo, hi))
        }
      }
    }
  }
  return out.sortedWith(
    compareByDescending<ValueCandidate> { it.bytes }.thenByDescending { it.div }.thenBy { it.cmd }.thenBy { it.offset },
  )
}

/**
 * Sucht Werte, die wie ein Strom aussehen: 2 Byte mit Vorzeichen, Betrag unter 60 A,
 * und sie haben sich während der Aufnahme verändert (also beim Fahren/Gasgeben).
 */
fun findCurrentCandidates(framesByCmd: Map<Int, List<List<Int>>>): List<ValueCandidate> {
  val out = ArrayList<ValueCandidate>()
  for ((cmd, frames) in framesByCmd) {
    if (frames.size < 3) continue
    val len = usableLen(frames)
    if (len < 5) continue
    for (offset in 3 until (len - 1)) {
      for (div in doubleArrayOf(100.0, 10.0)) {
        val src = ValueSource(cmd, offset, 2, div, true)
        val vals = frames.mapNotNull { extractValue(it, src) }
        if (vals.size != frames.size) continue
        val lo = vals.min()
        val hi = vals.max()
        if (lo < -60 || hi > 60 || hi - lo < 0.3) continue
        out.add(ValueCandidate(cmd, offset, 2, div, vals.last(), lo, hi))
      }
    }
  }
  return out.sortedWith(compareByDescending<ValueCandidate> { it.div }.thenBy { it.cmd }.thenBy { it.offset })
}
