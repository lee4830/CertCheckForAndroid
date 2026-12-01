package com.lee4830.certcheck

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class HistoryEntry(val id: String, val endpoint: Endpoint, val checkedAt: Long, val inspection: Inspection?, val error: String?)

class LocalStore(private val prefs: SharedPreferences) {
    private fun array(key: String) = try { JSONArray(prefs.getString(key, "[]")) } catch (_: Exception) { JSONArray() }
    fun favorites(): List<Endpoint> = array("favorites").let { a ->
        (0 until a.length()).mapNotNull { index -> runCatching { a.getJSONObject(index).endpoint() }.getOrNull() }
    }
    fun isFavorite(endpoint: Endpoint) = endpoint in favorites()
    fun addFavorite(endpoint: Endpoint) {
        if (!isFavorite(endpoint)) saveFavorites(favorites() + endpoint)
    }
    fun removeFavorite(endpoint: Endpoint) = saveFavorites(favorites().filterNot { it == endpoint })
    private fun saveFavorites(items: List<Endpoint>) {
        prefs.edit().putString("favorites", JSONArray().apply { items.forEach { put(it.json()) } }.toString()).apply()
    }
    fun history(): List<HistoryEntry> = array("history").let { a ->
        (0 until a.length()).mapNotNull { index -> runCatching {
            val j = a.getJSONObject(index)
            val r = j.optJSONObject("inspection")
            HistoryEntry(j.getString("id"), j.endpoint(), j.getLong("checkedAt"), r?.let {
                Inspection(it.getLong("notBefore"), it.getLong("notAfter"), it.getString("subject"),
                    it.getString("issuer"), it.getString("fingerprint"), it.getString("protocol"),
                    it.getBoolean("chainTrusted"), it.getBoolean("hostnameMatches"), it.nullableString("trustIssue"))
            }, j.nullableString("error"))
        }.getOrNull() }
    }
    fun addHistory(entry: HistoryEntry) = saveHistory((listOf(entry) + history()).take(200))
    fun deleteHistory(id: String) = saveHistory(history().filterNot { it.id == id })
    fun clearHistory() = saveHistory(emptyList())
    private fun saveHistory(entries: List<HistoryEntry>) {
        val data = JSONArray()
        entries.forEach { e ->
            data.put(e.endpoint.json().put("id", e.id).put("checkedAt", e.checkedAt).put("error", e.error)
                .apply { e.inspection?.let { r ->
                    put("inspection", JSONObject().put("notBefore", r.notBefore).put("notAfter", r.notAfter)
                        .put("subject", r.subject).put("issuer", r.issuer).put("fingerprint", r.fingerprint)
                        .put("protocol", r.protocol).put("chainTrusted", r.chainTrusted)
                        .put("hostnameMatches", r.hostnameMatches).put("trustIssue", r.trustIssue))
                } })
        }
        prefs.edit().putString("history", data.toString()).apply()
    }
    private fun Endpoint.json() = JSONObject().put("host", host).put("port", port)
    private fun JSONObject.endpoint() = Endpoint(getString("host"), getInt("port"))
    private fun JSONObject.nullableString(key: String) = if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
}
