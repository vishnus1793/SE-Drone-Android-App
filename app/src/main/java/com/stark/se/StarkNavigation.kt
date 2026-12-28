package com.stark.se

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun StarkNavigation(selected: Int, onSelect: (Int) -> Unit) {
    val labels = listOf("Home", "Control", "Vision", "Test", "Setup")
    val icons = listOf(R.drawable.nav_home, R.drawable.nav_control, R.drawable.nav_vision, R.drawable.nav_test, R.drawable.nav_setup)
    val shape = RoundedCornerShape(40.dp)
    Box(Modifier.fillMaxWidth().background(Color(0xFF10151E)).navigationBarsPadding().padding(horizontal = 5.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth().height(64.dp).clip(shape).background(Color(0xFF151923)).border(1.dp, Color(0xFF363B47), shape).padding(5.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { i, label ->
                val active = selected == i
                val tint = if (active) Color(0xFFF1F5FC) else Color(0xFFD3D7E0)
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(32.dp)).background(if (active) Color(0xFF23334D) else Color.Transparent).selectable(selected = active, role = Role.Tab, onClick = { onSelect(i) }), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(painterResource(icons[i]), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(5.dp))
                    Text(label, color = tint, fontSize = 11.sp, fontWeight = if (active) FontWeight.Medium else FontWeight.Normal, maxLines = 1)
                }
                if (i < labels.lastIndex) Box(Modifier.padding(horizontal = 2.dp).width(0.5.dp).height(32.dp).background(Color(0xFF343944)))
            }
        }
    }
}
