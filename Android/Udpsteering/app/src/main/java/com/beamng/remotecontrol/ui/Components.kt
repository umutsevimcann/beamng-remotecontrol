package com.beamng.remotecontrol.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.isArabic

/** Camera-free connect: photo of the QR, or paste its link / type the code. */
@Composable
fun ManualCodeDialog(onDismiss: () -> Unit, onConnect: (String) -> Unit, onPickPhoto: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ManualCodeCard(onDismiss, onConnect, onPickPhoto)
    }
}

/** The dialog's content on its own, so that it can be drawn without a second window. */
@Composable
internal fun ManualCodeCard(onDismiss: () -> Unit, onConnect: (String) -> Unit, onPickPhoto: () -> Unit) {
    var text by remember { mutableStateOf("") }
    // From the screen, not from the dialog's own height: the keyboard halves that one.
    val screen = LocalConfiguration.current
    val u = minOf(screen.screenHeightDp / 100f, screen.screenWidthDp / 165f).dp
    CompositionLocalProvider(LocalLayoutDirection provides if (isArabic()) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(
            Modifier
                .width(u * 118)
                .background(Graphite.PanelBottom, RoundedCornerShape(u * 2.2f))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = u * 4, vertical = u * 3),
            verticalArrangement = Arrangement.spacedBy(u * 2),
        ) {
            SectionTitle(stringResource(R.string.manual_title), u)
            BodyText(stringResource(R.string.manual_hint), u, soft = true)
            GameButton(
                stringResource(R.string.photo_button), u, Modifier.fillMaxWidth().height(u * 13), ButtonLook.SECOND, GameIcon.PHOTO,
                onClick = onPickPhoto,
            )
            FitText(stringResource(R.string.manual_or), u * 3.7f, Graphite.Soft, Modifier.fillMaxWidth(), maxLines = 1, align = TextAlign.Center)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(stringResource(R.string.manual_field)) },
                shape = RoundedCornerShape(u * 1.1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Graphite.Orange,
                    unfocusedBorderColor = Graphite.Muted,
                    focusedLabelColor = Graphite.Orange,
                    unfocusedLabelColor = Graphite.Muted,
                    focusedTextColor = Graphite.Text,
                    unfocusedTextColor = Graphite.Text,
                    cursorColor = Graphite.Orange,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.padding(top = u), horizontalArrangement = Arrangement.spacedBy(u * 2)) {
                GameButton(stringResource(R.string.manual_cancel), u, Modifier.weight(1f).height(u * 13), onClick = onDismiss)
                GameButton(stringResource(R.string.manual_connect), u, Modifier.weight(1f).height(u * 13), ButtonLook.MAIN) {
                    if (text.isNotBlank()) onConnect(text.trim())
                }
            }
            Spacer(Modifier.height(u * 0.5f))
        }
    }
}

/** What the steering side becomes: the chosen wheel, a tilted phone, or two arrows. */
@Composable
fun ControlPicture(controlType: Int, wheel: WheelStyle, color: Color, modifier: Modifier) {
    if (controlType == SettingsManager.CONTROL_SLIDER) {
        PartImage(wheel.picture, modifier)
        return
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (controlType == SettingsManager.CONTROL_BUTTONS) {
            for (side in listOf(-1f, 1f)) {
                val arrow = Path().apply {
                    moveTo(w * (0.5f + side * 0.08f), h * 0.24f)
                    lineTo(w * (0.5f + side * 0.42f), h * 0.50f)
                    lineTo(w * (0.5f + side * 0.08f), h * 0.76f)
                    close()
                }
                drawPath(arrow, color)
            }
        } else {
            rotate(-18f) {
                drawRoundRect(
                    color, Offset(w * 0.12f, h * 0.29f), Size(w * 0.76f, h * 0.42f), CornerRadius(w * 0.07f),
                    style = Stroke(w * 0.055f, cap = StrokeCap.Round),
                )
                drawCircle(color, w * 0.03f, Offset(w * 0.79f, h * 0.50f))
            }
        }
    }
}
