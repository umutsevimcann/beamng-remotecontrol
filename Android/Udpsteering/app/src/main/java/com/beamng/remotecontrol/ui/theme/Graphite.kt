package com.beamng.remotecontrol.ui.theme

import android.app.Activity
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.os.ConfigurationCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.settings.SettingsManager

/** Which palette the app uses. [key] is what gets persisted. */
enum class ThemeMode(val key: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        /** Dark is the default: the drive screen is used at night, in dim rooms. */
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: DARK
    }
}

/**
 * One complete set of colours. Every colour the UI draws with comes from here. The values
 * are the ones of the game's own interface (ui-vue, MIT licence, docs/licenses).
 */
data class Palette(
    val dark: Boolean,
    val colorBlind: Boolean = false,
    // Grounds
    val bg0: Color,          // centre of the screen vignette
    val bg1: Color,
    val bg2: Color,          // screen edge
    val panelTop: Color,
    val panelBottom: Color,
    val edge: Color,         // hairline borders
    val track: Color,        // unlit gauge segments, bar tracks
    val inset: Color,        // recessed surfaces: data boxes, dial faces, thumbnails
    val selected: Color,     // fill of a selected card
    // Layers over the photo behind the menus
    val veil: Color,         // the photo's own tint
    val glass: Color,        // headings, plain buttons, the list of sections
    val sheet: Color,        // the page beside that list
    val row: Color,          // one setting on that page
    // Text
    val text: Color,
    val soft: Color,         // explanations on a row
    val muted: Color,        // labels, fine print
    val off: Color,          // unlit indicators
    // Accent + data
    val orange: Color,
    val onOrange: Color,     // text on orange buttons
    val blue: Color,
    val green: Color,
    val red: Color,
    val amber: Color,
)

val DarkPalette = Palette(
    dark = true,
    bg0 = Color(0xFF1F222A), bg1 = Color(0xFF151820), bg2 = Color(0xFF0F0F0F),
    panelTop = Color(0xFF282B33), panelBottom = Color(0xFF1F222A),
    edge = Color(0xFF353944), track = Color(0xFF353944),
    inset = Color(0xFF0F1117), selected = Color(0xFF4A2208),
    veil = Color(0xB80B0F16), glass = Color(0xB30F0F0F), sheet = Color(0xE6151820), row = Color(0xB0353944),
    text = Color(0xFFEBEBEB), soft = Color(0xFFB6BDCF), muted = Color(0xFFA7AEBF), off = Color(0xFF424651),
    orange = Color(0xFFFF6600), onOrange = Color(0xFF1A0D02), // BNG-Orange, the colour of BeamNG's brand guidelines
    blue = Color(0xFF4AA8FF), green = Color(0xFF4FDC88), red = Color(0xFFFB4B3A), amber = Color(0xFFFFC23D),
)

// Daylight palette: same roles, tuned for contrast on a pale ground (data colours
// are darker than their night versions so thin text and bars stay legible).
val LightPalette = Palette(
    dark = false,
    bg0 = Color(0xFFFFFFFF), bg1 = Color(0xFFF1F3F6), bg2 = Color(0xFFE4E7EC),
    panelTop = Color(0xFFFFFFFF), panelBottom = Color(0xFFF6F7F9),
    edge = Color(0xFFC9CEDA), track = Color(0xFFD5D9E2),
    inset = Color(0xFFECEFF3), selected = Color(0xFFFFE2CC),
    veil = Color(0x8CFFFFFF), glass = Color(0xE0F5F5F5), sheet = Color(0xF2F5F5F5), row = Color(0xD9D5D9E2),
    text = Color(0xFF151820), soft = Color(0xFF424651), muted = Color(0xFF535967), off = Color(0xFFB6BDCF),
    orange = Color(0xFFDA5706), onOrange = Color(0xFFFFFFFF),
    blue = Color(0xFF1977D8), green = Color(0xFF14844A), red = Color(0xFFC9301F), amber = Color(0xFF9A6A00),
)

// Colour-blind mode: red and green become yellow and blue, the pair that red-green colour
// blindness leaves apart. Yellow is ochre by day, where bright yellow would not be seen.
val DarkColorBlindPalette = DarkPalette.copy(colorBlind = true, green = DarkPalette.blue, red = Color(0xFFFFD84A))
val LightColorBlindPalette = LightPalette.copy(colorBlind = true, green = Color(0xFF1766B4), red = Color(0xFF946200))

/**
 * The app's look: the game's cool grays, one orange accent, four data colours, in a
 * night and a daylight palette. The parts built from it are in ui/GameParts.kt.
 *
 * The colours are properties backed by snapshot state, so code keeps writing
 * `Graphite.Text` — in composables and inside Canvas draw blocks alike — and
 * everything recomposes or redraws when the palette changes.
 */
object Graphite {
    var palette by mutableStateOf(DarkPalette)
        internal set

    val isDark get() = palette.dark
    val colorBlind get() = palette.colorBlind
    val Bg0 get() = palette.bg0
    val Bg1 get() = palette.bg1
    val Bg2 get() = palette.bg2
    val PanelTop get() = palette.panelTop
    val PanelBottom get() = palette.panelBottom
    val Edge get() = palette.edge
    val Track get() = palette.track
    val Inset get() = palette.inset
    val Selected get() = palette.selected
    val Veil get() = palette.veil
    val Glass get() = palette.glass
    val Sheet get() = palette.sheet
    val Row get() = palette.row
    val Text get() = palette.text
    val Soft get() = palette.soft
    val Muted get() = palette.muted
    val Off get() = palette.off
    val Orange get() = palette.orange
    val OnOrange get() = palette.onOrange
    val Blue get() = palette.blue
    val Green get() = palette.green
    val Red get() = palette.red
    val Amber get() = palette.amber
}

/** The user's theme choice, observable so a change in Settings repaints at once. */
object ThemeState {
    var mode by mutableStateOf(ThemeMode.DARK)
    var colorBlind by mutableStateOf(false)
    internal var loaded = false
}

/**
 * Overpass, the typeface of BeamNG's brand guidelines (SIL Open Font License 1.1,
 * see docs/licenses/Overpass-OFL.txt). Characters it lacks (Cyrillic, say) fall back
 * to the system font one by one.
 */
private val Overpass = FontFamily(
    Font(R.font.overpass_regular, FontWeight.Normal),
    Font(R.font.overpass_semibold, FontWeight.SemiBold),
    Font(R.font.overpass_bold, FontWeight.Bold),
    Font(R.font.overpass_extrabold, FontWeight.ExtraBold),
    Font(R.font.overpass_extrabolditalic, FontWeight.ExtraBold, FontStyle.Italic),
)

private val GraphiteTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 64.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 30.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 15.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, letterSpacing = 1.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 2.sp),
)

/** [forceDark]: night colours whatever the user chose, for a screen that is dark by its nature. */
@Composable
fun RemoteTheme(forceDark: Boolean = false, content: @Composable () -> Unit) {
    FreshLocale { ThemedContent(forceDark, content) }
}

/**
 * Activities handle a language change themselves (no restart, no blink). AppCompat
 * then updates the resources of an activity that is in the background without
 * telling its view tree, so Compose keeps showing the strings it already drew next
 * to newly drawn ones in the new language. Coming back to the foreground, compare
 * the language Compose believes in with the one the resources carry and, when they
 * differ, hand the tree the real configuration: every stringResource() then re-reads.
 */
@Composable
private fun FreshLocale(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val seen = LocalConfiguration.current
    var actual by remember { mutableStateOf(seen) }
    if (languageOf(seen) != languageOf(actual) && languageOf(seen) == languageOf(context.resources.configuration)) {
        actual = seen // the view tree was told after all
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
                val now = context.resources.configuration
                if (languageOf(now) != languageOf(actual)) actual = Configuration(now)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val provided = if (languageOf(actual) == languageOf(seen)) seen else actual
    CompositionLocalProvider(LocalConfiguration provides provided, content = content)
}

private fun languageOf(configuration: Configuration): String =
    ConfigurationCompat.getLocales(configuration).toLanguageTags()

@Composable
private fun ThemedContent(forceDark: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    // First composition of the process: adopt the saved choice.
    if (!ThemeState.loaded) {
        val settings = SettingsManager.getInstance(context)
        ThemeState.mode = settings.themeMode
        ThemeState.colorBlind = settings.isColorBlind
        ThemeState.loaded = true
    }
    val dark = forceDark || when (ThemeState.mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (ThemeState.colorBlind) {
        if (dark) DarkColorBlindPalette else LightColorBlindPalette
    } else {
        if (dark) DarkPalette else LightPalette
    }
    // Set before any child reads it in this composition. The palette is one for the whole
    // app, so only the screen in front may set it: during a transition two activities are
    // alive, and with [forceDark] they can want different ones.
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var drawnBefore by remember { mutableStateOf(false) }
    if ((lifecycle == Lifecycle.State.RESUMED || !drawnBefore) && Graphite.palette !== palette) Graphite.palette = palette
    SideEffect { drawnBefore = true }

    // The window behind Compose (cutout strip, first frame) and the system bar
    // icons must follow the palette too.
    val view = LocalView.current
    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        window.setBackgroundDrawable(ColorDrawable(palette.bg1.toArgb()))
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = palette.bg1.toArgb()
            window.navigationBarColor = palette.bg1.toArgb()
        }
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }

    val scheme = remember(palette) {
        if (dark) {
            darkColorScheme(
                primary = palette.orange, onPrimary = palette.onOrange, secondary = palette.green, tertiary = palette.blue,
                error = palette.red, background = palette.bg1, onBackground = palette.text, surface = palette.panelTop,
                onSurface = palette.text, surfaceVariant = palette.panelBottom, onSurfaceVariant = palette.muted, outline = palette.edge,
            )
        } else {
            lightColorScheme(
                primary = palette.orange, onPrimary = palette.onOrange, secondary = palette.green, tertiary = palette.blue,
                error = palette.red, background = palette.bg1, onBackground = palette.text, surface = palette.panelTop,
                onSurface = palette.text, surfaceVariant = palette.panelBottom, onSurfaceVariant = palette.muted, outline = palette.edge,
            )
        }
    }
    MaterialTheme(colorScheme = scheme, typography = GraphiteTypography) {
        // Text here sits on plain boxes, not on a Material Surface, so the family is set
        // as the default text style rather than only in the typography.
        ProvideTextStyle(LocalTextStyle.current.merge(TextStyle(fontFamily = Overpass)), content)
    }
}

/** The screen vignette every screen sits on. */
fun screenBackground(): Brush = Brush.radialGradient(listOf(Graphite.Bg0, Graphite.Bg1, Graphite.Bg2), radius = 1800f)

/** Arabic: read from the right, and its letters join and have no italics. */
@Composable
fun isArabic(): Boolean = ConfigurationCompat.getLocales(LocalConfiguration.current)[0]?.language == "ar"

/** A panel: vertical gradient, hairline edge, 14dp corners. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(Graphite.PanelTop, Graphite.PanelBottom)), shape)
            .border(1.dp, Graphite.Edge, shape),
        content = content,
    )
}

/** Layout sizes are expressed in Dp derived from screen height; text needs them as sp. */
@Composable
fun Dp.asSp(): TextUnit = with(LocalDensity.current) { toSp() }

/**
 * Letter spacing of [em] for the small capitals of labels. None in Arabic, where spacing
 * tears the joined letters apart.
 */
@Composable
fun tracking(em: Float): TextUnit = if (isArabic()) 0.em else em.em
