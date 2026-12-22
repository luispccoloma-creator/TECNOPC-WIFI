package com.tecnopc.wifi

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private val WelcomeGold = Color(0xFFC9953D)

fun providerDisplayName(organization: String?): String {
    val raw = organization?.trim().orEmpty()
    if (raw.isBlank()) return "Proveedor no identificado"
    val normalized = raw.lowercase(Locale.ROOT)

    return when {
        "netlife" in normalized || "megadatos" in normalized -> "Netlife"
        "xtrim" in normalized || "setel" in normalized || "tvcable" in normalized ||
            "tv cable" in normalized || "satnet" in normalized -> "Xtrim"
        "puntonet" in normalized || "celerity" in normalized -> "Puntonet / Celerity"
        "corporacion nacional de telecomunicaciones" in normalized ||
            "corporación nacional de telecomunicaciones" in normalized ||
       (normalized == "cnt" || normalized.startsWith("cnt ") || normalized.contains(" cnt ") || normalized.endsWith(" cnt")) -> "CNT"
        "conecel" in normalized || "claro" in normalized -> "Claro"
        "etapa" in normalized -> "ETAPA EP"
        "telconet" in normalized -> "Telconet"
        "fibramax" in normalized -> "Fibramax"
        "starlink" in normalized -> "Starlink"
        "movistar" in normalized -> "Movistar"
        else -> raw
    }
}

private fun providerLocation(meta: NetMeta?): String {
    if (meta == null) return "Conéctate a Internet para identificar tu conexión"
    val city = meta.city.trim()
    val country = when (meta.country.trim().uppercase(Locale.ROOT)) {
        "EC", "ECUADOR" -> "Ecuador"
        else -> meta.country.trim()
    }
    return listOf(city, country).filter { it.isNotBlank() }
        .distinct()
        .joinToString(" · ")
        .ifBlank { "Proveedor detectado desde tu conexión" }
}

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    var meta by remember { mutableStateOf<NetMeta?>(null) }
    var checked by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        meta = withContext(Dispatchers.IO) { SpeedTest.meta() }
        checked = true
    }

    val provider = providerDisplayName(meta?.isp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TBg)
            .padding(horizontal = 24.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(TIcons.Wifi, contentDescription = null, tint = WelcomeGold, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.Start) {
                Text("TécnoPC WiFi", color = TText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("PRUEBA DE INTERNET", color = TSoft, fontSize = 11.sp, letterSpacing = 2.sp)
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("PROVEEDOR DETECTADO", color = TSoft, fontSize = 13.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                if (checked) provider else "Detectando…",
                color = WelcomeGold,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
            Spacer(Modifier.height(26.dp))
            Button(
                onClick = onStart,
                modifier = Modifier.size(minOf(LocalConfiguration.current.screenWidthDp * 0.62f, LocalConfiguration.current.screenHeightDp * 0.3f).dp),
                shape = CircleShape,
                border = BorderStroke(3.dp, WelcomeGold),
                colors = ButtonDefaults.buttonColors(containerColor = TBg, contentColor = WelcomeGold),
            ) {
                Text("COMENZAR", fontSize = 24.sp, fontWeight = FontWeight.Normal, letterSpacing = 1.5.sp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(TIcons.Globe, contentDescription = null, tint = TSoft, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(provider, color = WelcomeGold, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                Text(providerLocation(meta), color = TSoft, fontSize = 14.sp)
            }
        }
    }
}




