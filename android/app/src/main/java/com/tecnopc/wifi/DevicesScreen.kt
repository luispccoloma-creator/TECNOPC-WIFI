package com.tecnopc.wifi

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun iconFor(kind: Kind): ImageVector = when (kind) {
    Kind.ROUTER -> TIcons.Router
    Kind.PC -> TIcons.Computer
    Kind.TV -> TIcons.Tv
    Kind.OTHER -> TIcons.Devices
    else -> TIcons.Phone
}

private fun colorFor(kind: Kind): Color = when (kind) {
    Kind.IOS -> Color(0xFF8AB4F8)
    Kind.ANDROID, Kind.SELF -> Color(0xFF7BD88F)
    Kind.PHONE -> Color(0xFFE8962E)
    Kind.PC -> Color(0xFFB39DDB)
    Kind.TV -> Color(0xFFF48FB1)
    Kind.ROUTER -> Color(0xFF4FC3F7)
    Kind.OTHER -> TSoft
}

@Composable
fun DevicesTab() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("tecnopc", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<FoundDevice>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var scanned by remember { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<FoundDevice?>(null) }
    var text by remember { mutableStateOf("") }

    @Suppress("UNUSED_VARIABLE") val v = version
    fun savedName(d: FoundDevice): String? =
        prefs.getString("name_${d.key}", null) ?: prefs.getString("name_${d.ip}", null)

    fun isBlocked(d: FoundDevice): Boolean =
        prefs.getBoolean("block_${d.key}", false) || prefs.getBoolean("block_${d.ip}", false)

    val blockedOnline = devices.filter { isBlocked(it) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            enabled = !scanning,
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    scanning = true
                    progress = 0
                    devices = withContext(Dispatchers.IO) { Discovery.scan(ctx) { progress = it } }
                    scanned = true
                    scanning = false
                }
            },
        ) { Text(if (scanning) "Buscando... ${progress * 100 / 254}%" else "Buscar dispositivos", fontWeight = FontWeight.Bold) }

        if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (devices.isNotEmpty()) {
            Text("${devices.size} dispositivos conectados a tu red", color = TText, fontSize = 16.sp)
        }
        if (blockedOnline.isNotEmpty()) {
            Text("⚠ Hay ${blockedOnline.size} dispositivo(s) bloqueado(s) conectado(s)", color = TDanger)
        }
        if (devices.isEmpty() && !scanning) {
            Text(if (scanned) "No se encontraron dispositivos." else "Aún no hay resultados.", color = TSoft)
        }

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(devices, key = { it.ip }) { d ->
                @Suppress("UNUSED_VARIABLE") val vv = version
                val name = savedName(d)
                val blocked = isBlocked(d)
                val primary = name ?: d.detail ?: d.title
                Card(
                    colors = CardDefaults.cardColors(containerColor = TCard),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(46.dp).background(colorFor(d.kind).copy(alpha = 0.18f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(iconFor(d.kind), null, tint = colorFor(d.kind), modifier = Modifier.size(26.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(primary, fontSize = 17.sp, color = if (blocked) TDanger else TText, fontWeight = FontWeight.Medium)
                                if (primary != d.title) Text(d.title, color = colorFor(d.kind), fontSize = 13.sp)
                                Text("IP: ${d.ip}", color = TSoft, fontSize = 13.sp)
                                if (d.mac != null) Text("MAC: ${d.mac}", color = TSoft, fontSize = 13.sp)
                            }
                        }
                        if (blocked) Text("BLOQUEADO (aviso en la app)", color = TDanger, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { editing = d; text = name ?: "" }) { Text("Nombrar") }
                            OutlinedButton(onClick = {
                                prefs.edit().putBoolean("block_${d.key}", !blocked).putBoolean("block_${d.ip}", false).apply()
                                version++
                            }) { Text(if (blocked) "Desbloquear" else "Bloquear") }
                        }
                    }
                }
            }
            item {
                Column {
                Text(
                    "El modelo exacto de otros celulares no está disponible en Android. La app lo deduce por el " +
                        "nombre que cada equipo anuncia en la red y otras pistas; si un celular usa un nombre " +
                        "genérico, aparece como «Celular (Android o iOS)». Tú puedes ponerle el nombre con «Nombrar».",
                    color = TSoft, fontSize = 12.sp,
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    "Nota: Android no permite cortar a otros dispositivos desde una app. «Bloquear» los marca y " +
                        "te avisa cuando aparecen. Para bloquearlos de verdad, usa el filtro MAC de tu router.",
                    color = TSoft, fontSize = 12.sp,
                )
                }
            }
        }
    }

    editing?.let { d ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Ponle nombre") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    prefs.edit().putString("name_${d.key}", text.trim()).apply()
                    version++
                    editing = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancelar") } },
        )
    }
}
