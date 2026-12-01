package com.lee4830.certcheck

import java.net.IDN
import java.net.Inet6Address
import java.net.InetAddress
import java.util.Locale

data class Endpoint(val host: String, val port: Int) {
    val label: String get() = if (host.contains(':')) "[$host]:$port" else "$host:$port"
    companion object {
        fun parse(hostInput: String, portInput: String): Endpoint {
            val raw = hostInput.trim().removeSuffix(".").let {
                if (it.startsWith("[") && it.endsWith("]")) it.substring(1, it.length - 1) else it
            }
            require(raw.isNotEmpty()) { "도메인을 입력해 주세요." }
            require(raw.none { it.isWhitespace() || it in "/@?#%\\" }) { "주소 경로 없이 도메인만 입력해 주세요. 예: example.com" }
            val host = if (raw.contains(':')) {
                require(raw.all { it in "0123456789abcdefABCDEF:." } && raw.count { it == ':' } >= 2) { "포트는 별도 입력란에 입력해 주세요." }
                val address = try { InetAddress.getByName(raw) } catch (_: Exception) { null }
                require(address is Inet6Address) { "올바른 IPv6 주소를 입력해 주세요." }
                address.hostAddress!!.lowercase(Locale.ROOT)
            } else {
                val ascii = try { IDN.toASCII(raw, IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT) }
                    catch (_: IllegalArgumentException) { throw IllegalArgumentException("올바른 도메인을 입력해 주세요.") }
                require(ascii.length <= 253 && ascii.split('.').all { it.isNotEmpty() && it.length <= 63 }) { "올바른 도메인을 입력해 주세요." }
                ascii
            }
            val portText = portInput.trim().ifEmpty { "443" }
            val port = portText.takeIf { it.all(Char::isDigit) }?.toIntOrNull()
            require(port != null && port in 1..65535) { "포트는 1~65535 사이의 숫자여야 합니다." }
            return Endpoint(host, port)
        }
    }
}

enum class Expiry { VALID, SOON, EXPIRED }
data class ExpiryStatus(val state: Expiry, val days: Long)
fun expiry(notAfter: Long, now: Long = System.currentTimeMillis()): ExpiryStatus {
    val remaining = notAfter - now
    return ExpiryStatus(when {
        remaining <= 0 -> Expiry.EXPIRED
        remaining <= 30L * 86400000 -> Expiry.SOON
        else -> Expiry.VALID
    }, remaining / 86400000)
}

fun matchesDns(host: String, pattern: String): Boolean {
    val h = host.lowercase(Locale.ROOT).removeSuffix(".")
    val p = pattern.lowercase(Locale.ROOT).removeSuffix(".")
    if (!p.contains('*')) return h == p
    if (!p.startsWith("*.") || p.drop(2).contains('*') || p.drop(2).count { it == '.' } < 1) return false
    val suffix = p.drop(1)
    return h.endsWith(suffix) && h.removeSuffix(suffix).let { it.isNotEmpty() && !it.contains('.') }
}
