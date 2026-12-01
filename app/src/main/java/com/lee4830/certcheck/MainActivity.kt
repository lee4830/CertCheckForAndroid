package com.lee4830.certcheck

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.EditorInfo
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class MainActivity : Activity() {
    companion object { const val DOMAIN_ID = 101; const val PORT_ID = 102 }
    private val ink = Color.rgb(22, 43, 48)
    private val muted = Color.rgb(95, 115, 119)
    private val teal = Color.rgb(8, 127, 112)
    private val bg = Color.rgb(244, 247, 246)
    private val pale = Color.rgb(222, 245, 236)
    private lateinit var store: LocalStore
    private lateinit var controller: CheckController
    private lateinit var root: LinearLayout
    private lateinit var body: LinearLayout
    private var resumed = false
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockRefresh = Runnable { if (resumed) render() }
    private var domain: EditText? = null
    private var port: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = LocalStore(getSharedPreferences("certcheck", MODE_PRIVATE))
        @Suppress("DEPRECATION")
        val retained = lastNonConfigurationInstance as? CheckController
        controller = retained ?: CheckController(store).apply {
            hostInput = savedInstanceState?.getString("host") ?: ""
            portInput = savedInstanceState?.getString("port") ?: "443"
            selectedTab = savedInstanceState?.getInt("tab") ?: 0
        }
        controller.onChange = { render() }
        render()
    }
    override fun onResume() {
        super.onResume()
        resumed = true
        render()
    }
    override fun onPause() {
        resumed = false
        clockHandler.removeCallbacks(clockRefresh)
        super.onPause()
    }
    private fun scheduleClockRefresh() {
        clockHandler.removeCallbacks(clockRefresh)
        if (!resumed) return
        val now = System.currentTimeMillis()
        val results = if (controller.selectedTab == 0) listOfNotNull(controller.result?.inspection)
            else store.history().mapNotNull { it.inspection }
        val next = results.flatMap { r ->
            listOf(r.notBefore - now, r.notAfter - now,
                if (r.notAfter > now) ((r.notAfter - now) % 86400000) + 1 else Long.MAX_VALUE)
        }.filter { it > 0 && it != Long.MAX_VALUE }.minOrNull() ?: return
        // Refresh at the next validity or whole-day boundary, not on every frame.
        clockHandler.postDelayed(clockRefresh, next.coerceAtLeast(50))
    }
    @Deprecated("Platform retention used intentionally")
    override fun onRetainNonConfigurationInstance(): Any = controller
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("host", controller.hostInput)
        outState.putString("port", controller.portInput)
        outState.putInt("tab", controller.selectedTab)
        super.onSaveInstanceState(outState)
    }
    override fun onDestroy() {
        controller.onChange = null
        if (!isChangingConfigurations) controller.dispose()
        super.onDestroy()
    }
    fun showTab(tab: Int) {
        hideKeyboard()
        controller.selectedTab = tab
        render()
    }
    private fun render() {
        domain = null; port = null
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        root.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        setContentView(root)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        body = column().apply { setPadding(dp(24), dp(24), dp(24), dp(24)) }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        when (controller.selectedTab) { 1 -> favorites(); 2 -> history(); else -> checkScreen() }
        navigation()
        root.requestApplyInsets()
        scheduleClockRefresh()
    }
    private fun header(title: String, subtitle: String) {
        val brand = row()
        brand.addView(ImageView(this).apply { setImageResource(R.drawable.ic_shield); contentDescription = "CertCheck 방패 아이콘" }, LinearLayout.LayoutParams(dp(34), dp(34)))
        brand.addView(text("  CERTCHECK", 13, teal, true), LinearLayout.LayoutParams(-2, -2))
        body.addView(brand)
        space(body, 22)
        body.addView(text(title, 29, ink, true))
        space(body, 8)
        body.addView(text(subtitle, 14, muted))
        space(body, 24)
    }
    private fun checkScreen() {
        header("인증서, 언제까지일까요?", "도메인의 TLS 인증서를 간편하게 확인하세요.")
        val form = card()
        form.addView(text("서버 주소", 13, ink, true))
        space(form, 8)
        domain = input("example.com", controller.hostInput, DOMAIN_ID, false) { controller.hostInput = it }
        form.addView(inputRow(domain!!, "주소 지우기"))
        space(form, 16)
        form.addView(text("포트 번호", 13, ink, true))
        space(form, 8)
        port = input("443", controller.portInput, PORT_ID, true) { controller.portInput = it }
        form.addView(inputRow(port!!, "포트 번호 지우기"))
        space(form, 16)
        form.addView(button(if (controller.busy) "인증서 확인 중…" else "조회하기", true) { submit() }.apply { isEnabled = !controller.busy })
        if (controller.busy) {
            space(form, 8)
            form.addView(button("조회 취소", false) {
                controller.cancel()
                Toast.makeText(this, "조회를 취소했습니다.", Toast.LENGTH_SHORT).show()
            })
        }
        space(form, 12)
        form.addView(text("직접 TLS 연결 · 기본 포트 443 · STARTTLS 미지원", 11, muted))
        body.addView(form)
        space(body, 20)
        if (controller.busy) {
            val loading = card()
            loading.addView(ProgressBar(this), LinearLayout.LayoutParams(dp(32), dp(32)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            space(loading, 12)
            loading.addView(text("서버의 인증서를 가져오고 있어요", 15, ink, true).apply { gravity = Gravity.CENTER })
            loading.addView(text("최대 15초 정도 걸릴 수 있습니다.", 12, muted).apply { gravity = Gravity.CENTER })
            body.addView(loading)
        } else controller.result?.let { resultCard(it) } ?: run {
            val guide = card(pale)
            guide.addView(text("✓  만료일을 미리 확인하세요", 17, teal, true))
            space(guide, 10)
            guide.addView(text("만료까지 남은 기간과 인증서 신뢰 상태를 함께 보여드립니다. 자주 확인하는 서버는 즐겨찾기에 저장하세요.", 14, muted))
            body.addView(guide)
            space(body, 20)
            body.addView(text("조회 기록과 즐겨찾기는 이 기기에만 저장됩니다.", 12, muted).apply { gravity = Gravity.CENTER })
        }
    }
    private fun submit() {
        try {
            val endpoint = Endpoint.parse(controller.hostInput, controller.portInput)
            hideKeyboard()
            controller.check(endpoint)
        } catch (e: IllegalArgumentException) {
            val invalidPort = controller.portInput.trim().let { it.isNotEmpty() && (it.toIntOrNull() !in 1..65535 || !it.all(Char::isDigit)) }
            (if (invalidPort) port else domain)?.apply { error = e.message; requestFocus() }
        }
    }
    private fun resultCard(entry: HistoryEntry) {
        val r = entry.inspection
        val panel = card()
        panel.addView(text(entry.endpoint.label, 19, ink, true))
        space(panel, 6)
        panel.addView(text("조회 ${date(entry.checkedAt)}", 11, muted))
        space(panel, 18)
        if (r == null) {
            panel.addView(text("연결을 확인해 주세요", 22, Color.rgb(170, 65, 45), true))
            space(panel, 8)
            panel.addView(text(entry.error ?: "조회 실패", 14, muted))
        } else {
            val status = expiry(r.notAfter)
            val color = when (status.state) { Expiry.EXPIRED -> Color.rgb(175, 55, 45); Expiry.SOON -> Color.rgb(151, 91, 10); else -> teal }
            val label = when (status.state) { Expiry.EXPIRED -> "만료된 인증서"; Expiry.SOON -> "곧 만료됩니다"; else -> "유효기간이 남아 있어요" }
            panel.addView(text(label, 13, color, true))
            space(panel, 4)
            panel.addView(text(when { status.state == Expiry.EXPIRED -> "만료됨"; status.days == 0L -> "24시간 미만"; else -> "${status.days}일 남음" }, 34, color, true))
            space(panel, 12)
            detail(panel, "만료일", date(r.notAfter))
            detail(panel, "시간대", TimeZone.getDefault().id)
            val now = System.currentTimeMillis()
            if (r.notBefore > now) panel.addView(text("아직 유효기간이 시작되지 않았습니다.", 14, Color.rgb(175, 55, 45), true))
            space(panel, 12)
            val trusted = r.chainTrusted && r.hostnameMatches && now >= r.notBefore && now < r.notAfter
            val trust = column().apply { setPadding(dp(14), dp(12), dp(14), dp(12)); background = shape(if (trusted) pale else Color.rgb(255, 240, 222)) }
            trust.addView(text(if (trusted) "✓  조회 시 신뢰 검증 통과" else "!  인증서 확인이 필요합니다", 14, if (trusted) teal else Color.rgb(143, 77, 19), true))
            space(trust, 6)
            trust.addView(text("도메인 일치: ${if (r.hostnameMatches) "일치" else "불일치"}\n인증서 체인: ${if (r.chainTrusted) "신뢰됨" else "신뢰 검증 실패"}", 12, ink))
            if (!trusted) { space(trust, 6); trust.addView(text("만료일 조회 결과만으로 서버의 안전성을 판단하지 마세요.", 12, muted)) }
            panel.addView(trust)
            space(panel, 16)
            detail(panel, "발급 대상", r.subject)
            detail(panel, "발급기관", r.issuer)
            detail(panel, "유효 시작일", date(r.notBefore))
            detail(panel, "연결", r.protocol)
            panel.addView(button("인증서 상세 정보", false) {
                AlertDialog.Builder(this).setTitle("인증서 상세 정보")
                    .setMessage("SHA-256\n${r.fingerprint}\n\n신뢰 검증\n${r.trustIssue ?: "체인 신뢰 검증 통과"}\n\n이 결과는 ${date(entry.checkedAt)} 조회 시점의 인증서입니다. 최신 상태는 다시 조회하세요.")
                    .setPositiveButton("닫기", null).show()
            })
        }
        space(panel, 12)
        panel.addView(button(if (store.isFavorite(entry.endpoint)) "★ 즐겨찾기에서 제거" else "☆ 즐겨찾기에 저장", false) {
            toggleFavorite(entry.endpoint)
        })
        panel.addView(button("다시 조회", false) { controller.check(entry.endpoint) })
        body.addView(panel)
    }
    private fun toggleFavorite(endpoint: Endpoint) {
        if (store.isFavorite(endpoint)) confirmRemoveFavorite(endpoint)
        else { store.addFavorite(endpoint); render() }
    }
    private fun confirmRemoveFavorite(endpoint: Endpoint) {
        AlertDialog.Builder(this).setTitle("즐겨찾기에서 삭제할까요?")
            .setMessage("${endpoint.label}\n조회 기록은 유지됩니다.")
            .setNegativeButton("취소", null)
            .setPositiveButton("삭제") { _, _ ->
                store.removeFavorite(endpoint)
                render()
            }.show()
    }
    private fun favorites() {
        val items = store.favorites()
        header("즐겨찾기", "자주 확인하는 서버 ${items.size}개")
        if (items.isEmpty()) emptyState("☆", "저장한 서버가 없어요", "인증서를 조회한 뒤 즐겨찾기에 저장하세요.")
        val latest = store.history().associateByLastEndpoint()
        items.forEach { endpoint ->
            val panel = card()
            panel.addView(text(endpoint.label, 18, ink, true))
            space(panel, 8)
            val last = latest[endpoint]
            panel.addView(text(last?.let { summary(it) } ?: "저장된 조회 결과 없음", 14, muted))
            last?.let { panel.addView(text("마지막 조회 ${date(it.checkedAt)}", 11, muted)) }
            space(panel, 12)
            panel.addView(button("지금 확인", true) { controller.check(endpoint) }.apply { isEnabled = !controller.busy })
            panel.addView(button("즐겨찾기 제거", false) { confirmRemoveFavorite(endpoint) })
            body.addView(panel); space(body, 14)
        }
    }
    private fun history() {
        val items = store.history()
        header("조회 기록", "최근 조회 ${items.size}건 · 최대 200건 보관")
        if (items.isEmpty()) emptyState("↺", "아직 조회 기록이 없어요", "조회한 인증서와 연결 실패 기록을 여기에서 확인하세요.")
        else {
            body.addView(button("기록 전체 삭제", false) {
                AlertDialog.Builder(this).setTitle("조회 기록을 모두 삭제할까요?")
                    .setMessage("즐겨찾기는 유지됩니다. 삭제한 기록은 복구할 수 없습니다.")
                    .setNegativeButton("취소", null).setPositiveButton("삭제") { _, _ -> store.clearHistory(); render() }.show()
            })
            space(body, 10)
        }
        items.forEach { entry ->
            val panel = card()
            panel.addView(text(entry.endpoint.label, 17, ink, true))
            space(panel, 6)
            panel.addView(text(summary(entry), 14, if (entry.inspection == null) Color.rgb(170, 65, 45) else teal))
            panel.addView(text(date(entry.checkedAt), 11, muted))
            space(panel, 10)
            panel.addView(button("결과 보기", false) { controller.show(entry) }.apply { isEnabled = !controller.busy })
            val actions = row()
            actions.addView(button(if (store.isFavorite(entry.endpoint)) "★ 저장됨" else "☆ 저장", false) {
                toggleFavorite(entry.endpoint)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            actions.addView(button("삭제", false) { store.deleteHistory(entry.id); render() }, LinearLayout.LayoutParams(0, -2, 1f))
            panel.addView(actions)
            body.addView(panel); space(body, 12)
        }
    }
    private fun List<HistoryEntry>.associateByLastEndpoint(): Map<Endpoint, HistoryEntry> {
        val result = linkedMapOf<Endpoint, HistoryEntry>()
        forEach { if (!result.containsKey(it.endpoint)) result[it.endpoint] = it }
        return result
    }
    private fun summary(entry: HistoryEntry): String = entry.inspection?.let {
        val state = expiry(it.notAfter)
        "${if (state.state == Expiry.EXPIRED) "만료됨" else if (state.days == 0L) "24시간 미만" else "${state.days}일 남음"} · ${SimpleDateFormat("yyyy.MM.dd", Locale.KOREA).format(Date(it.notAfter))} 만료"
    } ?: "연결 실패"
    private fun emptyState(symbol: String, title: String, description: String) {
        val panel = card()
        space(panel, 26)
        panel.addView(text(symbol, 44, teal).apply { gravity = Gravity.CENTER })
        space(panel, 16)
        panel.addView(text(title, 19, ink, true).apply { gravity = Gravity.CENTER })
        space(panel, 10)
        panel.addView(text(description, 14, muted).apply { gravity = Gravity.CENTER })
        space(panel, 24)
        panel.addView(button("인증서 조회하기", true) { showTab(0) })
        body.addView(panel)
    }
    private fun navigation() {
        val nav = row().apply { setPadding(dp(12), dp(8), dp(12), dp(8)); setBackgroundColor(Color.WHITE) }
        listOf("⌕  조회", "☆  즐겨찾기", "↺  기록").forEachIndexed { i, label ->
            nav.addView(TextView(this).apply {
                text = label; textSize = 14f; gravity = Gravity.CENTER; setTextColor(if (i == controller.selectedTab) teal else muted)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                background = shape(if (i == controller.selectedTab) pale else Color.WHITE, 16)
                contentDescription = label.drop(3)
                isSelected = i == controller.selectedTab
                setOnClickListener { showTab(i) }
            }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        root.addView(nav)
    }
    private fun detail(parent: LinearLayout, label: String, value: String) {
        parent.addView(text(label, 11, muted, true)); space(parent, 3)
        parent.addView(text(value, 14, ink).apply { setTextIsSelectable(true) }); space(parent, 10)
    }
    private fun inputRow(field: EditText, clearLabel: String) = row().apply {
        background = shape(bg, 12)
        layoutParams = LinearLayout.LayoutParams(-1, dp(56))
        field.background = null
        addView(field, LinearLayout.LayoutParams(0, -1, 1f))
        addView(button("×", false) {
            field.text.clear()
            field.error = null
            field.requestFocus()
        }.apply {
            contentDescription = clearLabel
            textSize = 24f
            isEnabled = !controller.busy
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
    }
    private fun input(hintText: String, value: String, viewId: Int, number: Boolean, changed: (String) -> Unit) = EditText(this).apply {
        id = viewId; hint = hintText; setText(value); textSize = 16f; setTextColor(ink); setHintTextColor(muted)
        inputType = if (number) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        setSingleLine(true); setPadding(dp(14), 0, dp(14), 0); background = shape(bg, 12)
        contentDescription = if (number) "포트 번호" else "도메인"
        isEnabled = !controller.busy
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { changed(s.toString()) }
            override fun afterTextChanged(s: Editable?) {}
        })
        imeOptions = if (number) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NEXT
        setOnEditorActionListener { _, actionId, _ ->
            if (!number && actionId == EditorInfo.IME_ACTION_NEXT) port?.requestFocus()
            else hideKeyboard()
            true
        }
    }
    private fun button(label: String, primary: Boolean, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 14f; isAllCaps = false; minHeight = dp(48)
        setTextColor(if (primary) Color.WHITE else teal)
        background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22087F70), shape(if (primary) teal else Color.TRANSPARENT, 12), null)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, -2)
    }
    private fun card(color: Int = Color.WHITE) = column().apply {
        background = shape(color, 22); setPadding(dp(20), dp(20), dp(20), dp(20))
        layoutParams = LinearLayout.LayoutParams(-1, -2)
    }
    private fun text(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        setLineSpacing(dp(3).toFloat(), 1f)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private fun shape(color: Int, radius: Int = 14) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun space(parent: LinearLayout, height: Int) { parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height))) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun date(value: Long) = SimpleDateFormat("yyyy.MM.dd HH:mm:ss", Locale.KOREA).format(Date(value))
    private fun hideKeyboard() { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(root.windowToken, 0) }
}
