package com.zyvex.vycode

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

// Nama sama dengan Material, jadi seluruh layar otomatis memakai gaya iOS ini
@Composable
internal fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    containerColor: Color = Panel
) = Dialog(onDismissRequest) {
    val pop = remember { Animatable(1.12f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = .75f, stiffness = 500f)) }
    val line = Muted.copy(alpha = .3f)
    BlurBehind()
    Column(Modifier.widthIn(max = 320.dp).fillMaxWidth().graphicsLayer { scaleX = pop.value; scaleY = pop.value }
        .clip(RoundedCornerShape(16.dp)).background(if (Options.glass) Solid else containerColor).glassEdge(RoundedCornerShape(16.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f, false).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            title?.invoke()
            if (text != null) Box(Modifier.padding(top = 10.dp)) { text() }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(line))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            if (dismissButton != null) {
                Box(Modifier.weight(1f), Alignment.Center) { dismissButton() }
                Box(Modifier.width(1.dp).fillMaxHeight().background(line))
            }
            Box(Modifier.weight(1f), Alignment.Center) { confirmButton() }
        }
    }
}

@Composable
internal fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = TextStyle(color = Fg),
    placeholder: (@Composable () -> Unit)? = null,
    prefix: (@Composable () -> Unit)? = null,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else 8,
    minLines: Int = 1,
    visualTransformation: VisualTransformation = VisualTransformation.None
) = BasicTextField(value, onValueChange, modifier.fillMaxWidth(), singleLine = singleLine, maxLines = maxLines, minLines = minLines,
    textStyle = textStyle.copy(fontSize = 15.sp), cursorBrush = SolidColor(Orange), visualTransformation = visualTransformation,
    decorationBox = { field ->
        Row(Modifier.clip(RoundedCornerShape(11.dp)).background(Muted.copy(alpha = .18f)).padding(14.dp, 11.dp)) {
            prefix?.invoke()
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) placeholder?.invoke()
                field()
            }
        }
    })
