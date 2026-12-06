package de.tecali.scootercontrol

import android.Manifest
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

enum class Page {
  HOME, CONNECTION, COP, MODES, CODES, SCOOTER, SOURCE, FRAMES, HEX, LOG, DESIGN, CREDITS;

  val icon: ImageVector
    get() = when (this) {
      HOME -> Icons.Filled.Home
      CONNECTION -> Icons.Filled.Search
      COP -> Icons.Filled.LocationOn
      MODES -> Icons.Filled.Settings
      CODES -> Icons.Filled.Menu
      SCOOTER -> Icons.Filled.Lock
      SOURCE -> Icons.Filled.Build
      FRAMES -> Icons.Filled.Info
      HEX -> Icons.Filled.Edit
      LOG -> Icons.Filled.Notifications
      DESIGN -> Icons.Filled.Star
      CREDITS -> Icons.Filled.AccountCircle
    }

  fun title(de: Boolean): String = when (this) {
    HOME -> tr(de, "Dashboard", "Übersicht")
    CONNECTION -> tr(de, "Connection", "Verbindung")
    COP -> "Cop Mode"
    MODES -> tr(de, "Ride mode", "Fahrmodus")
    CODES -> tr(de, "km/h codes", "km/h-Codes")
    SCOOTER -> "Scooter"
    SOURCE -> tr(de, "Data sources", "Datenquellen")
    FRAMES -> "Live Frames"
    HEX -> tr(de, "Hex command", "Hex-Befehl")
    LOG -> "Log"
    DESIGN -> "Design"
    CREDITS -> "Credits"
  }
}

enum class OnbStep { LANGUAGE, INTRO, WEBSITE, DONE }

private fun scanPermissions(): Array<String> =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
  } else {
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
  }

private fun ridePermissions(): Array<String> {
  val list = ArrayList<String>()
  list.add(Manifest.permission.ACCESS_FINE_LOCATION)
  list.add(Manifest.permission.ACCESS_COARSE_LOCATION)
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) list.add(Manifest.permission.BLUETOOTH_CONNECT)
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) list.add(Manifest.permission.POST_NOTIFICATIONS)
  return list.toTypedArray()
}

@Composable
fun RootScreen(ctrl: ScooterController, theme: ThemeStore) {
  AnimatedPalette(theme) {
    val p = LocalPalette.current
    val context = LocalContext.current
    LaunchedEffect(p.dark) {
      val activity = context as? ComponentActivity
      val clear = android.graphics.Color.TRANSPARENT
      val style = if (p.dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
      activity?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
    var step by rememberSaveable { mutableStateOf(if (theme.onboardingDone) OnbStep.DONE else OnbStep.LANGUAGE) }
    Box(modifier = Modifier.fillMaxSize()) {
      MainScreen(ctrl, theme)
      AnimatedContent(
        targetState = step,
        transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) },
        label = "onboarding",
      ) { s ->
        when (s) {
          OnbStep.LANGUAGE -> LanguageStep(ctrl) { step = OnbStep.INTRO }
          OnbStep.INTRO -> IntroStep(ctrl.lang == AppLang.DE) {
            theme.finishOnboarding()
            step = OnbStep.WEBSITE
          }
          OnbStep.WEBSITE -> WebsitePopup(ctrl.lang == AppLang.DE) { step = OnbStep.DONE }
          OnbStep.DONE -> Box(Modifier.size(0.dp))
        }
      }
    }
  }
}

@Composable
fun MainScreen(ctrl: ScooterController, theme: ThemeStore) {
  val p = LocalPalette.current
  val de = ctrl.lang == AppLang.DE
  var page by rememberSaveable { mutableStateOf(Page.HOME) }
  var menuOpen by rememberSaveable { mutableStateOf(false) }

  val go: (Page) -> Unit = { target ->
    page = target
    menuOpen = false
  }
  BackHandler(enabled = menuOpen || page != Page.HOME) {
    if (menuOpen) {
      menuOpen = false
    } else {
      page = Page.HOME
    }
  }

  val scanLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
    onResult = { _ ->
      if (ctrl.hasBtPermissions()) {
        ctrl.startScan()
      } else {
        ctrl.notice = Notice.NO_PERMISSION
      }
    },
  )
  val rideLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
    onResult = { _ -> ctrl.startRide() },
  )
  val onScan: () -> Unit = { if (ctrl.hasBtPermissions()) ctrl.startScan() else scanLauncher.launch(scanPermissions()) }
  val onStartRide: () -> Unit = { if (ctrl.hasRidePermissions()) ctrl.startRide() else rideLauncher.launch(ridePermissions()) }

  val scale by animateFloatAsState(
    targetValue = if (menuOpen) 0.94f else 1f,
    animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
    label = "mainScale",
  )

  Box(modifier = Modifier.fillMaxSize().background(p.bg)) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .safeDrawingPadding(),
    ) {
      TopBar(ctrl, theme, page.title(de), menuOpen) { menuOpen = !menuOpen }
      AnimatedContent(
        targetState = page,
        modifier = Modifier.weight(1f),
        transitionSpec = {
          (slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)) { w -> w } + fadeIn()) togetherWith
            (slideOutHorizontally(tween(250)) { w -> -w / 3 } + fadeOut(tween(200)))
        },
        label = "page",
      ) { pg ->
        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 40.dp),
        ) {
          when (pg) {
            Page.HOME -> HomePage(ctrl, de, go)
            Page.CONNECTION -> ConnectionPage(ctrl, de, onScan)
            Page.COP -> CopPage(ctrl, de, onStartRide)
            Page.MODES -> ModesPage(ctrl, de)
            Page.CODES -> CodesPage(ctrl, de)
            Page.SCOOTER -> ScooterPage(ctrl, de)
            Page.SOURCE -> SourcePage(ctrl, de)
            Page.FRAMES -> FramesPage(ctrl, de)
            Page.HEX -> HexPage(ctrl, de)
            Page.LOG -> LogPage(ctrl, de)
            Page.DESIGN -> DesignPage(ctrl, theme, de)
            Page.CREDITS -> CreditsPage(de)
          }
        }
      }
    }
    AnimatedVisibility(visible = menuOpen, enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = if (p.dark) 0.55f else 0.25f))
          .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { menuOpen = false },
      )
    }
    AnimatedVisibility(
      visible = menuOpen,
      enter = slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)) { w -> -w },
      exit = slideOutHorizontally(tween(220)) { w -> -w },
    ) {
      SideMenu(ctrl, page, go) { menuOpen = false }
    }
  }
}

@Composable
private fun CircleButton(onClick: () -> Unit, content: @Composable () -> Unit) {
  val p = LocalPalette.current
  Pressable(onClick = onClick) {
    Box(
      modifier = Modifier.size(44.dp).clip(CircleShape).background(p.card),
      contentAlignment = Alignment.Center,
    ) { content() }
  }
}

@Composable
private fun TopBar(ctrl: ScooterController, theme: ThemeStore, title: String, menuOpen: Boolean, onMenu: () -> Unit) {
  val p = LocalPalette.current
  val turn by animateFloatAsState(
    targetValue = if (theme.dark) 0f else 180f,
    animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
    label = "themeTurn",
  )
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    CircleButton(onClick = onMenu) { MenuIcon(menuOpen, p.text) }
    AnimatedContent(
      targetState = title,
      modifier = Modifier.weight(1f),
      transitionSpec = { (slideInVertically { h -> h / 2 } + fadeIn()) togetherWith (slideOutVertically { h -> -h / 2 } + fadeOut()) },
      label = "title",
    ) { t -> TText(t, size = 24, weight = FontWeight.Bold, maxLines = 1) }
    StatusDot(
      color = when (ctrl.link) {
        LinkState.CONNECTED -> p.a
        LinkState.OFFLINE -> p.sub
        else -> p.warn
      },
      pulsing = ctrl.link == LinkState.SCANNING || ctrl.link == LinkState.CONNECTING,
    )
    CircleButton(onClick = { theme.pickDark(!theme.dark) }) {
      Box(modifier = Modifier.graphicsLayer { rotationZ = turn }) {
        TText(if (theme.dark) "☾" else "☀", size = 18, weight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun SideMenu(ctrl: ScooterController, current: Page, go: (Page) -> Unit, close: () -> Unit) {
  val p = LocalPalette.current
  val de = ctrl.lang == AppLang.DE
  var drag by remember { mutableStateOf(0f) }
  Column(
    modifier = Modifier
      .width(300.dp)
      .fillMaxHeight()
      .background(p.card)
      .pointerInput(Unit) {
        detectHorizontalDragGestures(
          onDragStart = { drag = 0f },
          onDragEnd = { if (drag < -60f) close() },
          onHorizontalDrag = { _, amount -> drag += amount },
        )
      }
      .safeDrawingPadding()
      .padding(20.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
      Box(
        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(p.a),
        contentAlignment = Alignment.Center,
      ) { TText("⚡", size = 22, color = Color.White) }
      Column {
        TText("Scooter Control", size = 18, weight = FontWeight.Bold)
        TText(linkText(ctrl.link, de), size = 13, color = p.sub)
      }
    }
    Spacer(Modifier.size(20.dp))
    Column(
      modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Page.entries.forEachIndexed { i, pg ->
        MenuRow(
          page = pg,
          de = de,
          selected = pg == current,
          index = i,
          dot = (pg == Page.COP && ctrl.rideActive) || (pg == Page.CONNECTION && ctrl.ready),
        ) { go(pg) }
      }
    }
    Row(modifier = Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
      TText("made by tec-Ali", modifier = Modifier.weight(1f), size = 13, weight = FontWeight.Medium, color = p.sub)
      Btn(if (de) "EN" else "DE", { ctrl.toggleLang() }, fill = false)
    }
  }
}

@Composable
private fun MenuRow(page: Page, de: Boolean, selected: Boolean, index: Int, dot: Boolean, onClick: () -> Unit) {
  val p = LocalPalette.current
  var shown by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    delay(50L + 30L * index)
    shown = true
  }
  val a by animateFloatAsState(
    targetValue = if (shown) 1f else 0f,
    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
    label = "menuRow",
  )
  val bg by animateColorAsState(if (selected) p.a.copy(alpha = 0.12f) else Color.Transparent, tween(200), label = "menuRowBg")
  val fg = if (selected) p.a else p.text
  Pressable(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .graphicsLayer {
        alpha = a
        translationX = (1f - a) * -24.dp.toPx()
      },
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(bg)
        .padding(horizontal = 14.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(page.icon, fg, size = 20.dp)
      TText(
        page.title(de),
        modifier = Modifier.weight(1f),
        size = 16,
        weight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = fg,
      )
      if (dot) Box(Modifier.size(8.dp).clip(CircleShape).background(p.a))
    }
  }
}
