package de.tecali.scootercontrol

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

const val GAUGE_MAX = 35f

fun fmt1(v: Double): String = String.format("%.1f", v)

@Composable
fun TText(
  text: String,
  modifier: Modifier = Modifier,
  size: Int = 15,
  weight: FontWeight = FontWeight.Normal,
  color: Color? = null,
  align: TextAlign = TextAlign.Start,
  maxLines: Int = Int.MAX_VALUE,
) {
  val p = LocalPalette.current
  BasicText(
    text = text,
    modifier = modifier,
    style = sansStyle(size, weight, color ?: p.text, align),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
  )
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier) {
  TText(text.uppercase(), modifier = modifier, size = 12, weight = FontWeight.SemiBold, color = LocalPalette.current.sub)
}

@Composable
fun Icon(icon: ImageVector, color: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
  Image(
    imageVector = icon,
    contentDescription = null,
    modifier = modifier.size(size),
    colorFilter = ColorFilter.tint(color),
  )
}

@Composable
fun Card(
  modifier: Modifier = Modifier,
  title: String? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val p = LocalPalette.current
  val shape = RoundedCornerShape(18.dp)
  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .background(p.card)
      .border(1.dp, p.line, shape)
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    if (title != null) Caption(title)
    content()
  }
}

@Composable
fun Pressable(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  haptic: Boolean = true,
  content: @Composable BoxScope.() -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val h = LocalHapticFeedback.current
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.96f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    label = "press",
  )
  Box(
    modifier = modifier
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
        if (haptic) h.performHapticFeedback(HapticFeedbackType.LongPress)
        onClick()
      },
    content = content,
  )
}

@Composable
fun Btn(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  primary: Boolean = false,
  selected: Boolean = false,
  enabled: Boolean = true,
  fill: Boolean = true,
) {
  val p = LocalPalette.current
  val filled = primary || selected
  val bg by animateColorAsState(if (filled) p.a else p.raised, tween(200), label = "btnBg")
  val fg = if (filled) Color.White else p.text
  val shape = RoundedCornerShape(14.dp)
  Pressable(
    onClick = onClick,
    enabled = enabled,
    modifier = modifier
      .then(if (fill) Modifier.fillMaxWidth() else Modifier)
      .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
      .clip(shape)
      .background(bg),
  ) {
    Row(
      modifier = Modifier
        .then(if (fill) Modifier.fillMaxWidth() else Modifier)
        .padding(horizontal = 16.dp, vertical = 13.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (icon != null) Icon(icon, fg, size = 18.dp)
      TText(text, size = 15, weight = FontWeight.SemiBold, color = fg, maxLines = 1)
    }
  }
}

@Composable
fun CommandGrid(
  items: List<Cmd>,
  enabled: Boolean,
  selected: String?,
  onCmd: (Cmd) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    items.chunked(2).forEach { rowItems ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        rowItems.forEach { cmd ->
          Btn(
            text = cmd.name,
            onClick = { onCmd(cmd) },
            modifier = Modifier.weight(1f),
            selected = cmd.name == selected,
            enabled = enabled,
          )
        }
        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
      }
    }
  }
}

class SegItem<T>(val value: T, val icon: ImageVector?, val label: String)

@Composable
fun <T> Segmented(items: List<SegItem<T>>, selected: T, onPick: (T) -> Unit) {
  val p = LocalPalette.current
  val h = LocalHapticFeedback.current
  val index = items.indexOfFirst { it.value == selected }.coerceAtLeast(0)
  val pos by animateFloatAsState(
    targetValue = index.toFloat(),
    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
    label = "segment",
  )
  BoxWithConstraints(
    modifier = Modifier
      .fillMaxWidth()
      .height(52.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(p.raised)
      .padding(4.dp),
  ) {
    val itemW = maxWidth / items.size
    Box(
      modifier = Modifier
        .offset(x = itemW * pos, y = 0.dp)
        .width(itemW)
        .fillMaxHeight()
        .clip(RoundedCornerShape(11.dp))
        .background(p.a),
    )
    Row(modifier = Modifier.fillMaxSize()) {
      items.forEachIndexed { i, item ->
        val active = i == index
        val fg by animateColorAsState(if (active) Color.White else p.text, tween(200), label = "segFg")
        Row(
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
              h.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onPick(item.value)
            },
          horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (item.icon != null) Icon(item.icon, fg, size = 18.dp)
          TText(item.label, size = 15, weight = FontWeight.SemiBold, color = fg, maxLines = 1)
        }
      }
    }
  }
}

@Composable
fun StatusDot(color: Color, pulsing: Boolean, modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "statusDot")
  val a by transition.animateFloat(
    initialValue = 1f,
    targetValue = 0.25f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "statusDotAlpha",
  )
  Box(
    modifier = modifier
      .size(10.dp)
      .graphicsLayer { alpha = if (pulsing) a else 1f }
      .background(color, CircleShape),
  )
}

@Composable
fun RadarPulse(color: Color, modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "radar")
  val phase by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(animation = tween(durationMillis = 1800, easing = LinearEasing)),
    label = "radarPhase",
  )
  Canvas(modifier = modifier.size(40.dp)) {
    val maxR = size.minDimension / 2f
    for (i in 0..2) {
      val ph = (phase + i / 3f) % 1f
      drawCircle(
        color = color.copy(alpha = (1f - ph) * 0.7f),
        radius = maxR * ph,
        center = center,
        style = Stroke(width = 1.5.dp.toPx()),
      )
    }
    drawCircle(color = color, radius = 3.dp.toPx(), center = center)
  }
}

@Composable
fun SignalBars(rssi: Int, modifier: Modifier = Modifier) {
  val p = LocalPalette.current
  val level = if (rssi >= -60) 4 else if (rssi >= -70) 3 else if (rssi >= -82) 2 else 1
  Canvas(modifier = modifier.size(width = 22.dp, height = 14.dp)) {
    val bw = size.width / 7f
    for (i in 0 until 4) {
      val h = size.height * (0.35f + 0.65f * (i / 3f))
      drawRoundRect(
        color = if (i < level) p.a else p.raised,
        topLeft = Offset(i * bw * 1.75f, size.height - h),
        size = Size(bw, h),
        cornerRadius = CornerRadius(1.dp.toPx()),
      )
    }
  }
}

@Composable
fun IdleBar(progress: Float, active: Boolean, modifier: Modifier = Modifier) {
  val p = LocalPalette.current
  val v by animateFloatAsState(
    targetValue = progress.coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 900, easing = LinearEasing),
    label = "idleBar",
  )
  Canvas(modifier = modifier.fillMaxWidth().height(6.dp)) {
    val r = CornerRadius(size.height / 2f)
    drawRoundRect(color = p.raised, cornerRadius = r)
    drawRoundRect(color = if (active) p.a else p.sub, size = Size(size.width * v, size.height), cornerRadius = r)
  }
}

@Composable
fun InfoRow(label: String, value: String) {
  val p = LocalPalette.current
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    TText(label, modifier = Modifier.weight(1f), size = 15, color = p.sub)
    TText(value, size = 15, weight = FontWeight.Medium)
  }
}

@Composable
fun Field(
  label: String,
  value: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  keyboardType: KeyboardType = KeyboardType.Text,
) {
  val p = LocalPalette.current
  val focus = LocalFocusManager.current
  var focused by remember { mutableStateOf(false) }
  val borderColor by animateColorAsState(if (focused) p.a else Color.Transparent, tween(150), label = "fieldBorder")
  val shape = RoundedCornerShape(12.dp)
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    TText(label, size = 12, weight = FontWeight.Medium, color = p.sub)
    BasicTextField(
      value = value,
      onValueChange = onValueChange,
      singleLine = true,
      textStyle = monoStyle(16, color = p.text),
      cursorBrush = SolidColor(p.a),
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
      keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
      modifier = Modifier
        .fillMaxWidth()
        .onFocusChanged { focused = it.isFocused },
      decorationBox = { inner ->
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(p.raised)
            .border(1.5.dp, borderColor, shape)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        ) {
          inner()
        }
      },
    )
  }
}

private fun valueAt(x: Float, width: Int, min: Int, max: Int): Int {
  val w = width.toFloat().coerceAtLeast(1f)
  val f = (x / w).coerceIn(0f, 1f)
  return (min + f * (max - min)).roundToInt().coerceIn(min, max)
}

@Composable
fun ValueSlider(
  value: Int,
  min: Int,
  max: Int,
  enabled: Boolean,
  format: (Int) -> String,
  onCommit: (Int) -> Unit,
  modifier: Modifier = Modifier,
  height: Dp = 60.dp,
  tickStep: Int = 1,
  showBolt: Boolean = false,
) {
  val p = LocalPalette.current
  var draft by remember(value) { mutableStateOf(value) }
  var dragging by remember { mutableStateOf(false) }
  val haptic = LocalHapticFeedback.current
  val latestValue by rememberUpdatedState(value)
  val latestCommit by rememberUpdatedState(onCommit)

  val span = (max - min).coerceAtLeast(1)
  val target = ((draft - min).toFloat() / span.toFloat()).coerceIn(0f, 1f)
  val frac by animateFloatAsState(
    targetValue = target,
    animationSpec = if (dragging) snap() else spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
    label = "sliderFraction",
  )
  val dim by animateFloatAsState(if (enabled) 1f else 0.45f, tween(200), label = "sliderDim")
  val shape = RoundedCornerShape(16.dp)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(height)
      .graphicsLayer { alpha = dim }
      .clip(shape)
      .background(p.raised)
      .pointerInput(enabled, min, max) {
        if (!enabled) return@pointerInput
        detectTapGestures(
          onTap = { pos ->
            val v = valueAt(pos.x, size.width, min, max)
            draft = v
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            latestCommit(v)
          },
        )
      }
      .pointerInput(enabled, min, max) {
        if (!enabled) return@pointerInput
        detectHorizontalDragGestures(
          onDragStart = { pos ->
            dragging = true
            val v = valueAt(pos.x, size.width, min, max)
            if (v != draft) {
              draft = v
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
          },
          onDragEnd = {
            dragging = false
            latestCommit(draft)
          },
          onDragCancel = {
            dragging = false
            draft = latestValue
          },
          onHorizontalDrag = { change, _ ->
            change.consume()
            val v = valueAt(change.position.x, size.width, min, max)
            if (v != draft) {
              draft = v
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
          },
        )
      },
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      val fillW = (w * frac).coerceIn(0f, w)
      if (fillW > 0f) drawRect(color = p.a.copy(alpha = 0.85f), size = Size(fillW, h))
      if (tickStep > 0) {
        var i = min
        while (i <= max) {
          val x = w * ((i - min).toFloat() / span.toFloat())
          drawLine(
            color = if (x <= fillW) Color.White.copy(alpha = 0.45f) else p.sub.copy(alpha = 0.35f),
            start = Offset(x, h * 0.78f),
            end = Offset(x, h * 0.90f),
            strokeWidth = 1.dp.toPx(),
          )
          i += tickStep
        }
      }
      val knobX = (fillW - 8.dp.toPx()).coerceAtLeast(4.dp.toPx())
      drawLine(
        color = Color.White,
        start = Offset(knobX, h * 0.25f),
        end = Offset(knobX, h * 0.75f),
        strokeWidth = 4.dp.toPx(),
        cap = StrokeCap.Round,
      )
    }
    Row(
      modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (showBolt) TText("⚡", size = 16, color = if (frac > 0.08f) Color.White else p.a)
      Spacer(Modifier.weight(1f))
      TText(
        text = format(draft),
        size = if (height >= 56.dp) 19 else 15,
        weight = FontWeight.Bold,
        color = if (frac > 0.85f) Color.White else p.text,
      )
    }
  }
}

@Composable
fun SpeedGauge(
  speed: Double?,
  limit: Int,
  live: Boolean,
  modifier: Modifier = Modifier,
  gaugeMax: Float = GAUGE_MAX,
) {
  val pal = LocalPalette.current
  val target = ((speed ?: 0.0).toFloat() / gaugeMax).coerceIn(0f, 1f)
  val frac by animateFloatAsState(
    targetValue = target,
    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
    label = "gaugeFraction",
  )
  val shown by animateFloatAsState(
    targetValue = (speed ?: 0.0).toFloat(),
    animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
    label = "gaugeNumber",
  )
  val over = speed != null && speed > limit + 0.5
  val arcColor by animateColorAsState(
    targetValue = if (over) pal.warn else pal.a,
    animationSpec = tween(durationMillis = 300),
    label = "gaugeColor",
  )
  val dim by animateFloatAsState(
    targetValue = if (live) 1f else 0.45f,
    animationSpec = tween(durationMillis = 400),
    label = "gaugeDim",
  )
  val transition = rememberInfiniteTransition(label = "gaugePulse")
  val pulse by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "gaugePulseValue",
  )

  Box(
    modifier = modifier
      .size(260.dp)
      .graphicsLayer { alpha = dim },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val stroke = 16.dp.toPx()
      val inset = stroke * 1.4f
      val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
      val topLeft = Offset(inset, inset)
      val radius = arcSize.width / 2f
      val cx = size.width / 2f
      val cy = size.height / 2f
      val startAngle = 126f
      val sweep = 288f

      fun point(deg: Float, r: Float): Offset {
        val rad = deg * (PI / 180.0)
        return Offset(cx + (r * cos(rad)).toFloat(), cy + (r * sin(rad)).toFloat())
      }

      drawArc(
        color = pal.a.copy(alpha = 0.15f),
        startAngle = startAngle,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = stroke, cap = StrokeCap.Round),
      )
      for (i in 0..7) {
        val a = startAngle + sweep * (i / 7f)
        val major = i % 2 == 0
        drawLine(
          color = pal.sub.copy(alpha = if (major) 0.9f else 0.5f),
          start = point(a, radius - stroke * 1.0f),
          end = point(a, radius - stroke * (if (major) 1.8f else 1.45f)),
          strokeWidth = (if (major) 2f else 1f).dp.toPx(),
        )
      }
      val progress = sweep * frac
      if (frac > 0.001f) {
        drawArc(
          color = arcColor.copy(alpha = 0.10f),
          startAngle = startAngle,
          sweepAngle = progress,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = stroke * 2.4f, cap = StrokeCap.Round),
        )
        drawArc(
          color = arcColor.copy(alpha = 0.22f),
          startAngle = startAngle,
          sweepAngle = progress,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = stroke * 1.6f, cap = StrokeCap.Round),
        )
      }
      drawArc(
        color = arcColor,
        startAngle = startAngle,
        sweepAngle = progress.coerceAtLeast(0.5f),
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = stroke, cap = StrokeCap.Round),
      )
      val limitAngle = startAngle + sweep * (limit / gaugeMax).coerceIn(0f, 1f)
      drawLine(
        color = pal.text,
        start = point(limitAngle, radius - stroke * 0.95f),
        end = point(limitAngle, radius + stroke * 0.95f),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round,
      )
      if (live && frac > 0.001f) {
        val tip = point(startAngle + progress, radius)
        drawCircle(
          color = arcColor.copy(alpha = 0.15f + 0.25f * pulse),
          radius = stroke * (0.9f + 0.5f * pulse),
          center = tip,
        )
        drawCircle(color = pal.text, radius = stroke * 0.28f, center = tip)
      }
    }
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      BasicText(
        text = if (speed == null) "--" else fmt1(shown.toDouble()),
        style = monoStyle(58, bold = true, color = arcColor),
      )
      TText(text = "km/h", size = 15)
      TText(text = "LIMIT $limit", size = 12, color = pal.sub)
    }
  }
}

@Composable
fun Reveal(index: Int, content: @Composable () -> Unit) {
  var shown by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    delay(60L * index)
    shown = true
  }
  val a by animateFloatAsState(
    targetValue = if (shown) 1f else 0f,
    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
    label = "reveal",
  )
  Box(
    modifier = Modifier.graphicsLayer {
      alpha = a
      translationY = (1f - a) * 16.dp.toPx()
    },
  ) {
    content()
  }
}

@Composable
fun MenuIcon(open: Boolean, color: Color, modifier: Modifier = Modifier) {
  val t by animateFloatAsState(
    targetValue = if (open) 1f else 0f,
    animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
    label = "menuIcon",
  )
  Canvas(modifier = modifier.size(24.dp)) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val half = 10.dp.toPx()
    val gap = 6.dp.toPx()
    val w = 2.2.dp.toPx()
    fun bar(dy: Float, deg: Float, scale: Float, alpha: Float) {
      val rad = deg * (PI / 180.0)
      val dx = (cos(rad) * half * scale).toFloat()
      val dyy = (sin(rad) * half * scale).toFloat()
      drawLine(
        color = color.copy(alpha = alpha),
        start = Offset(cx - dx, cy + dy - dyy),
        end = Offset(cx + dx, cy + dy + dyy),
        strokeWidth = w,
        cap = StrokeCap.Round,
      )
    }
    bar(-gap * (1f - t), 45f * t, 1f, 1f)
    bar(0f, 0f, 1f - 0.9f * t, 1f - t)
    bar(gap * (1f - t), -45f * t, 1f, 1f)
  }
}
