package com.tecnopc.wifi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val Bg = Color(0xFF14171C)
private val Surface = Color(0xFF1E232B)
private val Accent = Color(0xFF4FC3F7)
private val TextMain = Color(0xFFE8EAED)
private val TextSoft = Color(0xFFB0B7C3)
private val Danger = Color(0xFFFF8A80)

private val Dark = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF00212E),
    background = Bg,
    onBackground = TextMain,
    surface = Surface,
    onSurface = TextMain,
    surfaceVariant = Surface,
    onSurfaceVariant = TextSoft,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = Dark) { App() }
        }
    }
}

@Composable
fun App() {
    var tab by remember { mutableStateOf(0) }
    val titles = listOf("Velocidad", "Dispositivos", "Mi WiFi", "Ajustes")
    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Surface) {
                titles.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(if (tab == i) "●" else "○", color = Accent) },
                        label = { Text(t, fontSize = 12.sp) },
                    )
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(16.dp)) {
            Text("TécnoPC WiFi", fontSize = 26.sp, color = Accent)
            Spacer(Modifier.height(12.dp))
            when (tab) {
                0 -> SpeedTab()
                1 -> DevicesTab()
                2 -> WifiTab()
                else -> SettingsTab()
            }
        }
    }
}

@Composable
fun SpeedTab() {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Listo para medir") }
    var ping by remember { mutableStateOf<Long?>(null) }
    var down by remember { mutableStateOf<Double?>(null) }
    var up by remember { mutableStateOf<Double?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            enabled = !running,
            onClick = {
                scope.launch {
                    running = true
                    ping = null; down = null; up = null
                    try {
                        status = "Midiendo ping..."
                        ping = withContext(Dispatchers.IO) { Net.ping() }
                        status = "Midiendo descarga..."
                        down = withContext(Dispatchers.IO) { Net.download { down = it } }
                        status = "Midiendo subida..."
                        up = withContext(Dispatchers.IO) { Net.upload() }
                        status = "Medición terminada"
                    } catch (e: Exception) {
                        status = "Error: revisa tu conexión a Internet"
                    }
                    running = false
                }
            },
        ) { Text(if (running) "Midiendo..." else "Iniciar prueba de velocidad") }

        Text(status, color = TextSoft)
        ResultCard("Ping", ping?.let { "$it ms" } ?: "—")
        ResultCard("Descarga", down?.let { "%.1f Mbps".format(it) } ?: "—")
        ResultCard("Subida", up?.let { "%.1f Mbps".format(it) } ?: "—")
    }
}

@Composable
fun ResultCard(title: String, value: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Surface), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, color = TextSoft, fontSize = 18.sp)
            Text(value, color = TextMain, fontSize = 22.sp)
        }
    }
}

@Composable
fun DevicesTab() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("tecnopc", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<Device>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var version by remember { mutableStateOf(0) }
    var editing by remember { mutableStateOf<Device?>(null) }
    var text by remember { mutableStateOf("") }

    val blockedOnline = devices.filter { prefs.getBoolean("block_${it.key}", false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            enabled = !scanning,
            onClick = {
                scope.launch {
                    scanning = true
                    devices = Net.scan(ctx)
                    scanning = false
                }
            },
        ) { Text(if (scanning) "Buscando..." else "Buscar dispositivos") }

        Text(
            "Nota: Android no permite cortar a otros dispositivos desde una app. " +
                "\"Bloquear\" los marca y te avisa cuando aparecen. Para bloquearlos de verdad, " +
                "usa el filtro MAC de tu router.",
            color = TextSoft, fontSize = 13.sp,
        )
        if (blockedOnline.isNotEmpty()) {
            Text("⚠ Hay ${blockedOnline.size} dispositivo(s) bloqueado(s) conectado(s)", color = Danger)
        }
        if (devices.isEmpty() && !scanning) {
            Text("Aún no hay resultados.", color = TextSoft)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(devices, key = { it.ip }) { d ->
                @Suppress("UNUSED_VARIABLE") val v = version
                val name = prefs.getString("name_${d.key}", null)
                val blocked = prefs.getBoolean("block_${d.key}", false)
                Card(colors = CardDefaults.cardColors(containerColor = Surface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            name ?: d.label ?: "Dispositivo sin nombre",
                            fontSize = 18.sp,
                            color = if (blocked) Danger else TextMain,
                        )
                        Text("IP: ${d.ip}", color = TextSoft, fontSize = 14.sp)
                        Text("MAC: ${d.mac ?: "no disponible"}", color = TextSoft, fontSize = 14.sp)
                        if (blocked) Text("BLOQUEADO (aviso en la app)", color = Danger, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { editing = d; text = name ?: "" }) { Text("Nombrar") }
                            OutlinedButton(onClick = {
                                prefs.edit().putBoolean("block_${d.key}", !blocked).apply()
                                version++
                            }) { Text(if (blocked) "Desbloquear" else "Bloquear") }
                        }
                    }
                }
            }
        }
    }

    editing?.let { d ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Ponle nombre") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true)
            },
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

@Suppress("DEPRECATION")
@Composable
fun WifiTab() {
    val ctx = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var refresh by remember { mutableStateOf(0) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!granted) {
            Text(
                "Android pide el permiso de ubicación para poder mostrar el nombre del WiFi conectado. " +
                    "La app no guarda tu ubicación.",
                color = TextSoft,
            )
            Button(onClick = { launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION) }) {
                Text("Dar permiso")
            }
        } else {
            @Suppress("UNUSED_VARIABLE") val r = refresh
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val info = wm.connectionInfo
            val ssid = info?.ssid?.trim('"')?.takeIf { it != "<unknown ssid>" } ?: "No conectado"
            ResultCard("WiFi conectado", ssid)
            ResultCard("Señal", "${info?.rssi ?: "—"} dBm")
            ResultCard("Velocidad del enlace", "${info?.linkSpeed ?: "—"} Mbps")
            ResultCard("Tu IP", Net.localIp(ctx) ?: "—")
            OutlinedButton(onClick = { refresh++ }) { Text("Actualizar") }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Redes guardadas y claves: por seguridad Android no deja que las apps lean las claves " +
                "de las redes guardadas. Puedes verlas en los ajustes del teléfono " +
                "(toca la red y elige compartir para ver su clave).",
            color = TextSoft, fontSize = 13.sp,
        )
        Button(onClick = {
            ctx.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Text("Abrir ajustes de WiFi") }
    }
}

@Composable
fun SettingsTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("") }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun install(file: File) {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            msg = "Activa \"Permitir instalar apps desde esta fuente\" y vuelve a tocar Actualizar"
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ResultCard("Versión", BuildConfig.VERSION_NAME)
        Button(
            enabled = !busy,
            onClick = {
                scope.launch {
                    busy = true
                    msg = "Buscando actualizaciones..."
                    val info = withContext(Dispatchers.IO) { Net.checkUpdate() }
                    if (info == null) {
                        msg = "No se pudo comprobar (revisa Internet o el nombre del repositorio)"
                        update = null
                    } else if (Net.isNewer(info.tag, BuildConfig.VERSION_NAME)) {
                        msg = "Hay una versión nueva: ${info.tag}"
                        update = info
                    } else {
                        msg = "Ya tienes la última versión"
                        update = null
                    }
                    busy = false
                }
            },
        ) { Text("Buscar actualización") }

        if (msg.isNotEmpty()) Text(msg, color = TextSoft)

        update?.let { u ->
            if (u.apkUrl != null) {
                Button(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            try {
                                val f = withContext(Dispatchers.IO) {
                                    Net.downloadApk(ctx, u.apkUrl) { p -> msg = "Descargando... $p%" }
                                }
                                msg = "Descarga lista. Android te pedirá confirmar la instalación."
                                install(f)
                            } catch (e: Exception) {
                                msg = "No se pudo descargar la actualización"
                            }
                            busy = false
                        }
                    },
                ) { Text("Actualizar ahora") }
            } else {
                Text("Esa versión no trae APK adjunta.", color = Danger)
            }
        }
        Text("Código abierto · licencia MIT · github.com/${Net.GITHUB_REPO}", color = TextSoft, fontSize = 13.sp)
    }
}
