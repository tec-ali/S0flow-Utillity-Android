package de.tecali.scootercontrol

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
private fun useAppear(): Float {
  var shown by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { shown = true }
  val s by animateFloatAsState(
    targetValue = if (shown) 1f else 0f,
    animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
    label = "appear",
  )
  return s
}

@Composable
fun LanguageStep(ctrl: ScooterController, onNext: () -> Unit) {
  val p = LocalPalette.current
  val de = ctrl.lang == AppLang.DE
  val s = useAppear()
  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(p.bg)
      .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
      .safeDrawingPadding()
      .padding(24.dp)
      .graphicsLayer { alpha = s.coerceIn(0f, 1f) },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(28.dp),
  ) {
    Spacer(Modifier.weight(1f))
    Box(
      modifier = Modifier
        .size(96.dp)
        .graphicsLayer {
          scaleX = 0.5f + 0.5f * s
          scaleY = 0.5f + 0.5f * s
          rotationZ = -20f * (1f - s)
        }
        .clip(RoundedCornerShape(28.dp))
        .background(p.a),
      contentAlignment = Alignment.Center,
    ) { TText("⚡", size = 40, color = Color.White) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
      TText("Scooter Control", size = 30, weight = FontWeight.Bold)
      AnimatedContent(
        targetState = de,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
        label = "langHint",
      ) { d -> TText(if (d) "Wähle deine Sprache" else "Choose your language", size = 16, color = p.sub) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      LangRow("🇩🇪", "Deutsch", de) { if (!de) ctrl.toggleLang() }
      LangRow("🇬🇧", "English", !de) { if (de) ctrl.toggleLang() }
    }
    Spacer(Modifier.weight(1f))
    Btn(if (de) "Weiter" else "Continue", onNext, icon = Icons.Filled.PlayArrow, primary = true)
  }
}

@Composable
private fun LangRow(flag: String, name: String, selected: Boolean, onClick: () -> Unit) {
  val p = LocalPalette.current
  val border by animateColorAsState(if (selected) p.a else p.line, tween(200), label = "langBorder")
  val dot by animateFloatAsState(
    if (selected) 1f else 0f,
    spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
    label = "langDot",
  )
  val shape = RoundedCornerShape(16.dp)
  Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(p.card)
        .border(if (selected) 2.dp else 1.dp, border, shape)
        .padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TText(flag, size = 28)
      TText(name, modifier = Modifier.weight(1f), size = 18, weight = FontWeight.SemiBold)
      Box(
        modifier = Modifier.size(24.dp).border(2.dp, if (selected) p.a else p.sub.copy(alpha = 0.4f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          Modifier
            .size(14.dp)
            .graphicsLayer {
              scaleX = dot
              scaleY = dot
            }
            .clip(CircleShape)
            .background(p.a),
        )
      }
    }
  }
}

private class Slide(val icon: ImageVector, val title: String, val text: String)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IntroStep(de: Boolean, onDone: () -> Unit) {
  val p = LocalPalette.current
  val slides = listOf(
    Slide(
      Icons.Filled.Search,
      tr(de, "Connect", "Verbinden"),
      tr(de, "Search for your scooter and connect over Bluetooth with one tap.", "Such deinen Scooter und verbinde dich mit einem Tippen per Bluetooth."),
    ),
    Slide(
      Icons.Filled.PlayArrow,
      tr(de, "Speed & limit", "Tempo & Limit"),
      tr(de, "See your live speed on the gauge and set the speed limit with a swipe.", "Sieh dein Live-Tempo auf dem Tacho und stell das Tempolimit per Wischen ein."),
    ),
    Slide(
      Icons.Filled.LocationOn,
      "Cop Mode",
      tr(de, "Resets the speed limit automatically when you stand still, even in the background.", "Setzt das Tempolimit automatisch zurück, wenn du stehst, auch im Hintergrund."),
    ),
    Slide(
      Icons.Filled.Menu,
      tr(de, "Menu & design", "Menü & Design"),
      tr(de, "Every function is in the menu. Pick your color and light or dark mode under Design.", "Alle Funktionen findest du im Menü. Unter Design wählst du Farbe und Hell- oder Dunkelmodus."),
    ),
  )
  val pager = rememberPagerState(pageCount = { slides.size })
  val scope = rememberCoroutineScope()
  val last = pager.currentPage == slides.size - 1

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(p.bg)
      .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
      .safeDrawingPadding()
      .padding(bottom = 24.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 24.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Spacer(Modifier.weight(1f))
      val skipAlpha by animateFloatAsState(if (last) 0f else 1f, tween(200), label = "skip")
      Box(modifier = Modifier.graphicsLayer { alpha = skipAlpha }) {
        Pressable(onClick = { if (!last) onDone() }) {
          TText(tr(de, "Skip", "Überspringen"), size = 15, weight = FontWeight.SemiBold, color = p.sub)
        }
      }
    }
    HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
      SlideView(slides[page], visible = pager.currentPage == page)
    }
    Row(
      modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
      for (i in slides.indices) {
        val active = i == pager.currentPage
        val w by animateDpAsState(if (active) 24.dp else 8.dp, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "dot")
        val c by animateColorAsState(if (active) p.a else p.sub.copy(alpha = 0.3f), tween(200), label = "dotColor")
        Box(Modifier.width(w).height(8.dp).clip(CircleShape).background(c))
      }
    }
    Box(modifier = Modifier.padding(horizontal = 24.dp)) {
      Btn(
        if (last) tr(de, "Let's go", "Los geht's") else tr(de, "Next", "Weiter"),
        {
          if (last) {
            onDone()
          } else {
            scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
          }
        },
        icon = if (last) Icons.Filled.Check else Icons.Filled.PlayArrow,
        primary = true,
      )
    }
  }
}

@Composable
private fun SlideView(slide: Slide, visible: Boolean) {
  val p = LocalPalette.current
  val s by animateFloatAsState(
    if (visible) 1f else 0f,
    spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow),
    label = "slide",
  )
  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
  ) {
    Box(
      modifier = Modifier
        .size(170.dp)
        .graphicsLayer {
          scaleX = 0.8f + 0.2f * s
          scaleY = 0.8f + 0.2f * s
        },
      contentAlignment = Alignment.Center,
    ) {
      Box(
        Modifier
          .size(170.dp)
          .graphicsLayer {
            scaleX = 0.7f + 0.3f * s
            scaleY = 0.7f + 0.3f * s
          }
          .clip(CircleShape)
          .background(p.a.copy(alpha = 0.12f)),
      )
      Box(Modifier.size(110.dp).clip(CircleShape).background(p.a), contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { rotationZ = -30f * (1f - s) }) {
          Icon(slide.icon, Color.White, size = 46.dp)
        }
      }
    }
    TText(slide.title, size = 28, weight = FontWeight.Bold, align = TextAlign.Center)
    TText(slide.text, size = 16, color = p.sub, align = TextAlign.Center)
  }
}

@Composable
fun WebsitePopup(de: Boolean, onClose: () -> Unit) {
  val p = LocalPalette.current
  val uri = LocalUriHandler.current
  val s = useAppear()
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = (if (p.dark) 0.6f else 0.35f) * s.coerceIn(0f, 1f)))
      .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }
      .safeDrawingPadding(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .padding(horizontal = 28.dp)
        .graphicsLayer {
          scaleX = 0.85f + 0.15f * s
          scaleY = 0.85f + 0.15f * s
          alpha = s.coerceIn(0f, 1f)
        }
        .clip(RoundedCornerShape(26.dp))
        .background(p.card)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Box(
        modifier = Modifier
          .size(68.dp)
          .graphicsLayer { rotationZ = -90f * (1f - s) }
          .clip(CircleShape)
          .background(p.a),
        contentAlignment = Alignment.Center,
      ) { TText("🌐", size = 30) }
      TText(tr(de, "Visit my website", "Besuche meine Webseite"), size = 22, weight = FontWeight.Bold, align = TextAlign.Center)
      TText(tr(de, "Learn more about me on tecali.de.", "Erfahre auf tecali.de mehr über mich."), size = 15, color = p.sub, align = TextAlign.Center)
      Row(
        modifier = Modifier.clip(CircleShape).background(p.raised).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Filled.Info, p.sub, size = 16.dp)
        TText(tr(de, "This window only appears once.", "Dieses Fenster erscheint nur einmal."), size = 13, weight = FontWeight.Medium, color = p.sub)
      }
      Column(modifier = Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn(
          tr(de, "Open tecali.de", "tecali.de öffnen"),
          {
            try {
              uri.openUri("https://tecali.de")
            } catch (e: Exception) {
            }
            onClose()
          },
          primary = true,
        )
        Btn(tr(de, "Close", "Schließen"), onClose)
      }
    }
  }
}
