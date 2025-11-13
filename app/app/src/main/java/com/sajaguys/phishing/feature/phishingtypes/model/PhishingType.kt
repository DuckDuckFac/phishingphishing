package com.sajaguys.phishing.feature.phishingtypes.model

/**
 * 사기 유형 데이터 모델
 */
data class PhishingType(
    val id: Int,
    val title: String,
    val description: String,
    val actions: List<String>
)

object PhishingTypesData {
    val types = listOf(
        PhishingType(
            id = 1,
            title = "자녀 납치·사고 빙자 전화",
            description = "자녀 납치나 사고라며 돈을 요구하면 '보이스피싱'입니다.",
            actions = listOf(
                "자녀에게 직접 연락해 확인하세요",
                "전화는 즉시 끊고 112에 신고하세요",
                "송금 요구는 모두 거절하세요"
            )
        ),
        PhishingType(
            id = 2,
            title = "메신저 피싱 (지인 사칭 송금 요구)",
            description = "가족·친구 이름으로 송금 요구하면 의심하세요.",
            actions = listOf(
                "반드시 전화로 본인에게 직접 확인합니다",
                "프로필 사진·말투가 같아도 속지 마세요",
                "모르는 링크나 계좌번호는 클릭 금지"
            )
        ),
        PhishingType(
            id = 3,
            title = "인터넷뱅킹 피싱 (카드론·예금 편취)",
            description = "\"정보 유출·명의 도용\" 문구로 유도하면 피싱입니다.",
            actions = listOf(
                "금융정보(비밀번호·보안카드번호) 절대 입력 금지",
                "공식 앱이나 홈페이지 외 링크는 클릭하지 마세요",
                "이상 거래는 즉시 금융회사와 1332에 신고하세요"
            )
        ),
        PhishingType(
            id = 4,
            title = "금융회사·금감원 사칭 문자",
            description = "\"보안등급 상향, 정보유출 확인\" 문자는 100% 피싱입니다.",
            actions = listOf(
                "문자 내 링크 클릭 금지",
                "직접 은행·금감원 공식번호로 확인",
                "입력한 정보가 있다면 즉시 지급정지 요청"
            )
        ),
        PhishingType(
            id = 5,
            title = "텔레뱅킹 정보 탈취",
            description = "전화로 비밀번호나 보안번호를 묻는 것은 모두 사기입니다.",
            actions = listOf(
                "전화 중 금융정보는 절대 말하지 마세요",
                "의심 통화는 끊고 은행 고객센터로 직접 문의",
                "고령층 가족에게 반드시 주의 안내"
            )
        ),
        PhishingType(
            id = 6,
            title = "ATM(자동화기기) 유인형 사기",
            description = "'계좌가 범죄에 연루됐다'며 ATM 조작 요구 시 100% 사기입니다.",
            actions = listOf(
                "ATM 조작 요구는 무조건 거절",
                "전화 즉시 끊고 112 신고",
                "환급·안전계좌 안내 전화는 모두 거짓입니다"
            )
        ),
        PhishingType(
            id = 7,
            title = "기관 사칭 송금 유도",
            description = "검찰·경찰·금감원은 '거래추적용 송금'을 요구하지 않습니다.",
            actions = listOf(
                "송금 요청은 무조건 거절",
                "의심되면 해당 기관 대표번호로 직접 확인",
                "거래내역 추적을 핑계로 송금 요구 시 즉시 신고"
            )
        ),
        PhishingType(
            id = 8,
            title = "카드론 ARS 편취",
            description = "\"범죄자금 입금됐다\"는 말로 송금 유도 시 사기입니다.",
            actions = listOf(
                "카드번호·비밀번호 요구하면 즉시 종료",
                "대출·환급 관련 전화는 공식 고객센터로 재확인",
                "통화 후 피해 의심 시 즉시 카드사 신고"
            )
        ),
        PhishingType(
            id = 9,
            title = "상황극 연출형 사기",
            description = "경찰·은행 직원이 등장하는 '현장 상황극'은 모두 연출된 사기입니다.",
            actions = listOf(
                "실제 기관 방문 전에는 절대 돈을 건네지 마세요",
                "경찰서·검찰청이라 주장해도 확인 전엔 믿지 않기",
                "직접 방문 또는 112 문의로 사실 확인"
            )
        ),
        PhishingType(
            id = 10,
            title = "송금 실수 빙자 사기",
            description = "'잘못 송금했어요, 차액만 보내주세요'는 사기일 수 있습니다.",
            actions = listOf(
                "계좌이체 내역 먼저 확인",
                "은행 고객센터 통해 환급 요청만 처리",
                "상대 요구에 직접 송금 금지"
            )
        )
    )
}

