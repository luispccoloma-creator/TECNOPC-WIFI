package com.tecnopc.wifi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

@Composable
fun WifiScreen(ctx: Context) {
    fun hasPerm() = ContextCompat.checkSelfPermission(
        ctx, Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(hasPerm()) }
    var tick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    val info = remember(granted, tick) {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        wm.connectionInfo
    }
    val ssid = info?.ssid?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("Mi WiFi", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Red conectada", style = MaterialTheme.typography.labelLarge)
                if (ssid != null) {
                    Text(ssid, fontSize = 24.sp)
                    Text("Señal: ${info.rssi} dBm")
                    Text("Velocidad del enlace: ${info.linkSpeed} Mbps")
                    Text("Frecuencia: ${info.frequency} MHz")
                } else if (!granted) {
                    Text("Android pide permiso de ubicación para mostrar el nombre de la red. La app no usa tu ubicación.")
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION) }) {
                        Text("Permitir ver el nombre")
                    }
                } else {
                    Text("No estás conectado a una red WiFi (o la ubicación del teléfono está apagada).")
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { tick++ }) { Text("Actualizar") }
            }
        }

        Spacer(Modifier.height(16.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Redes guardadas y claves", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Android no deja que las apps lean las claves de WiFi guardadas. " +
                        "Hazlo desde los ajustes: toca la red, elige «Compartir» y confirma con tu " +
                        "huella o PIN. Ahí verás la clave y un código QR."
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    ctx.startActivity(
                        Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }) { Text("Abrir ajustes de WiFi") }
            }
        }
    }
}
