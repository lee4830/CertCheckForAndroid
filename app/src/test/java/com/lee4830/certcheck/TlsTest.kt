package com.lee4830.certcheck

import org.junit.Assert.*
import org.junit.Test
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket

class TlsTest {
    private fun fixture(): KeyStore = KeyStore.getInstance("PKCS12").apply {
        requireNotNull(TlsTest::class.java.getResourceAsStream("/expired.p12")).use { load(it, "test-password".toCharArray()) }
    }
    @Test fun retrievesExpiredUntrustedCertificateWithoutApplicationData() {
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keys.init(fixture(), "test-password".toCharArray())
        val context = SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
        val executor = Executors.newSingleThreadExecutor()
        try {
            (context.serverSocketFactory.createServerSocket(0) as SSLServerSocket).use { server ->
                server.soTimeout = 10000
                val request = executor.submit<Int> {
                    (server.accept() as SSLSocket).use { socket ->
                        socket.soTimeout = 10000
                        socket.startHandshake()
                        socket.inputStream.read()
                    }
                }
                val result = CertificateInspector().inspect(Endpoint("localhost", server.localPort))
                assertFalse(result.chainTrusted)
                assertTrue(result.hostnameMatches)
                assertNotNull(result.trustIssue)
                assertEquals(Expiry.EXPIRED, expiry(result.notAfter).state)
                assertEquals(1577923200000L, result.notAfter)
                assertEquals(95, result.fingerprint.length)
                assertEquals(-1, request.get(10, TimeUnit.SECONDS))
            }
        } finally { executor.shutdownNow() }
    }
    @Test fun checksCertificateSansRatherThanSubjectOrAnyHostname() {
        val cert = fixture().getCertificate("fixture") as X509Certificate
        assertTrue(hostnameMatches("localhost", cert))
        assertTrue(hostnameMatches("127.0.0.1", cert))
        assertFalse(hostnameMatches("example.com", cert))
        assertFalse(hostnameMatches("127.0.0.2", cert))
    }
}
