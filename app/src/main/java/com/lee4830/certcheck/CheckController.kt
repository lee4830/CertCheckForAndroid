package com.lee4830.certcheck

import android.os.Handler
import android.os.Looper
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.Future
import javax.net.ssl.SSLException

/** Retained across rotations; holds no Activity or View while detached. */
class CheckController(private val store: LocalStore) {
    var onChange: (() -> Unit)? = null
    var busy = false; private set
    var result: HistoryEntry? = null; private set
    var selectedTab = 0
    var hostInput = ""
    var portInput = "443"
    private val main = Handler(Looper.getMainLooper())
    private var generation = 0
    private var inspector: CertificateInspector? = null
    private var future: Future<*>? = null
    private var timeout: Runnable? = null

    fun check(endpoint: Endpoint) {
        if (busy) return
        hostInput = endpoint.host
        portInput = endpoint.port.toString()
        busy = true
        result = null
        selectedTab = 0
        val token = ++generation
        val client = CertificateInspector()
        inspector = client
        val deadline = Runnable {
            if (token == generation && busy) {
                client.cancel()
                future?.cancel(true)
                finish(token, endpoint, null, "연결 시간이 초과되었습니다. 도메인·포트와 네트워크를 확인해 주세요.")
            }
        }
        timeout = deadline
        main.postDelayed(deadline, 15000)
        val executor = Executors.newSingleThreadExecutor()
        future = executor.submit {
            try {
                val inspection = client.inspect(endpoint)
                main.post { finish(token, endpoint, inspection, null) }
            } catch (e: Exception) {
                val message = when (e) {
                    is UnknownHostException -> "도메인을 찾을 수 없습니다. 입력한 주소와 네트워크를 확인해 주세요."
                    is SocketTimeoutException -> "연결 시간이 초과되었습니다. 포트와 네트워크를 확인해 주세요."
                    is ConnectException -> "서버에 연결할 수 없습니다. 포트가 열려 있는지 확인해 주세요."
                    is SSLException -> "TLS 연결에 실패했습니다. 해당 포트가 TLS를 지원하는지 확인해 주세요."
                    else -> "조회하지 못했습니다. 도메인·포트와 네트워크를 확인해 주세요."
                }
                main.post { finish(token, endpoint, null, message) }
            }
        }
        executor.shutdown()
        onChange?.invoke()
    }
    private fun finish(token: Int, endpoint: Endpoint, inspection: Inspection?, error: String?) {
        if (token != generation || !busy) return
        timeout?.let(main::removeCallbacks)
        busy = false
        result = HistoryEntry(UUID.randomUUID().toString(), endpoint, System.currentTimeMillis(), inspection, error)
        store.addHistory(result!!)
        onChange?.invoke()
    }
    fun show(entry: HistoryEntry) {
        if (busy) return
        result = entry
        hostInput = entry.endpoint.host
        portInput = entry.endpoint.port.toString()
        selectedTab = 0
        onChange?.invoke()
    }
    fun cancel() {
        if (!busy) return
        // Invalidate queued callbacks before closing the socket: a late failure or
        // success belongs to the cancelled request, never to a subsequent lookup.
        generation++
        timeout?.let(main::removeCallbacks)
        inspector?.cancel()
        future?.cancel(true)
        timeout = null
        inspector = null
        future = null
        busy = false
        result = null
        onChange?.invoke()
    }
    fun dispose() {
        onChange = null
        generation++
        timeout?.let(main::removeCallbacks)
        inspector?.cancel()
        future?.cancel(true)
    }
}
