package com.tecnopc.wifi

import android.content.Context
import org.json.JSONObject

data class Saved(val name: String, val blocked: Boolean)

/** Guarda en el teléfono el nombre y el estado de cada dispositivo. */
class DeviceStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("devices", Context.MODE_PRIVATE)

    fun get(key: String): Saved? {
        val raw = sp.getString(key, null) ?: return null
        val o = JSONObject(raw)
        return Saved(o.optString("name"), o.optBoolean("blocked"))
    }

    fun put(key: String, v: Saved) {
        val json = JSONObject().put("name", v.name).put("blocked", v.blocked).toString()
        sp.edit().putString(key, json).apply()
    }
}
