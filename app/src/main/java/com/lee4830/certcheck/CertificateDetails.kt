package com.lee4830.certcheck

import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun describeCertificates(chain: List<X509Certificate>): String = chain.mapIndexed { index, cert ->
    buildString {
        appendLine("══ 인증서 ${index + 1} / ${chain.size}${if (index == 0) " (서버)" else " (체인)"} ══")
        appendLine("버전: X.509 v${cert.version}")
        appendLine("일련번호 (16진수): ${cert.serialNumber.toString(16).uppercase(Locale.ROOT)}")
        appendLine("발급 대상: ${cert.subjectX500Principal.name}")
        appendLine("발급기관: ${cert.issuerX500Principal.name}")
        appendLine("유효 시작일: ${cert.notBefore}")
        appendLine("만료일: ${cert.notAfter}")
        appendLine("서명 알고리즘: ${cert.sigAlgName} (${cert.sigAlgOID})")
        appendLine("공개키 알고리즘: ${cert.publicKey.algorithm}")
        appendLine("공개키: ${cert.publicKey}")
        appendLine("기본 제약 조건 (CA 경로 길이, -1=CA 아님): ${cert.basicConstraints}")
        appendLine("키 용도: ${cert.keyUsage?.joinToString() ?: "없음"}")
        appendLine("확장 키 용도: ${runCatching { cert.extendedKeyUsage?.joinToString() }.getOrNull() ?: "없음"}")
        appendLine("주체 대체 이름 (SAN):")
        runCatching { cert.subjectAlternativeNames }.getOrNull()?.forEach { appendLine("  유형 ${it[0]}: ${it[1]}") }
        appendLine("발급자 대체 이름: ${runCatching { cert.issuerAlternativeNames }.getOrNull() ?: "없음"}")
        appendLine("SHA-256: ${MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString(":") { "%02X".format(it) }}")
        appendLine("확장 필드 (OID / DER Base64):")
        (cert.criticalExtensionOIDs.orEmpty() + cert.nonCriticalExtensionOIDs.orEmpty()).sorted().forEach { oid ->
            appendLine("  $oid${if (oid in cert.criticalExtensionOIDs.orEmpty()) " [critical]" else ""}: ${Base64.getEncoder().encodeToString(cert.getExtensionValue(oid))}")
        }
        appendLine("\n전체 X.509 해석:\n$cert")
        appendLine("\nPEM (원본 인증서 전체):")
        appendLine("-----BEGIN CERTIFICATE-----")
        appendLine(Base64.getMimeEncoder(64, byteArrayOf(10)).encodeToString(cert.encoded))
        appendLine("-----END CERTIFICATE-----")
    }
}.joinToString("\n")

fun inspectionReport(entry: HistoryEntry): String = buildString {
    val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.KOREA)
    appendLine("서버: ${entry.endpoint.label}")
    appendLine("조회 시각: ${format.format(Date(entry.checkedAt))}")
    appendLine("시간대: ${TimeZone.getDefault().id}")
    val r = entry.inspection
    if (r == null) { appendLine("조회 실패: ${entry.error}"); return@buildString }
    appendLine("발급 대상: ${r.subject}")
    appendLine("발급기관: ${r.issuer}")
    appendLine("유효 시작일: ${format.format(Date(r.notBefore))}")
    appendLine("만료일: ${format.format(Date(r.notAfter))}")
    appendLine("TLS: ${r.protocol}")
    appendLine("암호 스위트: ${r.cipherSuite.ifEmpty { "이전 기록: 재조회 필요" }}")
    appendLine("SHA-256: ${r.fingerprint}")
    appendLine("도메인 일치: ${if (r.hostnameMatches) "일치" else "불일치"}")
    appendLine("체인 신뢰: ${if (r.chainTrusted) "신뢰됨" else "검증 실패"}")
    appendLine("신뢰 검증 상세: ${r.trustIssue ?: "체인 신뢰 검증 통과"}")
    appendLine("\n${r.certificateDetails.ifEmpty { "이전 버전의 기록입니다. 전체 인증서 정보를 보려면 다시 조회해 주세요." }}")
    appendLine("저장된 조회 시점의 정보입니다. 최신 상태는 다시 조회하세요.")
}
