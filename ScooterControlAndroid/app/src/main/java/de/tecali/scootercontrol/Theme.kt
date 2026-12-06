package de.tecali.scootercontrol

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

enum class Accent(val color: Color) {
  BLUE(Color(0xFF2F7CF6)),
  RED(Color(0xFFE5484D)),
  GREEN(Color(0xFF2FA36B)),
}

fun Accent.label(de: Boolean): String = when (this) {
  Accent.BLUE -> tr(de, "Blue", "Blau")
  Accent.RED -> tr(de, "Red", "Rot")
  Accent.GREEN -> tr(de, "Green", "Grün")
}

class ThemeStore(context: Context) {
  private val prefs = context.getSharedPreferences("ui_prefs", Context.MODE_PRIVATE)

  var accent by mutableStateOf(
    Accent.entries.firstOrNull { it.name == prefs.getString("accent", null) } ?: Accent.BLUE,
  )
    private set
  var dark by mutableStateOf(prefs.getBoolean("dark", true))
    private set
  var onboardingDone by mutableStateOf(prefs.getBoolean("onboardingDone", false))
    private set

  fun pickAccent(a: Accent) {
    accent = a
    prefs.edit().putString("accent", a.name).apply()
  }

  fun pickDark(d: Boolean) {
    dark = d
    prefs.edit().putBoolean("dark", d).apply()
  }

  fun finishOnboarding() {
    onboardingDone = true
    prefs.edit().putBoolean("onboardingDone", true).apply()
  }
}

data class Palette(
  val a: Color,
  val bg: Color,
  val card: Color,
  val raised: Color,
  val text: Color,
  val sub: Color,
  val line: Color,
  val warn: Color,
  val dark: Boolean,
)

fun paletteFor(accent: Accent, dark: Boolean): Palette = Palette(
  a = accent.color,
  bg = if (dark) Color(0xFF0E0F12) else Color(0xFFF2F2F5),
  card = if (dark) Color(0xFF17191D) else Color(0xFFFFFFFF),
  raised = if (dark) Color(0xFF23262C) else Color(0xFFECEDF0),
  text = if (dark) Color(0xFFF2F3F5) else Color(0xFF15171C),
  sub = if (dark) Color(0xFF8E949E) else Color(0xFF6B7079),
  line = if (dark) Color(0x12FFFFFF) else Color(0x12000000),
  warn = Color(0xFFF0A020),
  dark = dark,
)

val LocalPalette = compositionLocalOf { paletteFor(Accent.BLUE, true) }

@Composable
fun AnimatedPalette(store: ThemeStore, content: @Composable () -> Unit) {
  val t = paletteFor(store.accent, store.dark)
  val spec = tween<Color>(durationMillis = 400)
  val a by animateColorAsState(t.a, spec, label = "a")
  val bg by animateColorAsState(t.bg, spec, label = "bg")
  val card by animateColorAsState(t.card, spec, label = "card")
  val raised by animateColorAsState(t.raised, spec, label = "raised")
  val text by animateColorAsState(t.text, spec, label = "text")
  val sub by animateColorAsState(t.sub, spec, label = "sub")
  val line by animateColorAsState(t.line, spec, label = "line")
  val p = Palette(a, bg, card, raised, text, sub, line, t.warn, t.dark)
  CompositionLocalProvider(LocalPalette provides p) { content() }
}

fun tr(de: Boolean, en: String, deText: String): String = if (de) deText else en

fun sansStyle(
  size: Int,
  weight: FontWeight = FontWeight.Normal,
  color: Color,
  align: TextAlign = TextAlign.Start,
): TextStyle = TextStyle(
  color = color,
  fontSize = size.sp,
  fontWeight = weight,
  fontFamily = FontFamily.Default,
  textAlign = align,
)

fun monoStyle(
  size: Int,
  bold: Boolean = false,
  color: Color,
  align: TextAlign = TextAlign.Start,
): TextStyle = TextStyle(
  color = color,
  fontSize = size.sp,
  fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
  fontFamily = FontFamily.Monospace,
  textAlign = align,
)
