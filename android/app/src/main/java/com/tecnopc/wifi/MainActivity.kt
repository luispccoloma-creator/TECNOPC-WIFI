package com.tecnopc.wifi

import androidx.core.view.WindowCompat
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.isSystemInDarkTheme
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            isDarkTheme = isSystemInDarkTheme()
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !isDarkTheme
                    isAppearanceLightNavigationBars = !isDarkTheme
                }
            }
            // Todo un poco más pequeño para que entre en la pantalla, aunque el teléfono use letra grande.
            val d = LocalDensity.current
            val compact = Density(d.density * 0.88f, minOf(d.fontScale, 1f))
            CompositionLocalProvider(LocalDensity provides compact) {
                MaterialTheme(colorScheme = appColors()) { App() }
            }
        }
    }
}

@Composable
fun App() {
    var started by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }

    // Al abrir la app, avisa si hay una versión nueva en GitHub.
    var newVersion by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val info = withContext(Dispatchers.IO) { Net.checkUpdate() }
        if (info?.apkUrl != null && Net.isNewer(info.tag, BuildConfig.VERSION_NAME)) newVersion = info.tag
    }
    newVersion?.let { v ->
        AlertDialog(
            onDismissRequest = { newVersion = null },
            title = { Text("Nueva versión $v") },
            text = { Text("En Ajustes toca «Buscar actualización» y luego «Actualizar ahora».") },
            confirmButton = {
                TextButton(onClick = { newVersion = null; started = true; tab = 3 }) { Text("Ir a Ajustes") }
            },
            dismissButton = { TextButton(onClick = { newVersion = null }) { Text("Después") } },
        )
    }

    if (!started) {
        WelcomeScreen(onStart = { started = true })
        return
    }

    val items = listOf(
        Triple("Velocidad", TIcons.Speed, 0),
        Triple("Dispositivos", TIcons.Devices, 1),
        Triple("Mi WiFi", TIcons.Wifi, 2),
        Triple("Ajustes", TIcons.Settings, 3),
    )
    Scaffold(
        containerColor = TBg,
        topBar = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(TIcons.Wifi, null, tint = TOrange, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Text("TécnoPC WiFi", color = TText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        },
        bottomBar = {
            NavigationBar(containerColor = TCard) {
                items.forEach { (label, icon, index) ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 12.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = TBg,
                            selectedTextColor = TOrange,
                            indicatorColor = TOrange,
                            unselectedIconColor = TSoft,
                            unselectedTextColor = TSoft,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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

        if (msg.isNotEmpty()) Text(msg, color = TSoft)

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
                Text("Esa versión no trae APK adjunta.", color = TDanger)
            }
        }
        Text("Código abierto · licencia MIT · github.com/${Net.GITHUB_REPO}", color = TSoft, fontSize = 13.sp)
    }
}
