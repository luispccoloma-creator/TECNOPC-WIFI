package com.tecnopc.wifi

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = TecnoDark) {
                Surface(Modifier.fillMaxSize()) { App(this) }
            }
        }
    }
}

@Composable
fun App(ctx: Context) {
    var tab by remember { mutableIntStateOf(0) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Text("⚡") }, label = { Text("Velocidad") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Text("📡") }, label = { Text("Dispositivos") }
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Text("🔐") }, label = { Text("Mi WiFi") }
                )
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> SpeedScreen()
                1 -> DevicesScreen(ctx)
                else -> WifiScreen(ctx)
            }
        }
    }
}

@Composable
fun Metric(label: String, value: String) {
    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 28.sp)
        Text(label)
    }
}

@Composable
fun SpeedScreen() {
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Listo para medir") }
    var ping by remember { mutableStateOf<Long?>(null) }
    var down by remember { mutableStateOf<Double?>(null) }
    var up by remember { mutableStateOf<Double?>(null) }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("TécnoPC WiFi", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))
        Text(down?.let { "%.1f".format(it) } ?: "--", fontSize = 64.sp)
        Text("Mbps de descarga")
        Spacer(Modifier.height(16.dp))
        Row {
            Metric("Subida (Mbps)", up?.let { "%.1f".format(it) } ?: "--")
            Metric("Ping (ms)", ping?.toString() ?: "--")
        }
        Spacer(Modifier.height(8.dp))
        Text(status)
        Spacer(Modifier.height(24.dp))
        Button(
            enabled = !running,
            onClick = {
                running = true
                ping = null; down = null; up = null
                thread {
                    try {
                        status = "Midiendo ping..."
                        ping = SpeedTest.ping().takeIf { it >= 0 }
                        status = "Midiendo descarga..."
                        down = SpeedTest.download { down = it }
                        status = "Midiendo subida..."
                        up = SpeedTest.upload { up = it }
                        status = "Listo"
                    } catch (e: Exception) {
                        status = "Error: revisa tu conexión"
                    } finally {
                        running = false
                    }
                }
            }
        ) { Text(if (running) "Midiendo..." else "Iniciar prueba") }
    }
}

@Composable
fun DevicesScreen(ctx: Context) {
    val store = remember { DeviceStore(ctx) }
    var devices by remember { mutableStateOf(listOf<Device>()) }
    var scanning by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var info by remember { mutableStateOf<NetInfo?>(null) }
    var editing by remember { mutableStateOf<Device?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Dispositivos en tu red", style = MaterialTheme.typography.headlineSmall)
        info?.let { Text("Tu IP: ${it.localIp}  •  Router: ${it.gateway ?: "?"}") }
        Spacer(Modifier.height(8.dp))
        Button(
            enabled = !scanning,
            onClick = {
                val ni = NetworkScanner.netInfo(ctx)
                info = ni
                if (ni == null) {
                    message = "Conéctate a una red WiFi primero"
                } else {
                    message = ""
                    scanning = true
                    progress = 0f
                    thread {
                        try {
                            devices = NetworkScanner.scan(ni) { progress = it / 254f }
                        } finally {
                            scanning = false
                        }
                    }
                }
            }
        ) { Text(if (scanning) "Escaneando..." else "Escanear red") }
        if (scanning) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        if (message.isNotEmpty()) Text(message)
        Spacer(Modifier.height(8.dp))

        LazyColumn {
            items(devices, key = { it.ip }) { d ->
                val saved = remember(refresh, d) { store.get(d.key) }
                val estado = when {
                    d.ip == info?.localIp -> "📱 Este teléfono"
                    saved == null -> "⚠ Nuevo / desconocido"
                    saved.blocked -> "⛔ Bloqueado"
                    else -> "✓ Conocido"
                }
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { editing = d }) {
                    Column(Modifier.padding(12.dp)) {
                        Text(saved?.name?.ifBlank { null } ?: "Dispositivo sin nombre", fontSize = 18.sp)
                        Text("${d.ip}  •  ${d.mac ?: "MAC no disponible"}")
                        Text(estado)
                    }
                }
            }
        }
    }

    editing?.let { d ->
        var name by remember(d) { mutableStateOf(store.get(d.key)?.name ?: "") }
        var blocked by remember(d) { mutableStateOf(store.get(d.key)?.blocked ?: false) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(d.ip) },
            text = {
                Column {
                    Text("MAC: ${d.mac ?: "no disponible (Android 10+ la oculta)"}")
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("Nombre (ej. TV sala)") }, singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = blocked, onCheckedChange = { blocked = it })
                        Spacer(Modifier.width(8.dp))
                        Text("Marcar como bloqueado")
                    }
                    if (blocked) {
                        Text(
                            "Para bloquearlo de verdad, agrega su MAC al filtro de tu router.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row {
                            TextButton(onClick = {
                                d.mac?.let {
                                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("MAC", it))
                                }
                            }) { Text("Copiar MAC") }
                            TextButton(onClick = {
                                info?.gateway?.let {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("http://$it"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }) { Text("Abrir router") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    store.put(d.key, Saved(name.trim(), blocked))
                    refresh++
                    editing = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancelar") } }
        )
    }
}
