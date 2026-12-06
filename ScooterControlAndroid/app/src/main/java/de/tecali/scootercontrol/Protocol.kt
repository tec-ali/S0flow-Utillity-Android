package de.tecali.scootercontrol

data class Cmd(val name: String, val hex: String)

object Commands {
  val bluetooth: List<Cmd> = listOf(
    Cmd("Bluetooth on", "D706A60001AD"),
    Cmd("Bluetooth off", "D706A60002AE"),
  )

  val modes: List<Cmd> = listOf(
    Cmd("Eco", "D706A30000A9"),
    Cmd("Normal", "D706A30001AA"),
    Cmd("Sport", "D706A30002AB"),
    Cmd("Mode 4", "D706A30003AC"),
    Cmd("Mode 5", "D706A30004AD"),
    Cmd("Mode 6", "D706A30005AE"),
    Cmd("Mode 7", "D706A30006AF"),
    Cmd("Mode 8", "D706A30007B0"),
    Cmd("Mode 9", "D706A30008B1"),
    Cmd("Mode -", "D706A30009B2"),
  )

  val lock: List<Cmd> = listOf(
    Cmd("Lock", "D707A0000101A9"),
    Cmd("Unlock", "D707A0000301AB"),
  )
}

const val SPEED_MIN = 8
const val SPEED_MAX = 30

fun speedLimitFrame(kmh: Int): ByteArray {
  val v = kmh.coerceIn(0, 6000) * 10
  val hi = (v ushr 8) and 0xFF
  val lo = v and 0xFF
  val sum = (0x07 + 0xA9 + 0x00 + hi + lo) and 0xFF
  return byteArrayOf(
    0xD7.toByte(),
    0x07,
    0xA9.toByte(),
    0x00,
    hi.toByte(),
    lo.toByte(),
    sum.toByte(),
  )
}

private const val HEX_DIGITS = "0123456789ABCDEF"

fun bytesToHex(bytes: ByteArray): String {
  val sb = StringBuilder(bytes.size * 2)
  for (b in bytes) {
    val v = b.toInt() and 0xFF
    sb.append(HEX_DIGITS[v ushr 4])
    sb.append(HEX_DIGITS[v and 0x0F])
  }
  return sb.toString()
}

fun intsToHex(values: List<Int>): String {
  val sb = StringBuilder(values.size * 2)
  for (x in values) {
    val v = x and 0xFF
    sb.append(HEX_DIGITS[v ushr 4])
    sb.append(HEX_DIGITS[v and 0x0F])
  }
  return sb.toString()
}

fun byteHex(value: Int): String = intsToHex(listOf(value))

fun hexToBytes(input: String): ByteArray? {
  val clean = input.replace("0x", "", ignoreCase = true).filter { it in "0123456789abcdefABCDEF" }
  if (clean.isEmpty() || clean.length % 2 != 0) return null
  return ByteArray(clean.length / 2) { i ->
    clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
  }
}

fun spacedHex(hex: String): String = hex.chunked(2).joinToString(" ")

data class FrameInfo(val hex: String, val count: Int)

class FrameParser {
  private val buf = ArrayList<Int>()

  fun feed(data: ByteArray): List<List<Int>> {
    val out = ArrayList<List<Int>>()
    for (b in data) buf.add(b.toInt() and 0xFF)
    if (buf.size > 1024) buf.clear()

    while (buf.size >= 2) {
      val start = buf.indexOfFirst { it == 0xD5 || it == 0xD7 }
      if (start < 0) {
        buf.clear()
        break
      }
      if (start > 0) buf.subList(0, start).clear()
      if (buf.size < 2) break

      val len = if (buf[0] == 0xD5) 21 else buf[1]
      if (len < 4 || len > 64) {
        buf.removeAt(0)
        continue
      }
      if (buf.size < len) break

      val frame = ArrayList<Int>(len)
      for (i in 0 until len) frame.add(buf[i])
      buf.subList(0, len).clear()
      out.add(frame)
    }
    return out
  }

  fun reset() {
    buf.clear()
  }
}

data class SpeedSource(val cmd: Int?, val offset: Int, val bytes: Int, val div: Double)

fun parseSpeedSource(cmd: String, offset: String, bytes: String, div: String): SpeedSource = SpeedSource(
  cmd = cmd.trim().toIntOrNull(16),
  offset = offset.trim().toIntOrNull() ?: 5,
  bytes = bytes.trim().toIntOrNull() ?: 2,
  div = div.trim().replace(",", ".").toDoubleOrNull() ?: 10.0,
)

fun extractSpeed(frame: List<Int>, src: SpeedSource): Double? {
  if (frame.size < 3) return null
  if ((src.bytes != 1 && src.bytes != 2) || src.div == 0.0 || src.offset < 0) return null
  if (frame.size < src.offset + src.bytes) return null
  val want = src.cmd
  if (want != null && want != frame[2] && frame[0] != 0xD5) return null

  var raw = 0
  for (i in 0 until src.bytes) raw = (raw shl 8) or frame[src.offset + i]
  val v = raw / src.div
  return if (v.isNaN() || v.isInfinite()) null else v
}
