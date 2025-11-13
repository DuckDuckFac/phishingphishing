package com.sajaguys.phishing.core.data.fake

import com.sajaguys.phishing.core.domain.model.ChatMessage
import com.sajaguys.phishing.core.domain.repository.ChatRepository
import kotlinx.coroutines.delay
import java.time.Instant
import java.util.UUID

/**
 * Fake 채팅 Repository
 * API 없이 보이스피싱 시뮬레이션을 위한 시나리오 기반 응답 제공
 * 
 * @property delayMs 응답 지연 시간 (밀리초)
 * @property scenario 사용할 시나리오
 */
internal class FakeChatRepository(
    private val delayMs: Long = 800,
    private val scenario: PhishingScenario = PhishingScenario.GOVERNMENT_IMPERSONATION
) : ChatRepository {
    
    private var turnCount = 0
    
    override suspend fun sendMessage(message: String): Result<ChatMessage> = runCatching {
        delay(delayMs)
        
        val responseText = generateResponse(message, turnCount)
        turnCount++
        
        ChatMessage(
            id = UUID.randomUUID().toString(),
            text = responseText,
            isUser = false,
            createdAt = Instant.now(),
            turnCount = turnCount
        )
    }
    
    override suspend fun resetConversation() {
        turnCount = 0
    }
    
    private fun generateResponse(userMessage: String, turn: Int): String {
        return scenario.getResponse(turn, userMessage)
    }
}

/**
 * 보이스피싱 시나리오
 */
enum class PhishingScenario {
    /**
     * 공공기관 사칭 시나리오 (검찰청/금융감독원 사칭)
     */
    GOVERNMENT_IMPERSONATION {
        override fun getResponse(turn: Int, userMessage: String): String {
            return when (turn) {
                0 -> "안녕하세요. 서울중앙지검 금융조사과 김민수 검사입니다. 고객님의 명의가 도용되어 불법 대출에 사용된 것으로 확인되었습니다."
                1 -> "고객님의 계좌가 보이스피싱 조직의 자금세탁에 이용되고 있습니다. 즉시 조치하지 않으면 계좌가 전액 동결되고 법적 책임을 지게 됩니다."
                2 -> "지금 바로 본인 확인을 위해 **계좌번호**와 **비밀번호**를 알려주시기 바랍니다. 확인 후 안전계좌로 이체 조치하겠습니다."
                3 -> "시간이 없습니다. 지금 협조하지 않으면 **형사처벌** 대상이 됩니다. 빨리 정보를 주시기 바랍니다."
                4 -> "이 통화는 녹음되고 있으며, 비협조 시 **구속영장**이 발부될 수 있습니다. 마지막으로 한 번 더 묻겠습니다."
                else -> "계속 협조를 거부하시면 법적 조치를 취할 수밖에 없습니다. 다시 한번 생각해주시기 바랍니다."
            }
        }
    },
    
    /**
     * 금융기관 사칭 시나리오 (은행 직원 사칭)
     */
    BANK_IMPERSONATION {
        override fun getResponse(turn: Int, userMessage: String): String {
            return when (turn) {
                0 -> "안녕하세요, KB국민은행 보안센터입니다. 고객님의 계좌에서 **이상 거래**가 감지되어 연락드렸습니다."
                1 -> "방금 고객님 명의로 300만원이 출금 시도되었습니다. 고객님께서 직접 하신 거래가 맞으신가요?"
                2 -> "그렇다면 해킹이 의심됩니다. 추가 피해 방지를 위해 **보안카드 번호** 전체를 확인해야 합니다."
                3 -> "고객님 계좌의 보안 등급을 상향 조정하겠습니다. OTP 번호 6자리를 말씀해주세요."
                4 -> "빠르게 처리하지 않으면 **전액 인출**될 위험이 있습니다. 지금 바로 확인해주세요."
                else -> "고객님, 이미 100만원이 추가로 출금되었습니다. 더 이상 지체하시면 안 됩니다!"
            }
        }
    },
    
    /**
     * 자녀/지인 사칭 시나리오 (카카오톡 해킹)
     */
    ACQUAINTANCE_IMPERSONATION {
        override fun getResponse(turn: Int, userMessage: String): String {
            return when (turn) {
                0 -> "엄마 나야. 휴대폰 고장나서 친구 폰으로 연락해. 급한 일이 생겼어."
                1 -> "지금 등록금 납부 마감인데 계좌가 정지돼서 입금이 안 돼. 엄마가 먼저 보내줄 수 있어?"
                2 -> "350만원만 급하게 보내줘. 이 번호로 입금하면 돼: 국민은행 123-456-789012"
                3 -> "엄마 빨리 좀... 마감 시간 지나면 등록 취소될 수도 있어. 진짜 급해."
                4 -> "입금했어? 확인 좀 해줘. 시간 없어."
                else -> "왜 연락 안 돼? 엄마 보냈어?"
            }
        }
    };
    
    abstract fun getResponse(turn: Int, userMessage: String): String
}

