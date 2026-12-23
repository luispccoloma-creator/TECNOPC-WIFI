package com.tecnopc.wifi

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Guarda usuario y clave de cada router, cifrados con una llave que no sale del teléfono. */
private object RouterVault {
    private const val ALIAS = "tecnopc_router"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("routers", Context.MODE_PRIVATE)

    fun save(ctx: Context, id: String, user: String, pass: String): Boolean = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val data = c.doFinal(JSONObject().put("u", user).put("p", pass).toString().toByteArray())
        val value = Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(data, Base64.NO_WRAP)
        prefs(ctx).edit().putString(id, value).apply()
        true
    } catch (e: Exception) {
        false
    }

    fun load(ctx: Context, id: String): Pair<String, String>? = try {
        prefs(ctx).getString(id, null)?.let { value ->
            val (iv, data) = value.split(":").map { Base64.decode(it, Base64.NO_WRAP) }
            val c = Cipher.getInstance("AES/GCM/NoPadding")
                .apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
            val j = JSONObject(String(c.doFinal(data)))
            j.getString("u") to j.getString("p")
        }
    } catch (e: Exception) {
        null
    }

    fun delete(ctx: Context, id: String) = prefs(ctx).edit().remove(id).apply()
}

/** Escribe usuario y clave en el formulario de la página del router. */
private fun fillScript(user: String, pass: String) = """
    (function() {
      var all = Array.prototype.slice.call(document.querySelectorAll('input'));
      var p = all.filter(function(e) { return e.type === 'password'; })[0];
      if (!p) return;
      var u = all.filter(function(e) { return (e.type === 'text' || e.type === 'email') && e.offsetParent !== null; })[0];
      function set(e, v) {
        e.value = v;
        e.dispatchEvent(new Event('input', { bubbles: true }));
        e.dispatchEvent(new Event('change', { bubbles: true }));
      }
      if (u) set(u, ${JSONObject.quote(user)});
      set(p, ${JSONObject.quote(pass)});
    })();
""".trimIndent()

/** Panel del router dentro de la app. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RouterScreen(gateway: String, routerId: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val saved = remember(routerId) { RouterVault.load(ctx, routerId) }
    var user by remember { mutableStateOf(saved?.first ?: "") }
    var pass by remember { mutableStateOf(saved?.second ?: "") }
    var show by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var web by remember { mutableStateOf<WebView?>(null) }

    BackHandler {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else onClose()
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row {
            TextButton(onClick = onClose) { Text("← Volver") }
            TextButton(onClick = { web?.loadUrl("http://$gateway") }) { Text("Recargar") }
            TextButton(onClick = { show = !show }) { Text(if (show) "Ocultar" else "Ver clave") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = user, onValueChange = { user = it }, singleLine = true,
                label = { Text("Usuario") }, modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = pass, onValueChange = { pass = it }, singleLine = true,
                label = { Text("Clave") }, modifier = Modifier.weight(1f),
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            )
        }
        Row {
            Button(onClick = {
                val w = web
                if (w != null && w.url?.let { Uri.parse(it).host } == gateway) {
                    w.evaluateJavascript(fillScript(user, pass), null)
                }
            }) { Text("Rellenar") }
            TextButton(onClick = {
                msg = if (RouterVault.save(ctx, routerId, user, pass)) "Guardado para este router" else "No se pudo guardar"
            }) { Text("Guardar") }
            TextButton(onClick = {
                RouterVault.delete(ctx, routerId)
                user = ""
                pass = ""
                msg = "Borrado"
            }) { Text("Borrar") }
        }
        Text(msg.ifEmpty { "Router: $gateway" }, color = TSoft, fontSize = 12.sp)
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    webViewClient = object : WebViewClient() {
                        // Solo se navega dentro del propio router.
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            request.url.host != gateway
                    }
                    loadUrl("http://$gateway")
                    web = this
                }
            },
            onRelease = { it.destroy() },
        )
    }
}
