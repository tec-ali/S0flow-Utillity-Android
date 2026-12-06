package de.tecali.scootercontrol

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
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
  size: Int = 13,
  bold: Boolean = false,
  color: Color = Neon.Text,
  align: TextAlign = TextAlign.Start,
  maxLines: Int = Int.MAX_VALUE,
) {
  BasicText(
    text = text,
    modifier = modifier,
    style = monoStyle(size, bold, color, align),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
  )
}

@Composable
fun NeonCard(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  val shape = RoundedCornerShape(14.dp)
  Column(
    modifier = modifier
      .fillMaxWidth()
      .animateContentSize()
      .clip(shape)
      .background(Brush.verticalGradient(colors = listOf(Neon.CardTop, Neon.Card), startY = 0f, endY = 500f))
      .border(1.dp, Neon.Glow, shape)
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    content = content,
  )
}

@Composable
fun SectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  trailing: @Composable () -> Unit = {},
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TText("> $title", size = 15, bold = true, color = Neon.Primary)
      trailing()
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Neon.Glow))
  }
}

@Composable
fun NeonButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  selected: Boolean = false,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val haptic = LocalHapticFeedback.current

  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.95f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    label = "buttonScale",
  )
  val fill by animateColorAsState(
    targetValue = if (selected) {
      Neon.Primary.copy(alpha = 0.28f)
    } else if (pressed) {
      Neon.Primary.copy(alpha = 0.16f)
    } else {
      Neon.Card
    },
    animationSpec = tween(durationMillis = 160),
    label = "buttonFill",
  )
  val border by animateColorAsState(
    targetValue = if (!enabled) {
      Neon.Primary.copy(alpha = 0.3f)
    } else if (selected) {
      Neon.Bright
    } else {
      Neon.Primary
    },
    animationSpec = tween(durationMillis = 160),
    label = "buttonBorder",
  )
  val labelColor = if (!enabled) {
    Neon.Primary.copy(alpha = 0.4f)
  } else if (selected) {
    Neon.Bright
  } else {
    Neon.Primary
  }

  Box(
    modifier = modifier
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .clip(CircleShape)
      .background(fill)
      .border(1.dp, border, CircleShape)
      .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onClick()
      }
      .padding(horizontal = 16.dp, vertical = 11.dp),
    contentAlignment = Alignment.Center,
  ) {
    TText(text = text, size = 13, bold = true, color = labelColor, align = TextAlign.Center)
  }
}

@Composable
fun CommandGrid(
  items: List<Cmd>,
  enabled: Boolean,
  selected: String?,
  onCmd: (Cmd) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    items.chunked(2).forEach { rowItems ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        rowItems.forEach { cmd ->
          NeonButton(
            text = cmd.name,
            onClick = { onCmd(cmd) },
            modifier = Modifier.weight(1f),
            enabled = enabled,
            selected = cmd.name == selected,
          )
        }
        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
      }
    }
  }
}

@Composable
fun BoltIcon(modifier: Modifier = Modifier, color: Color = Neon.Bright) {
  Canvas(modifier = modifier.size(18.dp)) {
    val w = size.width
    val h = size.height
    val p = Path()
    p.moveTo(w * 0.62f, 0f)
    p.lineTo(w * 0.18f, h * 0.56f)
    p.lineTo(w * 0.46f, h * 0.56f)
    p.lineTo(w * 0.34f, h)
    p.lineTo(w * 0.82f, h * 0.40f)
    p.lineTo(w * 0.54f, h * 0.40f)
    p.close()
    drawPath(p, color)
  }
}

@Composable
fun Chevron(rotation: Float, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.size(12.dp).graphicsLayer { rotationZ = rotation }) {
    val p = Path()
    p.moveTo(size.width * 0.25f, 0f)
    p.lineTo(size.width * 0.85f, size.height / 2f)
    p.lineTo(size.width * 0.25f, size.height)
    p.close()
    drawPath(p, Neon.Primary)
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
fun RadarPulse(modifier: Modifier = Modifier, color: Color = Neon.Primary) {
  val transition = rememberInfiniteTransition(label = "radar")
  val phase by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(animation = tween(durationMillis = 1800, easing = LinearEasing)),
    label = "radarPhase",
  )
  Canvas(modifier = modifier.size(44.dp)) {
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
  val level = if (rssi >= -60) {
    4
  } else if (rssi >= -70) {
    3
  } else if (rssi >= -82) {
    2
  } else {
    1
  }
  Canvas(modifier = modifier.size(width = 22.dp, height = 14.dp)) {
    val bw = size.width / 7f
    for (i in 0 until 4) {
      val h = size.height * (0.35f + 0.65f * (i / 3f))
      drawRoundRect(
        color = if (i < level) Neon.Primary else Neon.Glow,
        topLeft = Offset(i * bw * 1.75f, size.height - h),
        size = Size(bw, h),
        cornerRadius = CornerRadius(1.dp.toPx()),
      )
    }
  }
}

@Composable
fun IdleBar(progress: Float, active: Boolean, modifier: Modifier = Modifier) {
  val p by animateFloatAsState(
    targetValue = progress.coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 900, easing = LinearEasing),
    label = "idleBar",
  )
  Canvas(modifier = modifier.fillMaxWidth().height(6.dp)) {
    val r = CornerRadius(size.height / 2f)
    drawRoundRect(color = Neon.GlowSoft, cornerRadius = r)
    drawRoundRect(
      color = if (active) Neon.Primary else Neon.Dim,
      size = Size(size.width * p, size.height),
      cornerRadius = r,
    )
  }
}

@Composable
fun NeonField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  keyboardType: KeyboardType = KeyboardType.Text,
) {
  val focus = LocalFocusManager.current
  var focused by remember { mutableStateOf(false) }
  val borderColor by animateColorAsState(
    targetValue = if (focused) Neon.Bright else Neon.Glow,
    animationSpec = tween(durationMillis = 150),
    label = "fieldBorder",
  )
  val shape = RoundedCornerShape(10.dp)
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    TText(text = label, size = 11, color = Neon.Dim)
    BasicTextField(
      value = value,
      onValueChange = onValueChange,
      singleLine = true,
      textStyle = monoStyle(14, color = Neon.Text),
      cursorBrush = SolidColor(Neon.Bright),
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
            .background(Neon.Bg)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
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
  height: Dp = 64.dp,
  tickStep: Int = 1,
  showBolt: Boolean = false,
) {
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
  val dim by animateFloatAsState(
    targetValue = if (enabled) 1f else 0.4f,
    animationSpec = tween(durationMillis = 200),
    label = "sliderDim",
  )
  val shape = RoundedCornerShape(height / 2.6f)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(height)
      .graphicsLayer { alpha = dim }
      .clip(shape)
      .background(Neon.Bg)
      .border(1.dp, Neon.Primary.copy(alpha = 0.7f), shape)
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
      if (fillW > 0f) {
        drawRect(
          brush = Brush.horizontalGradient(
            colors = listOf(Neon.Primary.copy(alpha = 0.18f), Neon.Primary.copy(alpha = 0.75f)),
            startX = 0f,
            endX = fillW.coerceAtLeast(1f),
          ),
          size = Size(fillW, h),
        )
      }
      if (tickStep > 0) {
        var i = min
        while (i <= max) {
          val x = w * ((i - min).toFloat() / span.toFloat())
          drawLine(
            color = if (x <= fillW) Neon.Bright.copy(alpha = 0.55f) else Neon.Primary.copy(alpha = 0.22f),
            start = Offset(x, h * 0.80f),
            end = Offset(x, h * 0.92f),
            strokeWidth = 1.dp.toPx(),
          )
          i += tickStep
        }
      }
      drawLine(
        color = Neon.Bright,
        start = Offset(fillW, 0f),
        end = Offset(fillW, h),
        strokeWidth = 3.dp.toPx(),
      )
    }
    Row(
      modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (showBolt) BoltIcon() else Spacer(Modifier.width(1.dp))
      TText(
        text = format(draft),
        size = if (height >= 56.dp) 18 else 14,
        bold = true,
        color = Color.White,
      )
    }
  }
}

@Composable
fun SpeedGauge(
  speed: Double?,
  limit: Int,
  live: Boolean,
  limitLabel: String,
  modifier: Modifier = Modifier,
) {
  val target = ((speed ?: 0.0).toFloat() / GAUGE_MAX).coerceIn(0f, 1f)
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
    targetValue = if (over) Neon.Warn else Neon.Primary,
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
        color = Neon.GlowSoft,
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
          color = Neon.Dim.copy(alpha = if (major) 0.9f else 0.5f),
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

      val limitAngle = startAngle + sweep * (limit / GAUGE_MAX).coerceIn(0f, 1f)
      drawLine(
        color = Neon.Text,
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
        drawCircle(color = Neon.Text, radius = stroke * 0.28f, center = tip)
      }
    }
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      TText(
        text = if (speed == null) "--" else fmt1(shown.toDouble()),
        size = 58,
        bold = true,
        color = arcColor,
      )
      TText(text = "km/h", size = 15, color = Neon.Text)
      TText(text = "$limitLabel $limit", size = 12, color = Neon.Dim)
    }
  }
}

@Composable
fun CollapsibleCard(
  title: String,
  modifier: Modifier = Modifier,
  startOpen: Boolean = false,
  badge: String? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  var open by rememberSaveable { mutableStateOf(startOpen) }
  val rotation by animateFloatAsState(
    targetValue = if (open) 90f else 0f,
    animationSpec = tween(durationMillis = 220),
    label = "chevron",
  )
  val interaction = remember { MutableInteractionSource() }

  NeonCard(modifier = modifier) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable(interactionSource = interaction, indication = null) { open = !open },
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TText("> $title", size = 15, bold = true, color = Neon.Primary)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (badge != null) TText(badge, size = 11, color = Neon.Dim)
        Chevron(rotation = rotation)
      }
    }
    AnimatedVisibility(
      visible = open,
      enter = expandVertically() + fadeIn(),
      exit = shrinkVertically() + fadeOut(),
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
      )
    }
  }
}

@Composable
fun Reveal(index: Int, content: @Composable () -> Unit) {
  var shown by remember { mutableStateOf(BootState.played) }
  LaunchedEffect(Unit) {
    if (!shown) {
      delay(90L * index)
      shown = true
    }
  }
  val a by animateFloatAsState(
    targetValue = if (shown) 1f else 0f,
    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
    label = "reveal",
  )
  Box(
    modifier = Modifier.graphicsLayer {
      alpha = a
      translationY = (1f - a) * 20.dp.toPx()
    },
  ) {
    content()
  }
}

@Composable
fun BootHeader(de: Boolean, onToggleLang: () -> Unit) {
  val full = "> SCOOTER_CTRL"
  var count by remember { mutableStateOf(if (BootState.played) full.length else 0) }
  LaunchedEffect(Unit) {
    if (count < full.length) {
      for (i in 1..full.length) {
        count = i
        delay(55L)
      }
    }
  }
  val transition = rememberInfiniteTransition(label = "cursor")
  val cursor by transition.animateFloat(
    initialValue = 1f,
    targetValue = 0.1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 650, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "cursorAlpha",
  )
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      TText(text = full.take(count), size = 20, bold = true, color = Neon.Primary)
      Spacer(Modifier.width(4.dp))
      Box(
        modifier = Modifier
          .size(width = 10.dp, height = 20.dp)
          .graphicsLayer { alpha = cursor }
          .background(Neon.Primary),
      )
    }
    NeonButton(text = if (de) "EN" else "DE", onClick = onToggleLang)
  }
}
