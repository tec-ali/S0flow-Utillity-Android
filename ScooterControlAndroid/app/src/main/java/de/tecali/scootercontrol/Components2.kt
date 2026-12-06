package de.tecali.scootercontrol

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@Composable
fun NeonRow(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable RowScope.() -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.97f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    label = "rowScale",
  )
  val borderColor by animateColorAsState(
    targetValue = if (pressed) Neon.Bright else Neon.Glow,
    animationSpec = tween(durationMillis = 120),
    label = "rowBorder",
  )
  val shape = RoundedCornerShape(10.dp)
  Row(
    modifier = modifier
      .fillMaxWidth()
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .clip(shape)
      .background(Neon.Bg)
      .border(1.dp, borderColor, shape)
      .clickable(interactionSource = interaction, indication = null, onClick = onClick)
      .padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
    content = content,
  )
}

@Composable
fun ChoiceGrid(
  items: List<CharChoice>,
  selectedKey: String?,
  onPick: (String) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    items.chunked(3).forEach { rowItems ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        rowItems.forEach { choice ->
          NeonButton(
            text = choice.label,
            onClick = { onPick(choice.key) },
            modifier = Modifier.weight(1f),
            selected = choice.key == selectedKey,
          )
        }
        for (i in rowItems.size until 3) {
          Spacer(Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
fun AmbientBackground(modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "ambient")
  val phase by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 9000, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "ambientPhase",
  )
  Canvas(modifier = modifier.fillMaxSize()) {
    val topCenter = Offset(size.width * (0.15f + 0.7f * phase), -size.height * 0.04f)
    drawRect(
      brush = Brush.radialGradient(
        colors = listOf(Neon.Primary.copy(alpha = 0.17f), Color.Transparent),
        center = topCenter,
        radius = size.width * 0.95f,
      ),
    )
    val bottomCenter = Offset(size.width * (0.85f - 0.7f * phase), size.height * 1.03f)
    drawRect(
      brush = Brush.radialGradient(
        colors = listOf(Neon.Primary.copy(alpha = 0.11f), Color.Transparent),
        center = bottomCenter,
        radius = size.width * 0.85f,
      ),
    )
  }
}

@Composable
fun SubLabel(text: String, modifier: Modifier = Modifier) {
  TText(text = text, modifier = modifier.padding(top = 2.dp), size = 11, color = Neon.Dim)
}
