package com.sajaguys.phishing.core.util

/**
 * 전화번호 관련 유틸리티 함수
 */
object PhoneNumberUtil {
    
    /**
     * 전화번호를 정규화 (숫자만 추출)
     * @param phoneNumber 원본 전화번호
     * @return 정규화된 전화번호 (숫자만)
     */
    fun normalize(phoneNumber: String?): String {
        if (phoneNumber.isNullOrBlank()) {
            return ""
        }
        return phoneNumber.replace(Regex("[^0-9]"), "")
    }
    
    /**
     * 전화번호를 표시용 포맷으로 변환 (010-1234-5678)
     * @param phoneNumber 정규화된 전화번호
     * @return 포맷팅된 전화번호
     */
    fun formatDisplayNumber(phoneNumber: String): String {
        val normalized = normalize(phoneNumber)
        
        if (normalized.isEmpty()) {
            return "알 수 없음"
        }
        
        return when {
            // 휴대폰 번호 (010, 011, 016, 017, 018, 019)
            normalized.length == 11 && normalized.startsWith("01") -> {
                "${normalized.substring(0, 3)}-${normalized.substring(3, 7)}-${normalized.substring(7)}"
            }
            // 지역번호가 있는 전화번호 (02-1234-5678)
            normalized.length == 9 || normalized.length == 10 -> {
                if (normalized.startsWith("02")) {
                    // 서울 지역번호
                    "${normalized.substring(0, 2)}-${normalized.substring(2, 6)}-${normalized.substring(6)}"
                } else {
                    // 기타 지역번호
                    "${normalized.substring(0, 3)}-${normalized.substring(3, 6)}-${normalized.substring(6)}"
                }
            }
            // 국제번호나 기타 형식
            else -> normalized
        }
    }
}

