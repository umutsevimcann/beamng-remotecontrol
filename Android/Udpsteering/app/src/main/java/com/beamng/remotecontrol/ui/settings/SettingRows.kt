package com.beamng.remotecontrol.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.os.ConfigurationCompat
import com.beamng.remotecontrol.ui.BodyText
import com.beamng.remotecontrol.ui.Chosen
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameIcon
import com.beamng.remotecontrol.ui.MainButton
import com.beamng.remotecontrol.ui.rowCard
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.reflect.KMutableProperty0

/** One setting: its name and explanation on the left, [control] on the right. */
@Composable
internal fun SettingRow(title: String, subtitle: String, u: Dp, modifier: Modifier = Modifier, control: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().rowCard(u).heightIn(min = u * 13).padding(horizontal = u * 2.6f, vertical = u * 1.5f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = u * 3)) { RowWords(title, subtitle, u) }
        control()
    }
}

@Composable
private fun RowWords(title: String, subtitle: String, u: Dp) {
    BodyText(title, u, weight = FontWeight.Bold)
    if (subtitle.isNotEmpty()) BodyText(subtitle, u, soft = true)
}

/** An on/off setting: the whole row is the target. Returns whether it is on. */
@Composable
internal fun settingToggle(
    @StringRes title: Int, @StringRes subtitle: Int, setting: KMutableProperty0<Boolean>, u: Dp, onChange: (Boolean) -> Unit = {},
): Boolean {
    var on by remember(setting.name) { mutableStateOf(setting.get()) }
    SettingRow(
        stringResource(title), stringResource(subtitle), u,
        Modifier.clip(RoundedCornerShape(u * 1.1f)).toggleable(on, role = Role.Switch) {
            on = it
            setting.set(it)
            onChange(it)
        },
    ) { GameSwitch(on, u) }
    return on
}

/** An on/off setting with its two texts, for a page that shows many of them. */
internal class Toggle(@StringRes val title: Int, @StringRes val subtitle: Int, val setting: KMutableProperty0<Boolean>)

/** Switches in two columns; every one of them is still a setting of its own. */
@Composable
internal fun ToggleGrid(toggles: List<Toggle>, u: Dp, onChange: () -> Unit = {}) {
    for (pair in toggles.chunked(2)) Halves(u) { for (toggle in pair) ToggleCard(toggle, u, onChange) }
}

/**
 * Up to two cards, each half as wide as the page and as tall as the taller one. A Row with weights
 * asks for the height at a width that can be a pixel off, and a text that just fits loses a line.
 */
@Composable
private fun Halves(u: Dp, cards: @Composable () -> Unit) = Layout(cards, Modifier.fillMaxWidth()) { measurables, room ->
    val gap = (u * 1.4f).roundToPx()
    val width = (room.maxWidth - gap) / 2
    val height = measurables.maxOf { it.maxIntrinsicHeight(width) }
    val placed = measurables.map { it.measure(Constraints.fixed(width, height)) }
    layout(room.maxWidth, height) { placed.forEachIndexed { i, card -> card.placeRelative(i * (width + gap), 0) } }
}

@Composable
private fun ToggleCard(toggle: Toggle, u: Dp, onChange: () -> Unit) {
    var on by remember(toggle.setting.name) { mutableStateOf(toggle.setting.get()) }
    Column(
        Modifier.rowCard(u).toggleable(on, role = Role.Switch) {
            on = it
            toggle.setting.set(it)
            onChange()
        }.padding(horizontal = u * 2.2f, vertical = u * 1.5f),
        verticalArrangement = Arrangement.spacedBy(u * 0.6f),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FitText(stringResource(toggle.title), u * 4.2f, Graphite.Text, Modifier.weight(1f).padding(end = u * 2))
            GameSwitch(on, u * 0.85f)
        }
        BodyText(stringResource(toggle.subtitle), u, soft = true)
    }
}

/** The way to a page of its own: what is chosen there is shown as a [picture] and in words. */
@Composable
internal fun PageRow(title: String, value: String, u: Dp, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().rowCard(u).clickable(role = Role.Button, onClick = onClick).heightIn(min = u * 10.6f)
        .padding(start = u * 0.6f, end = u * 2.6f, top = u * 0.4f, bottom = u * 0.4f),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(u * 15, u * 9.8f).clip(RoundedCornerShape(u * 0.9f)).background(Graphite.Inset), contentAlignment = Alignment.Center, content = picture)
    Column(Modifier.weight(1f).padding(horizontal = u * 2.4f)) { RowWords(title, value, u) }
    GameIcon(GameIcon.FORWARD, Graphite.Orange, u * 5)
}

@Composable
internal fun PageRow(title: String, value: String, icon: GameIcon, u: Dp, onClick: () -> Unit) =
    PageRow(title, value, u, onClick) { GameIcon(icon, Graphite.Text, u * 6.4f) }

/** Settings hardly anyone needs, out of the way until they are asked for. */
@Composable
internal fun Folded(title: String, subtitle: String, u: Dp, startOpen: Boolean, content: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(startOpen) }
    SettingRow(title, subtitle, u, Modifier.clip(RoundedCornerShape(u * 1.1f)).clickable(role = Role.Button) { open = !open }) {
        GameIcon(if (open) GameIcon.UP else GameIcon.DOWN, Graphite.Orange, u * 5)
    }
    if (open) content()
}

/** Short values one after the other, as the language writes a list. */
@Composable
internal fun listed(vararg values: String): String = values.filter { it.isNotEmpty() }.joinToString(
    when (LocalConfiguration.current.let { ConfigurationCompat.getLocales(it)[0]?.language }) {
        "ar" -> "، "
        "ja", "zh" -> "、"
        else -> ", "
    },
)

@Composable
internal fun GameSwitch(on: Boolean, u: Dp) {
    val place by animateFloatAsState(if (on) 1f else 0f, label = "switch")
    val fromRight = LocalLayoutDirection.current == LayoutDirection.Rtl
    // The game's: a white track with an orange knob. On a daylight page white would vanish.
    val trackOn = if (Graphite.isDark) Color(0xFFEBEBEB) else MainButton
    val knobOn = if (Graphite.isDark) Color(0xFFA54106) else Color.White
    val trackOff = if (Graphite.isDark) Color(0xFF606570) else Color(0xFF808696)
    Canvas(Modifier.size(u * 11.6f, u * 7)) {
        val at = if (fromRight) 1f - place else place
        val r = size.height / 2
        drawRoundRect(if (on) trackOn else trackOff, cornerRadius = CornerRadius(r))
        drawCircle(if (on) knobOn else Color(0xFFEBEBEB), r * 0.77f, Offset(r + (size.width - 2 * r) * at, r))
    }
}

/** A setting on a scale. [value] writes the number beside it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingSlider(
    @StringRes title: Int, @StringRes subtitle: Int, start: Float, range: ClosedFloatingPointRange<Float>, u: Dp,
    value: @Composable (Float) -> String, onChange: (Float) -> Unit,
) {
    var position by remember { mutableFloatStateOf(start) }
    val name = stringResource(title)
    SettingRow(name, stringResource(subtitle), u) {
        Slider(
            value = position,
            onValueChange = {
                position = it
                onChange(it)
            },
            valueRange = range,
            modifier = Modifier.width(u * 38).semantics { contentDescription = name },
            thumb = { Box(Modifier.size(u * 5.2f).background(if (Graphite.isDark) Color(0xFFF5F5F5) else MainButton, CircleShape)) },
            track = { state ->
                val fromRight = LocalLayoutDirection.current == LayoutDirection.Rtl
                val rest = if (Graphite.isDark) Color(0xFF606570) else Color(0xFFA7AEBF)
                Box(
                    Modifier.fillMaxWidth().height(u * 1.6f).drawBehind {
                        val span = state.valueRange.endInclusive - state.valueRange.start
                        val filled = size.width * ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f)
                        val round = CornerRadius(size.height / 2)
                        drawRoundRect(rest, cornerRadius = round)
                        drawRoundRect(Color(0xFFFF6600), Offset(if (fromRight) size.width - filled else 0f, 0f), Size(filled, size.height), round)
                    },
                )
            },
        )
        FitText(value(position), u * 4, Graphite.Text, Modifier.width(u * 11), maxLines = 1, align = TextAlign.End)
    }
}

/** A setting with a few named answers under its explanation; [lastWidth] = room for a longer last one, 1 = like the others. */
@Composable
internal fun SettingOptions(
    @StringRes title: Int, @StringRes subtitle: Int, options: List<Int>, start: Int, u: Dp, lastWidth: Float = 1f, onSelect: (Int) -> Unit,
) {
    var chosen by remember { mutableStateOf(start) }
    Column(Modifier.fillMaxWidth().rowCard(u).padding(horizontal = u * 2.6f, vertical = u * 1.6f)) {
        RowWords(stringResource(title), stringResource(subtitle), u)
        Spacer(Modifier.height(u * 1.4f))
        EqualRow(u) {
            options.forEachIndexed { i, label ->
                Choice(stringResource(label), chosen == i, u, Modifier.weight(if (i == options.lastIndex) lastWidth else 1f).fillMaxHeight(), Graphite.Glass) {
                    chosen = i
                    onSelect(i)
                }
            }
        }
    }
}

/** Cards side by side, all as tall as the tallest. */
@Composable
internal fun EqualRow(u: Dp, content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(u * 1.4f), content = content)

/** A button that stays lit while it is the chosen one, with an optional second line; [low] where a whole page has to fit. */
@Composable
internal fun Choice(
    label: String, on: Boolean, u: Dp, modifier: Modifier, ground: Color = Graphite.Row, subtitle: String? = null, low: Boolean = false, onClick: () -> Unit,
) = Column(
    modifier
        .heightIn(min = u * if (low) 8.8f else 11f)
        .clip(RoundedCornerShape(u * 1.1f))
        .background(if (on) Chosen else ground)
        .clickable(role = Role.RadioButton, onClick = onClick)
        .semantics { selected = on }
        .padding(horizontal = u * 1.6f, vertical = u),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) {
    FitText(label, u * 4.2f, if (on) Color.White else Graphite.Text, align = TextAlign.Center)
    if (subtitle != null) {
        Spacer(Modifier.height(u * 0.4f))
        FitText(subtitle, u * 3.3f, if (on) Color(0xFFFFE9DA) else Graphite.Soft, maxLines = 4, weight = FontWeight.SemiBold, align = TextAlign.Center)
    }
}

/** A choice shown as a picture with its name on a strip beneath; the chosen one is framed. */
@Composable
internal fun PictureChoice(
    name: String, on: Boolean, u: Dp, modifier: Modifier, shape: Float = 1.4f, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit,
) {
    val corner = RoundedCornerShape(u * 1.4f)
    Column(
        modifier
            .clip(corner)
            .background(Graphite.Inset)
            .border(u * 0.7f, if (on) Color(0xFFFF6600) else Color.Transparent, corner)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = on },
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(shape), contentAlignment = Alignment.Center, content = picture)
        Box(
            Modifier.fillMaxWidth().height(u * 7.4f).background(if (on) Chosen else Graphite.Track).padding(horizontal = u * 1.8f),
            contentAlignment = Alignment.CenterStart,
        ) { FitText(name, u * 4.2f, if (on) Color.White else Graphite.Text, maxLines = 1, heading = true) }
    }
}
