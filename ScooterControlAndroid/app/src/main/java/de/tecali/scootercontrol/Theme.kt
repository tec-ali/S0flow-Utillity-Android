package de.tecali.scootercontrol

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

object Neon {
  val Bg = Color(0xFF03060C)
  val Card = Color(0xFF050B14)
  val CardTop = Color(0xFF08182B)
  val Primary = Color(0xFF0088FF)
  val Bright = Color(0xFF5CB8FF)
  val Text = Color(0xFFB0D4FF)
  val Dim = Color(0xFF7391B8)
  val Glow = Color(0x590088FF)
  val GlowSoft = Color(0x260088FF)
  val Warn = Color(0xFFFFB020)
}

object BootState {
  var played: Boolean = false
}

fun tr(de: Boolean, en: String, deText: String): String = if (de) deText else en

fun monoStyle(
  size: Int,
  bold: Boolean = false,
  color: Color = Neon.Text,
  align: TextAlign = TextAlign.Start,
): TextStyle = TextStyle(
  color = color,
  fontSize = size.sp,
  fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
  fontFamily = FontFamily.Monospace,
  textAlign = align,
)
