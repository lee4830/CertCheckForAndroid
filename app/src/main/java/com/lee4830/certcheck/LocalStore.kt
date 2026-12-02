package com.lee4830.certcheck

import android.content.SharedPreferences
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class HistoryEntry(val id: String, val endpoint: Endpoint, val checkedAt: Long, val inspection: Inspection?, val error: String?)
data class Favorite(val endpoint: Endpoint, val nickname: String = "", val alertsEnabled: Boolean = false,
    val inspection: Inspection? = null, val checkedAt: Long = 0, val sentStages: Set<Int> = emptySet()) {
    val title get() = nickname.ifEmpty { endpoint.host }
}

class LocalStore(private val prefs: SharedPreferences, private val onCertificateChanged: (Endpoint) -> Unit = {}) {
    companion object {
        private val lock = Any()
        fun open(context: Context): LocalStore {
            val app = context.applicationContext
            return LocalStore(app.getSharedPreferences("certcheck", Context.MODE_PRIVATE)) { endpoint ->
                AlertNotifications.cancel(app, endpoint)
            }
        }
    }
    init {
        synchronized(lock) {
            val raw = array("favorites")
            val legacy = (0 until raw.length()).mapNotNull { index ->
                runCatching { raw.getJSONObject(index).takeUnless { it.has("nickname") }?.endpoint() }.getOrNull()
            }.toSet()
            if (legacy.isNotEmpty()) {
                val oldHistory = history()
                saveFavorites(favoriteItems().map { favorite ->
                    if (favorite.endpoint !in legacy) favorite else {
                        val latest = oldHistory.firstOrNull { it.endpoint == favorite.endpoint && it.inspection != null }
                        favorite.copy(inspection = latest?.inspection, checkedAt = latest?.checkedAt ?: 0)
                    }
                })
            }
            if (!prefs.getBoolean("favoriteOrderNewestFirst", false)) {
                saveFavorites(favoriteItems().reversed(), markNewestFirst = true)
            }
        }
    }
    private fun array(key: String) = try { JSONArray(prefs.getString(key, "[]")) } catch (_: Exception) { JSONArray() }
    fun favoriteItems(): List<Favorite> = synchronized(lock) { array("favorites").let { a ->
        (0 until a.length()).mapNotNull { index -> runCatching {
            val j = a.getJSONObject(index)
            val stages = j.optJSONArray("sentStages") ?: JSONArray()
            Favorite(j.endpoint(), j.optString("nickname", ""), j.optBoolean("alertsEnabled", false),
                j.optJSONObject("inspection")?.inspection(), j.optLong("checkedAt", 0),
                (0 until stages.length()).map { stages.getInt(it) }.toSet())
        }.getOrNull() }
    } }
    fun favorites(): List<Endpoint> = favoriteItems().map { it.endpoint }
    fun isFavorite(endpoint: Endpoint) = endpoint in favorites()
    fun notificationsEnabled() = prefs.getBoolean("notificationsEnabled", false)
    fun setNotificationsEnabled(enabled: Boolean) = synchronized(lock) { prefs.edit().putBoolean("notificationsEnabled", enabled).apply() }
    fun addFavorite(endpoint: Endpoint) = synchronized(lock) {
        if (!isFavorite(endpoint)) {
            val latest = history().firstOrNull { it.endpoint == endpoint && it.inspection != null }
            saveFavorites(listOf(Favorite(endpoint, inspection = latest?.inspection, checkedAt = latest?.checkedAt ?: 0)) + favoriteItems())
        }
    }
    fun removeFavorite(endpoint: Endpoint) = synchronized(lock) { saveFavorites(favoriteItems().filterNot { it.endpoint == endpoint }) }
    fun setNickname(endpoint: Endpoint, nickname: String) = changeFavorite(endpoint) { it.copy(nickname = nickname.trim().take(80)) }
    fun setFavoriteAlerts(endpoint: Endpoint, enabled: Boolean) = changeFavorite(endpoint) { it.copy(alertsEnabled = enabled) }
    fun updateFavoriteCertificate(endpoint: Endpoint, result: Inspection, checkedAt: Long) = changeFavorite(endpoint) {
        if (checkedAt < it.checkedAt) it else {
            val unchanged = sameCertificate(it.inspection, result)
            // Same lock as delivery: obsolete warnings cannot survive an accepted renewal.
            if (it.inspection != null && !unchanged) onCertificateChanged(endpoint)
            it.copy(inspection = result, checkedAt = checkedAt,
                sentStages = if (unchanged) it.sentStages else emptySet())
        }
    }
    private fun sameCertificate(a: Inspection?, b: Inspection) = a?.fingerprint == b.fingerprint && a.notAfter == b.notAfter
    private fun changeFavorite(endpoint: Endpoint, change: (Favorite) -> Favorite) = synchronized(lock) {
        saveFavorites(favoriteItems().map { if (it.endpoint == endpoint) change(it) else it })
    }
    /** Serializes opt-out/removal and delivery; only record a stage after the OS accepts it. */
    fun deliverAlert(endpoint: Endpoint, result: Inspection, stage: Int, deliver: (Favorite) -> Boolean): Boolean = synchronized(lock) {
        val favorite = favoriteItems().firstOrNull { it.endpoint == endpoint } ?: return@synchronized false
        if (!notificationsEnabled() || !favorite.alertsEnabled || !sameCertificate(favorite.inspection, result) || stage in favorite.sentStages) return@synchronized false
        if (!deliver(favorite)) return@synchronized false
        changeFavorite(endpoint) { it.copy(sentStages = it.sentStages + stage) }
        true
    }
    private fun saveFavorites(items: List<Favorite>, markNewestFirst: Boolean = false) {
        val editor = prefs.edit().putString("favorites", JSONArray().apply { items.forEach { f ->
            put(f.endpoint.json().put("nickname", f.nickname).put("alertsEnabled", f.alertsEnabled)
                .put("checkedAt", f.checkedAt).put("inspection", f.inspection?.json())
                .put("sentStages", JSONArray(f.sentStages.sorted())))
        } }.toString())
        if (markNewestFirst) editor.putBoolean("favoriteOrderNewestFirst", true)
        editor.apply()
    }
    fun history(): List<HistoryEntry> = synchronized(lock) { array("history").let { a ->
        (0 until a.length()).mapNotNull { index -> runCatching {
            val j = a.getJSONObject(index)
            HistoryEntry(j.getString("id"), j.endpoint(), j.getLong("checkedAt"),
                j.optJSONObject("inspection")?.inspection(), j.nullableString("error"))
        }.getOrNull() }
    } }
    fun addHistory(entry: HistoryEntry) = synchronized(lock) {
        saveHistory((listOf(entry) + history()).take(200))
        entry.inspection?.let { updateFavoriteCertificate(entry.endpoint, it, entry.checkedAt) }
    }
    fun deleteHistory(id: String) = synchronized(lock) { saveHistory(history().filterNot { it.id == id }) }
    fun clearHistory() = synchronized(lock) { saveHistory(emptyList()) }
    private fun saveHistory(entries: List<HistoryEntry>) {
        prefs.edit().putString("history", JSONArray().apply { entries.forEach { e ->
            put(e.endpoint.json().put("id", e.id).put("checkedAt", e.checkedAt).put("error", e.error)
                .put("inspection", e.inspection?.json()))
        } }.toString()).apply()
    }
    private fun Inspection.json() = JSONObject().put("notBefore", notBefore).put("notAfter", notAfter)
        .put("subject", subject).put("issuer", issuer).put("fingerprint", fingerprint)
        .put("protocol", protocol).put("chainTrusted", chainTrusted).put("hostnameMatches", hostnameMatches)
        .put("trustIssue", trustIssue).put("certificateDetails", certificateDetails).put("cipherSuite", cipherSuite)
    private fun JSONObject.inspection() = Inspection(getLong("notBefore"), getLong("notAfter"), getString("subject"),
        getString("issuer"), getString("fingerprint"), getString("protocol"), getBoolean("chainTrusted"),
        getBoolean("hostnameMatches"), nullableString("trustIssue"), optString("certificateDetails", ""), optString("cipherSuite", ""))
    private fun Endpoint.json() = JSONObject().put("host", host).put("port", port)
    private fun JSONObject.endpoint() = Endpoint(getString("host"), getInt("port"))
    private fun JSONObject.nullableString(key: String) = if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
}
