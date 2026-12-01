package com.lee4830.certcheck

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

data class Inspection(
    val notBefore: Long, val notAfter: Long, val subject: String, val issuer: String,
    val fingerprint: String, val protocol: String, val chainTrusted: Boolean,
    val hostnameMatches: Boolean, val trustIssue: String?,
    val certificateDetails: String = "", val cipherSuite: String = ""
)

/** TLS metadata inspection only. Never sends HTTP, credentials, or application data. */
class CertificateInspector {
    @Volatile private var socket: Socket? = null
    @Volatile private var cancelled = false
    fun cancel() { cancelled = true; try { socket?.close() } catch (_: Exception) {} }

    fun inspect(endpoint: Endpoint): Inspection {
        check(!cancelled) { "조회가 취소되었습니다." }
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        val platform = factory.trustManagers.filterIsInstance<X509TrustManager>().first()
        var trustIssue: String? = null
        var checked = false
        val observer = object : X509TrustManager {
            override fun getAcceptedIssuers(): Array<X509Certificate> = platform.acceptedIssuers
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
                throw CertificateException("Client authentication is not supported")
            }
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                checked = true
                try { platform.checkServerTrusted(chain, authType) }
                catch (e: CertificateException) { trustIssue = e.message ?: "인증서 신뢰 검증 실패" }
            }
        }
        val context = SSLContext.getInstance("TLS")
        context.init(null, arrayOf(observer), null)
        Socket().use { tcp ->
            socket = tcp
            check(!cancelled) { "조회가 취소되었습니다." }
            tcp.connect(InetSocketAddress(endpoint.host, endpoint.port), 8000)
            tcp.soTimeout = 8000
            (context.socketFactory.createSocket(tcp, endpoint.host, endpoint.port, true) as SSLSocket).use { tls ->
                socket = tls
                check(!cancelled) { "조회가 취소되었습니다." }
                tls.soTimeout = 8000
                tls.startHandshake()
                val cert = tls.session.peerCertificates.first() as X509Certificate
                return Inspection(cert.notBefore.time, cert.notAfter.time,
                    cert.subjectX500Principal.name, cert.issuerX500Principal.name,
                    MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString(":") { "%02X".format(it) },
                    tls.session.protocol, checked && trustIssue == null, hostnameMatches(endpoint.host, cert), trustIssue,
                    describeCertificates(tls.session.peerCertificates.filterIsInstance<X509Certificate>()), tls.session.cipherSuite)
            }
        }
    }
}

fun hostnameMatches(host: String, cert: X509Certificate): Boolean {
    val isIp = host.contains(':') || host.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+"))
    val names = try { cert.subjectAlternativeNames ?: return false } catch (_: Exception) { return false }
    return names.any { name ->
        if (name.size < 2) false
        else if (isIp && name[0] == 7) {
            try { InetAddress.getByName(host).address.contentEquals(InetAddress.getByName(name[1].toString()).address) }
            catch (_: Exception) { false }
        } else !isIp && name[0] == 2 && matchesDns(host, name[1].toString())
    }
}
