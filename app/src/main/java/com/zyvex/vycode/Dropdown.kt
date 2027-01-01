package com.zyvex.vycode

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

@Composable
fun Dropdown(name: String, options: List<String>, selected: Int, select: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().background(Panel).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        T(name, m = Modifier.weight(1f))
        Box {
            Row(Modifier.widthIn(min = 130.dp, max = 220.dp).clip(RoundedCornerShape(12.dp)).background(Bg)
                .border(1.dp, if (open) Orange else Muted.copy(alpha = .35f), RoundedCornerShape(12.dp))
                .tap { open = true }.padding(12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                T(options.getOrElse(selected) { "Pilih" }, 13, m = Modifier.weight(1f, false).padding(end = 10.dp))
                T(if (open) "▴" else "▾", 13, Orange)
            }
            DropdownMenu(open, { open = false }, Modifier.widthIn(min = 200.dp).heightIn(max = 360.dp),
                shape = RoundedCornerShape(14.dp), containerColor = Solid, border = BorderStroke(1.dp, Muted.copy(alpha = .35f))) {
                options.forEachIndexed { i, option ->
                    Row(Modifier.fillMaxWidth().tap { open = false; select(i) }.padding(16.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(option, 14, if (i == selected) Orange else Fg, i == selected, Modifier.weight(1f))
                        if (i == selected) T("✓", 14, Orange, m = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }
}
