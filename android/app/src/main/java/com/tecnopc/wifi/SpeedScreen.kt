package com.tecnopc.wifi

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private enum class Phase { Idle, Ping, Down, Up, Done }

/** Escala del medidor, parecida a la de Speedtest: no es lineal. */
private val ticks = listOf(0, 5, 10, 20, 30, 50, 75, 100, 250, 500, 1000)

private fun fractionFor(v: Double): Float {
    if (v <= 0.0) return 0f
    for (i in 0 until ticks.size - 1) {
        val a = ticks[i]
        val b = ticks[i + 1]
        if (v <= b) return ((i + (v - a) / (b - a)) / (ticks.size - 1)).toFloat()
    }
    return 1f
}

private fun fmt(v: Double): String =
    if (v >= 100) String.format(Locale.US, "%.0f", v) else String.format(Locale.US, "%.1f", v)

@Composable
fun Gauge(value: Double, caption: String) {
    val frac by animateFloatAsState(fractionFor(value), tween(350), label = "gauge")
    val side = minOf(LocalConfiguration.current.screenWidthDp - 32f, LocalConfiguration.current.screenHeightDp * 0.25f, 300f)
    val k = side / 300f
    Box(Modifier.size(side.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = (26 * k).dp.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(TTrack, 135f, 270f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
            if (frac > 0f) {
                drawArc(TOrange, 135f, 270f * frac, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
            }
            val ang = Math.toRadians((135f + 270f * frac).toDouble())
            val len = size.minDimension / 2 - stroke - (14 * k).dp.toPx()
            val end = Offset(center.x + (len * cos(ang)).toFloat(), center.y + (len * sin(ang)).toFloat())
            drawLine(TText, center, end, strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(TText, 10.dp.toPx(), center)
            drawCircle(TCard, 4.dp.toPx(), center)
        }
        // Números de la escala, dentro del arco
        for (i in ticks.indices) {
            val a = Math.toRadians(135.0 + 270.0 * i / (ticks.size - 1))
            Text(
                ticks[i].toString(),
                color = TSoft,
                fontSize = 10.sp,
                modifier = Modifier.offset(x = (108.0 * k * cos(a)).dp, y = (108.0 * k * sin(a)).dp),
            )
        }
        Column(Modifier.offset(y = (68 * k).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(fmt(value), color = TText, fontSize = (48 * k).sp, fontWeight = FontWeight.Light)
            Text(caption, color = TSoft, fontSize = 12.sp)
        }
    }
}

@Composable
private fun RowScope.StatTile(title: String, value: String, unit: String, active: Boolean) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TCard),
        shape = RoundedCornerShape(16.dp),
        border = if (active) BorderStroke(2.dp, TOrange) else null,
        modifier = Modifier.weight(1f),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth()) {
            Text(title, color = TSoft, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, color = TText, fontSize = 24.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.width(4.dp))
                Text(unit, color = TSoft, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun InfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = TOrange, modifier = Modifier.size(30.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = TText, fontSize = 17.sp)
            Text(subtitle, color = TSoft, fontSize = 14.sp)
        }
    }
}

@Composable
fun SpeedTab() {
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(Phase.Idle) }
    var status by remember { mutableStateOf("Toca el botón para medir tu Internet") }
    var live by remember { mutableStateOf(0.0) }
    var ping by remember { mutableStateOf<Long?>(null) }
    var jitter by remember { mutableStateOf<Long?>(null) }
    var down by remember { mutableStateOf<Double?>(null) }
    var up by remember { mutableStateOf<Double?>(null) }
    var meta by remember { mutableStateOf<NetMeta?>(null) }
    val running = phase == Phase.Ping || phase == Phase.Down || phase == Phase.Up

    LaunchedEffect(Unit) { meta = withContext(Dispatchers.IO) { SpeedTest.meta() } }

    val gaugeValue = when (phase) {
        Phase.Down, Phase.Up -> live
        Phase.Done -> down ?: 0.0
        else -> 0.0
    }
    val caption = when (phase) {
        Phase.Down -> "Descargando"
        Phase.Up -> "Subiendo"
        Phase.Ping -> "Midiendo ping"
        Phase.Done -> "Mbps · descarga"
        else -> "Mbps"
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Gauge(gaugeValue, caption)

        Button(
            enabled = !running,
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().height(46.dp),
            onClick = {
                scope.launch {
                    ping = null; jitter = null; down = null; up = null; live = 0.0
                    try {
                        phase = Phase.Ping
                        status = "Midiendo ping y fluctuación..."
                        val (p, j) = withContext(Dispatchers.IO) { SpeedTest.pingJitter() }
                        if (p < 0) throw IllegalStateException("sin Internet")
                        ping = p
                        jitter = j

                        phase = Phase.Down
                        status = "Midiendo descarga..."
                        down = withContext(Dispatchers.IO) { SpeedTest.download(8) { live = it } }

                        phase = Phase.Up
                        live = 0.0
                        status = "Midiendo subida..."
                        up = withContext(Dispatchers.IO) { SpeedTest.upload(6) { live = it } }

                        phase = Phase.Done
                        status = "Medición terminada"
                        if (meta == null) meta = withContext(Dispatchers.IO) { SpeedTest.meta() }
                    } catch (e: Exception) {
                        phase = Phase.Idle
                        status = "Error: revisa tu conexión a Internet"
                    }
                }
            },
        ) { Text(if (running) "MIDIENDO..." else if (phase == Phase.Done) "REPETIR PRUEBA" else "INICIAR PRUEBA", fontWeight = FontWeight.Bold) }

        Text(status, color = TSoft, fontSize = 14.sp)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("PING", ping?.toString() ?: "—", "ms", phase == Phase.Ping)
            StatTile("DESCARGAR", down?.let { fmt(it) } ?: if (phase == Phase.Down) fmt(live) else "—", "Mbps", phase == Phase.Down)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("FLUCTUACIÓN", jitter?.toString() ?: "—", "ms", false)
            StatTile("SUBIR", up?.let { fmt(it) } ?: if (phase == Phase.Up) fmt(live) else "—", "Mbps", phase == Phase.Up)
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = TCard),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                val m = meta
                InfoRow(
                    TIcons.Wifi,
                    m?.isp?.let { providerDisplayName(it) } ?: "Proveedor no identificado",
                    m?.ip?.ifBlank { null } ?: "Buscando datos...",
                )
                InfoRow(
                    TIcons.Globe,
                    "Servidor Cloudflare" + (m?.colo?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""),
                    listOfNotNull(m?.city?.takeIf { it.isNotBlank() }, m?.country?.takeIf { it.isNotBlank() })
                        .joinToString(", ").ifBlank { "—" },
                )
            }
        }
    }
}

