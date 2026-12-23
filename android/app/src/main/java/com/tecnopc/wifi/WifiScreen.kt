package com.tecnopc.wifi

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun quality(rssi: Int): String = when {
    rssi >= -50 -> "Excelente"
    rssi >= -60 -> "Muy buena"
    rssi >= -70 -> "Buena"
    rssi >= -80 -> "Regular"
    else -> "Débil"
}

private fun band(mhz: Int): String = when {
    mhz in 2400..2500 -> "2.4 GHz"
    mhz in 4900..5900 -> "5 GHz"
    mhz >= 5925 -> "6 GHz"
    else -> "—"
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = TSoft, fontSize = 15.sp)
        Text(value, color = TText, fontSize = 15.sp)
    }
}

@Suppress("DEPRECATION")
@Composable
fun WifiTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var refresh by remember { mutableIntStateOf(0) }

    var creds by remember { mutableStateOf<WifiCreds?>(null) }
    var showPass by remember { mutableStateOf(false) }
    var qrMsg by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    var showSteps by remember { mutableStateOf(false) }
    var showRouter by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                qrMsg = "Leyendo la imagen..."
                val r = withContext(Dispatchers.Default) { WifiQr.readFromImage(ctx, uri) }
                if (r != null) {
                    creds = r
                    showPass = false
                    copied = false
                    qrMsg = ""
                } else {
                    qrMsg = "No encontré un código QR de WiFi en esa imagen. Toma la captura con el QR bien visible y completo."
                }
            }
        }
    }

    val gateway = NetworkScanner.netInfo(ctx)?.gateway
    if (showRouter && gateway != null) {
        @Suppress("DEPRECATION")
        val network = (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
            .connectionInfo?.ssid?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
        RouterScreen(gateway, "${network.orEmpty()}@$gateway") { showRouter = false }
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // ---------- Red conectada ----------
        Card(
            colors = CardDefaults.cardColors(containerColor = TCard),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp)) {
                @Suppress("UNUSED_VARIABLE") val r = refresh
                val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val info = wm.connectionInfo
                val ssid = info?.ssid?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(TIcons.Wifi, null, tint = TOrange, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Red conectada", color = TSoft, fontSize = 13.sp)
                        Text(
                            ssid ?: if (granted) "No conectado" else "Nombre oculto",
                            color = TText, fontSize = 19.sp, fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (!granted) {
                    Text(
                        "Android pide el permiso de ubicación para poder mostrar el nombre del WiFi. " +
                            "La app no guarda ni usa tu ubicación.",
                        color = TSoft, fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { permLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION) }) {
                        Text("Permitir ver el nombre")
                    }
                } else if (info != null && ssid != null) {
                    Line("Señal", "${info.rssi} dBm · ${quality(info.rssi)}")
                    Line("Velocidad del enlace", "${info.linkSpeed} Mbps")
                    Line("Frecuencia", "${band(info.frequency)} (${info.frequency} MHz)")
                    Line("Tu IP", Net.localIp(ctx) ?: "—")
                    Line("Router", NetworkScanner.netInfo(ctx)?.gateway ?: "—")
                } else {
                    Text(
                        "No estás conectado a una red WiFi, o la ubicación del teléfono está apagada " +
                            "(Android la necesita encendida para mostrar el nombre).",
                        color = TSoft, fontSize = 14.sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = gateway != null, onClick = { showRouter = true }) { Text("Entrar al router") }
                    TextButton(onClick = { refresh++ }) { Text("Actualizar") }
                }
            }
        }

        // ---------- Contraseña ----------
        Card(
            colors = CardDefaults.cardColors(containerColor = TCard),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(TIcons.Lock, null, tint = TOrange, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Contraseña del WiFi", color = TText, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }

                val c = creds
                if (c == null) {
                    TextButton(onClick = { showSteps = !showSteps }) {
                        Text(if (showSteps) "Ocultar los pasos" else "¿Cómo ver la clave?")
                    }
                    if (showSteps) Text(
                        "Android no deja que ninguna app lea las claves guardadas. Aquí se hace en 3 pasos:",
                        color = TSoft, fontSize = 14.sp,
                    )
                    if (showSteps) Text(
                        "1. Toca «Abrir ajustes de WiFi», entra a tu red y elige «Compartir» (confirma con tu huella o PIN).\n" +
                            "2. Toma una captura de pantalla donde se vea el código QR.\n" +
                            "3. Vuelve aquí y toca «Leer clave desde captura».",
                        color = TText, fontSize = 14.sp,
                    )
                } else {
                    Line("Red", c.ssid)
                    Line("Seguridad", c.security)
                    if (c.password != null) {
                        Line("Clave", if (showPass) c.password else "•".repeat(minOf(c.password.length, 14)))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { showPass = !showPass }) {
                                Text(if (showPass) "Ocultar" else "Mostrar")
                            }
                            OutlinedButton(onClick = {
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Clave WiFi", c.password))
                                copied = true
                            }) { Text(if (copied) "Copiada" else "Copiar") }
                            TextButton(onClick = { creds = null; showPass = false; copied = false }) { Text("Borrar") }
                        }
                    } else {
                        Text("Esta red no tiene clave.", color = TSoft, fontSize = 14.sp)
                    }
                    Text(
                        "La clave solo se muestra aquí; la app no la guarda.",
                        color = TSoft, fontSize = 12.sp,
                    )
                }

                if (qrMsg.isNotEmpty()) Text(qrMsg, color = TDanger, fontSize = 14.sp)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text("Abrir ajustes de WiFi") }
                    Button(modifier = Modifier.fillMaxWidth(), onClick = { picker.launch("image/*") }) { Text("Leer clave desde captura") }
                }
                if (showSteps) Text(
                    "Si tu teléfono no deja tomar captura en esa pantalla, toma una foto del QR con otro celular " +
                        "y elígela aquí. También puedes leer la clave en el router (suele estar en la etiqueta de abajo).",
                    color = TSoft, fontSize = 12.sp,
                )
            }
        }
    }
}
