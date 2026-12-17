package com.tecnopc.wifi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colores de la app: fondo oscuro suave, letras claras y naranja para el medidor. */
val TBg = Color(0xFF111418)
val TCard = Color(0xFF1B2028)
val TTrack = Color(0xFF2A303A)
val TOrange = Color(0xFFE8962E)
val TText = Color(0xFFE8EAED)
val TSoft = Color(0xFFA9B1BE)
val TDanger = Color(0xFFFF8A80)
val TGood = Color(0xFF7BD88F)

val AppDark = darkColorScheme(
    primary = TOrange,
    onPrimary = Color(0xFF1A1000),
    background = TBg,
    onBackground = TText,
    surface = TCard,
    onSurface = TText,
    surfaceVariant = TCard,
    onSurfaceVariant = TSoft,
    outline = Color(0xFF4A5160),
)

@Composable
fun ResultCard(title: String, value: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TCard),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, color = TSoft, fontSize = 16.sp)
            Text(value, color = TText, fontSize = 18.sp)
        }
    }
}
