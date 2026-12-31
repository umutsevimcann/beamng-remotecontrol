package com.beamng.remotecontrol.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.asSp
import com.beamng.remotecontrol.ui.theme.isArabic

// The parts the menus are built from, in the look of the game's own main menu and options
// screen. Every size is in u: 1% of the screen height, less on a squarish screen.

/** Fixed in both themes: white stands on them. */
internal val MainButton = Color(0xFFDA5706)
internal val SecondButton = Color(0xFF2B475D)
internal val Chosen = Color(0xFFC24A06)
internal val DangerButton = Color(0xFFC62828)
internal val TileBase = Color(0xFF08192A)
internal val OnPhoto = Color(0xFFF5F5F5)
private val Stripe = Color(0xFFFF6600)

/** The narrowest the screen may be, in units, before everything scales down to fit. */
private const val MIN_WIDTH_UNITS = 165

/**
 * A menu screen: the photo behind, the content inside the safe area. [quiet]: blurred and
 * darker, for pages that are read. Arabic runs from the right here; the driving screens
 * do not use this and keep the wheel and the pedals where the thumbs know them.
 */
@Composable
fun GameScreen(quiet: Boolean, content: @Composable ColumnScope.(u: Dp) -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides if (isArabic()) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize().background(Graphite.Bg1)) {
            CoverImage(if (quiet) R.drawable.photo_drive_blur else R.drawable.photo_drive, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Graphite.Veil))
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val u = minOf(maxHeight / 100, maxWidth / MIN_WIDTH_UNITS)
                Column(Modifier.fillMaxSize().padding(horizontal = u * 6, vertical = u * 4.5f)) { content(u) }
            }
        }
    }
}

/** The slanted orange mark in front of every heading. */
private fun Modifier.stripe(): Modifier = drawBehind {
    val lean = size.height * 0.182f // half of tan 20 degrees
    val mark = Path().apply {
        moveTo(lean, 0f)
        lineTo(size.width + lean, 0f)
        lineTo(size.width - lean, size.height)
        lineTo(-lean, size.height)
        close()
    }
    drawPath(mark, Stripe)
}

/** The name of the screen at its top; with [onBack] the whole of it is the way back. */
@Composable
fun ScreenTitle(title: String, u: Dp, onBack: (() -> Unit)? = null) {
    val back = stringResource(R.string.menu_pad_back)
    Row(
        Modifier
            .height(u * 11.5f)
            .clip(RoundedCornerShape(u * 1.1f))
            .background(Graphite.Glass)
            .then(if (onBack == null) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = back, onClick = onBack)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(u * 2.6f))
        Box(Modifier.width(u * 3.4f).fillMaxHeight().stripe())
        Spacer(Modifier.width(u * 2.8f))
        if (onBack != null) GameIcon(GameIcon.BACK, Graphite.Text, u * 7)
        FitText(title, u * 6.2f, Graphite.Text, Modifier.padding(start = u * 0.6f, end = u * 3), maxLines = 1, heading = true)
    }
}

/** The heading of a group of settings or steps. */
@Composable
fun SectionTitle(text: String, u: Dp, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = u * 1.4f, bottom = u * 0.8f), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(u * 0.8f))
        Box(Modifier.width(u * 1.9f).height(u * 4.3f).stripe())
        Spacer(Modifier.width(u * 2.2f))
        FitText(text, u * 4.9f, Graphite.Text, Modifier.weight(1f), heading = true)
    }
}

/** [DANGER] is for what cannot be undone. */
enum class ButtonLook { PLAIN, MAIN, SECOND, DANGER }

/** A button; without a height in [modifier] it is as tall as a thumb needs. */
@Composable
fun GameButton(
    label: String, u: Dp, modifier: Modifier = Modifier, look: ButtonLook = ButtonLook.PLAIN, icon: GameIcon? = null,
    big: Boolean = false, onClick: () -> Unit,
) {
    val ink = if (look == ButtonLook.PLAIN) Graphite.Text else Color.White
    Row(
        modifier
            .heightIn(min = u * 9)
            .clip(RoundedCornerShape(u * 1.1f))
            .background(
                when (look) {
                    ButtonLook.PLAIN -> Graphite.Glass
                    ButtonLook.MAIN -> MainButton
                    ButtonLook.SECOND -> SecondButton
                    ButtonLook.DANGER -> DangerButton
                },
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = u * 2.4f, vertical = u * 0.5f),
        horizontalArrangement = Arrangement.spacedBy(u * 1.8f, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) GameIcon(icon, ink, u * 6.4f)
        FitText(label, u * (if (big) 5.8f else 4.6f), ink, Modifier.weight(1f, fill = false), heading = big, align = TextAlign.Center)
    }
}

/** A photo or picture tile of the main menu, its words at the lower edge. */
@Composable
fun GameTile(u: Dp, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable BoxScope.() -> Unit) = Box(
    modifier
        .clip(RoundedCornerShape(u * 2.2f))
        .background(TileBase)
        .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)),
    content = content,
)

/** Fills a tile with a photo, darker towards the words at the bottom. */
@Composable
fun BoxScope.TilePhoto(@DrawableRes photo: Int, strength: Float) {
    CoverImage(photo, Modifier.matchParentSize(), alpha = strength)
    Box(
        Modifier.matchParentSize().background(
            Brush.verticalGradient(0f to Color(0x33000000), 0.3f to Color(0x33000000), 1f to Color(0xD0000000)),
        ),
    )
}

/** Keeps light words readable on any photo. */
@Composable
fun photoShadow(u: Dp): Shadow =
    with(LocalDensity.current) { Shadow(Color(0xC0000000), Offset(0f, u.toPx() * 0.3f), u.toPx() * 1.4f) }

/** One entry of the list on the left of Settings and the guide. */
data class PageTab<T>(val page: T, val icon: GameIcon, val label: String)

/**
 * The game's options screen: a title, the list of pages on the left, the open one scrolling
 * on the right. [under] sits below the list. A page always opens at its top.
 */
@Composable
fun <T> PagesScreen(
    title: String, onBack: () -> Unit, tabs: List<PageTab<T>>, open: T, onOpen: (T) -> Unit,
    under: (@Composable ColumnScope.(u: Dp) -> Unit)? = null,
    /** A change of it scrolls back to the top. */
    place: Any? = open,
    page: @Composable ColumnScope.(u: Dp) -> Unit,
) = GameScreen(quiet = true) { u ->
    ScreenTitle(title, u, onBack)
    Spacer(Modifier.height(u * 2.6f))
    Row(Modifier.fillMaxSize().clip(RoundedCornerShape(u * 2.2f))) {
        Column(
            Modifier.width(u * 46).fillMaxHeight().background(Graphite.Glass).padding(start = u * 1.6f, top = u * 1.6f, bottom = u * 1.6f),
            verticalArrangement = Arrangement.spacedBy(u),
        ) {
            for (tab in tabs) {
                val on = tab.page == open
                val ink = if (on) Color.White else Graphite.Text
                Row(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .height(u * 12.4f)
                        .clip(RoundedCornerShape(topStart = u * 1.1f, bottomStart = u * 1.1f))
                        .background(if (on) Chosen else Color.Transparent)
                        .clickable(role = Role.Tab) { onOpen(tab.page) }
                        .semantics { selected = on }
                        .padding(horizontal = u * 2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GameIcon(tab.icon, ink, u * 6)
                    Spacer(Modifier.width(u * 2))
                    FitText(tab.label, u * 4.2f, ink, Modifier.weight(1f))
                }
            }
            under?.invoke(this, u)
        }
        val scroll = key(place) { rememberScrollState() }
        Column(
            Modifier.weight(1f).fillMaxHeight().background(Graphite.Sheet).verticalScroll(scroll).padding(horizontal = u * 3, vertical = u * 2.4f),
            verticalArrangement = Arrangement.spacedBy(u * 1.2f),
        ) { page(u) }
    }
}

/** The gray card one setting, or one step, sits on. */
fun Modifier.rowCard(u: Dp): Modifier = clip(RoundedCornerShape(u * 1.1f)).background(Graphite.Row)

/** One step of a guide: a large number, what to do, and [more] belonging to it. */
@Composable
fun NumberedStep(number: Int, text: String, u: Dp, more: (@Composable ColumnScope.() -> Unit)? = null) =
    Row(Modifier.fillMaxWidth().rowCard(u).padding(horizontal = u * 2.6f, vertical = u * 1.8f)) {
        FitText("$number", u * 7, if (Graphite.isDark) Stripe else Chosen, Modifier.width(u * 8), maxLines = 1, heading = true)
        Column(Modifier.weight(1f).padding(top = u * 1.2f), verticalArrangement = Arrangement.spacedBy(u)) {
            BodyText(text, u)
            more?.invoke(this)
        }
    }

/** The texts [lines] as a list with orange dots. */
@Composable
fun PointList(lines: List<Int>, u: Dp) = PointTexts(lines.map { stringResource(it) }, u)

@Composable
fun PointTexts(lines: List<String>, u: Dp) = Column(verticalArrangement = Arrangement.spacedBy(u * 1.2f)) {
    for (line in lines) {
        Row {
            Box(Modifier.padding(top = u * 1.9f).size(u * 1.4f).background(Stripe, CircleShape))
            BodyText(line, u, Modifier.padding(start = u * 2))
        }
    }
}

/** Letters of running text on a page. */
@Composable
fun BodyText(
    text: String, u: Dp, modifier: Modifier = Modifier, soft: Boolean = false, weight: FontWeight = FontWeight.SemiBold,
    color: Color = if (soft) Graphite.Soft else Graphite.Text,
) =
    Text(
        text, modifier, color = color, fontSize = (u * (if (soft) 3.5f else 4f)).asSp(), lineHeight = (u * (if (soft) 4.5f else 5.2f)).asSp(),
        fontWeight = weight,
    )
