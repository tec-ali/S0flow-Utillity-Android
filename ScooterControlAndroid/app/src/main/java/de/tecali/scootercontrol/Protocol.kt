package de.tecali.scootercontrol

import androidx.compose.ui.graphics.Color

object ThemeColors {
    val Primary = Color(0xFF0088FF)
    val Glow = Color(0x590088FF)
    val Text = Color(0xFFB0D4FF)
    val Bg = Color(0xFF03060C)
    val Card = Color(0xFF050B14)
}

enum class AppLang { EN, DE }

data class Cmd(val name: String, val hex: String)

data class FrameInfo(val hex: String, val count: Int)

object Commands {
    val bluetooth = listOf(
        Cmd("Bluetooth on", "D706A60001AD"),
        Cmd("Bluetooth off", "D706A60002AE")
    )
    val modes = listOf(
        Cmd("Eco", "D706A30000A9"),
        Cmd("Normal", "D706A30001AA"),
        Cmd("Sport", "D706A30002AB"),
        Cmd("Mode 4", "D706A30003AC"),
        Cmd("Mode 5", "D706A30004AD"),
        Cmd("Mode 6", "D706A30005AE"),
        Cmd("Mode 7", "D706A30006AF"),
        Cmd("Mode 8", "D706A30007B0"),
        Cmd("Mode 9", "D706A30008B1"),
        Cmd("Mode -", "D706A30009B2")
    )
    val lock = listOf(
        Cmd("Lock", "D707A0000101A9"),
        Cmd("Unlock", "D707A0000301AB")
    )
}

fun speedLimitHex(kmh: Int): String {
    val v = kmh * 10
    val hi = (v ushr 8) and 0xFF
    val lo = v and 0xFF
    val sum = (0x07 + 0xA9 + hi + lo) and 0xFF
    return "D707A900%02X%02X%02X".format(hi, lo, sum)
}

fun hexToBytes(hex: String): ByteArray? {
    val clean = hex.filter { it in "0123456789abcdefABCDEF" }
    if (clean.isEmpty() || clean.length % 2 != 0) return null
    return ByteArray(clean.length / 2) { idx ->
        clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
    }
}

fun bytesToHex(bytes: ByteArray): String =
    bytes.joinToString("") { "%02X".format(it.toInt() and 0xFF) }

fun spacedHex(hex: String): String = hex.chunked(2).joinToString(" ")
