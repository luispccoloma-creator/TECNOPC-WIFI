package com.tecnopc.wifi

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.lightColorScheme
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

/** Colores de la app: siguen el modo claro u oscuro del teléfono. */
var isDarkTheme by mutableStateOf(true)

val TBg: Color get() = if (isDarkTheme) Color(0xFF111418) else Color(0xFFF5F6F8)
val TCard: Color get() = if (isDarkTheme) Color(0xFF1B2028) else Color(0xFFFFFFFF)
val TTrack: Color get() = if (isDarkTheme) Color(0xFF2A303A) else Color(0xFFDDE1E7)
val TOrange: Color get() = if (isDarkTheme) Color(0xFFE8962E) else Color(0xFFC77710)
val TText: Color get() = if (isDarkTheme) Color(0xFFE8EAED) else Color(0xFF171A1F)
val TSoft: Color get() = if (isDarkTheme) Color(0xFFA9B1BE) else Color(0xFF59616E)
val TDanger: Color get() = if (isDarkTheme) Color(0xFFFF8A80) else Color(0xFFB3261E)
val TGood: Color get() = if (isDarkTheme) Color(0xFF7BD88F) else Color(0xFF1E7D34)

fun appColors() = (if (isDarkTheme) darkColorScheme() else lightColorScheme()).copy(
    primary = TOrange,
    onPrimary = Color(0xFF1A1000),
    background = TBg,
    onBackground = TText,
    surface = TCard,
    onSurface = TText,
    surfaceVariant = TCard,
    onSurfaceVariant = TSoft,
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
