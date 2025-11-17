package com.sajaguys.phishing.feature.simulation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.auth.TokenManager
import com.sajaguys.phishing.core.domain.model.ChatMessage
import com.sajaguys.phishing.data.model.Checkpoint
import com.sajaguys.phishing.data.model.CheckpointChoice
import com.sajaguys.phishing.data.repository.SimulationRepository
import com.sajaguys.phishing.feature.simulation.state.SimulationUiEffect
import com.sajaguys.phishing.feature.simulation.state.SimulationUiEvent
import com.sajaguys.phishing.feature.simulation.state.SimulationUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/**
 * 시뮬레이션 ViewModel
 * UDF 패턴 기반 상태 관리
 */
@HiltViewModel
class SimulationViewModel @Inject constructor(
    private val simulationRepository: SimulationRepository,
    private val tokenManager: TokenManager
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(SimulationUiState())
    val uiState = _uiState.asStateFlow()
    
    private val _uiEffect = Channel<SimulationUiEffect>()
    val uiEffect = _uiEffect.receiveAsFlow()
    
    fun onEvent(event: SimulationUiEvent) {
        when (event) {
            is SimulationUiEvent.SendMessage -> sendMessage(event.text)
            is SimulationUiEvent.UpdateInputText -> updateInputText(event.text)
            is SimulationUiEvent.ResetConversation -> resetConversation()
            is SimulationUiEvent.ConsentGiven -> giveConsent()
            is SimulationUiEvent.StartSimulation -> startSimulation()
            is SimulationUiEvent.StartSimulationWithOpeningLines -> startSimulationWithOpeningLines(event.sessionId, event.openingLines)
            is SimulationUiEvent.SelectCheckpointChoice -> selectCheckpointChoice(event.checkpointId, event.choiceId)
        }
    }
    
    private fun updateInputText(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }
    
    private fun giveConsent() {
        _uiState.update { it.copy(isConsentGiven = true) }
    }
    
    private fun startSimulation() {
        // 더 이상 사용하지 않음 (startSimulationWithOpeningLines 사용)
    }
    
    private fun startSimulationWithOpeningLines(sessionId: String, openingLines: String) {
        viewModelScope.launch {
            // sessionId 저장
            _uiState.update { it.copy(sessionId = sessionId) }
            
            // opening_lines를 첫 메시지로 표시 (API 응답에서 받은 값)
            if (openingLines.isNotEmpty()) {
                val openingMessage = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    text = openingLines,
                    isUser = false,
                    createdAt = Instant.now(),
                    turnCount = 0
                )
                addMessageWithTypingEffect(openingMessage)
            }
        }
    }
    
    private fun sendMessage(text: String) {
        if (text.isBlank()) return
        
        val currentState = _uiState.value
        val sessionId = currentState.sessionId
        
        viewModelScope.launch {
            if (sessionId.isBlank()) {
                _uiEffect.send(SimulationUiEffect.ShowError("세션이 초기화되지 않았습니다"))
                return@launch
            }
            // 사용자 메시지 추가
            val userMessage = ChatMessage(
                id = UUID.randomUUID().toString(),
                text = text,
                isUser = true,
                createdAt = Instant.now(),
                turnCount = currentState.messages.size
            )
            
            _uiState.update { 
                it.copy(
                    messages = it.messages + userMessage,
                    inputText = "",
                    isLoading = true
                )
            }
            
            _uiEffect.send(SimulationUiEffect.ScrollToBottom)
            
            // API를 통해 메시지 전송
            try {
                val accessToken = tokenManager.getAccessToken()
                if (accessToken == null) {
                    _uiState.update { it.copy(isLoading = false) }
                    _uiEffect.send(SimulationUiEffect.ShowError("로그인이 필요합니다"))
                    return@launch
                }
                
                val response = simulationRepository.sendMessage(
                    accessToken = accessToken,
                    sessionId = sessionId,
                    userText = text
                )
                
                if (response.isSuccessful && response.body() != null) {
                    val messageResponse = response.body()!!
                    
                    // 응답 메시지 처리
                    if (messageResponse.content.isNotEmpty()) {
                        val botMessage = ChatMessage(
                            id = UUID.randomUUID().toString(),
                            text = messageResponse.content,
                            isUser = false,
                            createdAt = Instant.now(),
                            turnCount = _uiState.value.messages.size
                        )
                        addMessageWithTypingEffect(botMessage)
                    }
                    
                    // 체크포인트 처리
                    messageResponse.checkpoint?.let { checkpointMap ->
                        // checkpoint에 id가 없으면 phase_index를 checkpointId로 사용
                        val checkpointId = (checkpointMap["id"] as? String) 
                            ?: (checkpointMap["phase_index"] as? Number)?.toString() 
                            ?: ""
                        val phaseIndex = (checkpointMap["phase_index"] as? Number)?.toInt()
                        val choicesList = checkpointMap["choices"] as? List<Map<String, Any>> ?: emptyList()
                        val choices = choicesList.mapNotNull { choiceMap ->
                            val id = choiceMap["id"] as? String
                            val label = choiceMap["label"] as? String
                            if (id != null && label != null) {
                                CheckpointChoice(id = id, label = label)
                            } else null
                        }
                        
                        if (checkpointId.isNotEmpty() && choices.isNotEmpty()) {
                            val checkpoint = Checkpoint(
                                id = checkpointId,
                                phase = phaseIndex,
                                choices = choices
                            )
                            // choices가 있으면 자동으로 inputLocked를 true로 설정
                            _uiState.update { 
                                it.copy(
                                    checkpoint = checkpoint,
                                    inputLocked = true
                                ) 
                            }
                        } else {
                            // checkpoint가 있지만 choices가 없으면 입력 잠금 해제
                            _uiState.update { 
                                it.copy(
                                    checkpoint = null,
                                    inputLocked = false
                                ) 
                            }
                        }
                    } ?: run {
                        // 체크포인트가 없으면 입력 잠금 해제
                        _uiState.update { 
                            it.copy(
                                checkpoint = null,
                                inputLocked = false
                            ) 
                        }
                    }
                    
                    // 이벤트 처리 (END_SIMULATION 등)
                    messageResponse.event?.let { event ->
                        if (event == "END_SIMULATION") {
                            // 시뮬레이션 종료 처리 - 리포트 화면으로 이동
                            _uiEffect.send(SimulationUiEffect.NavigateToReport(sessionId))
                        }
                    }
                } else {
                    val errorMsg = when (response.code()) {
                        400 -> "잘못된 요청입니다."
                        404 -> "세션을 찾을 수 없습니다."
                        500 -> "서버 오류가 발생했습니다."
                        else -> "메시지 전송에 실패했습니다."
                    }
                    _uiState.update { it.copy(isLoading = false) }
                    _uiEffect.send(SimulationUiEffect.ShowError(errorMsg))
                }
            } catch (e: Exception) {
                val errorMessage = when {
                    e.message?.contains("Unable to resolve host") == true -> 
                        "서버에 연결할 수 없습니다."
                    e.message?.contains("timeout") == true -> 
                        "서버 응답 시간이 초과되었습니다."
                    else -> e.message ?: "알 수 없는 오류가 발생했습니다"
                }
                _uiState.update { it.copy(isLoading = false) }
                _uiEffect.send(SimulationUiEffect.ShowError(errorMessage))
            }
        }
    }
    
    /**
     * 타자 효과를 적용하여 메시지 추가
     */
    private suspend fun addMessageWithTypingEffect(message: ChatMessage) {
        _uiState.update { it.copy(isLoading = false, isTyping = true) }
        
        // 타자 효과: 한 글자씩 추가
        val fullText = message.text
        val typingSpeed = 30L // 글자당 밀리초
        
        for (i in fullText.indices) {
            _uiState.update { it.copy(typingText = fullText.substring(0, i + 1)) }
            delay(typingSpeed)
        }
        
        // 타자 효과 완료 후 실제 메시지로 추가
        _uiState.update { 
            it.copy(
                messages = it.messages + message,
                isTyping = false,
                typingText = ""
            )
        }
        
        _uiEffect.send(SimulationUiEffect.ScrollToBottom)
    }
    
    /**
     * 체크포인트 선택지 선택
     */
    private fun selectCheckpointChoice(checkpointId: String, choiceId: String) {
        val currentState = _uiState.value
        val sessionId = currentState.sessionId
        
        if (sessionId.isBlank()) {
            viewModelScope.launch {
                _uiEffect.send(SimulationUiEffect.ShowError("세션이 초기화되지 않았습니다"))
            }
            return
        }
        
        // 선택한 선택지의 label 찾기
        val selectedChoice = currentState.checkpoint?.choices?.find { it.id == choiceId }
        val choiceLabel = selectedChoice?.label ?: ""
        
        viewModelScope.launch {
            // 선택한 선택지를 사용자 메시지로 추가
            if (choiceLabel.isNotEmpty()) {
                val userMessage = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    text = choiceLabel,
                    isUser = true,
                    createdAt = Instant.now(),
                    turnCount = currentState.messages.size
                )
                
                _uiState.update { 
                    it.copy(
                        messages = it.messages + userMessage,
                        isLoading = true,
                        checkpoint = null,
                        inputLocked = false
                    )
                }
                
                _uiEffect.send(SimulationUiEffect.ScrollToBottom)
            }
            
            // API를 통해 체크포인트 선택 전송
            try {
                val accessToken = tokenManager.getAccessToken()
                if (accessToken == null) {
                    _uiState.update { it.copy(isLoading = false) }
                    _uiEffect.send(SimulationUiEffect.ShowError("로그인이 필요합니다"))
                    return@launch
                }
                
                val response = simulationRepository.sendMessage(
                    accessToken = accessToken,
                    sessionId = sessionId,
                    userText = "", // 체크포인트 선택 시 userText는 빈 문자열
                    checkpointId = checkpointId,
                    choiceId = choiceId
                )
                
                if (response.isSuccessful && response.body() != null) {
                    val messageResponse = response.body()!!
                    
                    // 응답 메시지 처리
                    if (messageResponse.content.isNotEmpty()) {
                        val botMessage = ChatMessage(
                            id = UUID.randomUUID().toString(),
                            text = messageResponse.content,
                            isUser = false,
                            createdAt = Instant.now(),
                            turnCount = _uiState.value.messages.size
                        )
                        addMessageWithTypingEffect(botMessage)
                    }
                    
                    // 체크포인트 처리
                    messageResponse.checkpoint?.let { checkpointMap ->
                        // checkpoint에 id가 없으면 phase_index를 checkpointId로 사용
                        val cpId = (checkpointMap["id"] as? String) 
                            ?: (checkpointMap["phase_index"] as? Number)?.toString() 
                            ?: ""
                        val phaseIndex = (checkpointMap["phase_index"] as? Number)?.toInt()
                        val choicesList = checkpointMap["choices"] as? List<Map<String, Any>> ?: emptyList()
                        val choices = choicesList.mapNotNull { choiceMap ->
                            val id = choiceMap["id"] as? String
                            val label = choiceMap["label"] as? String
                            if (id != null && label != null) {
                                CheckpointChoice(id = id, label = label)
                            } else null
                        }
                        
                        if (cpId.isNotEmpty() && choices.isNotEmpty()) {
                            val checkpoint = Checkpoint(
                                id = cpId,
                                phase = phaseIndex,
                                choices = choices
                            )
                            // choices가 있으면 자동으로 inputLocked를 true로 설정
                            _uiState.update { 
                                it.copy(
                                    checkpoint = checkpoint,
                                    inputLocked = true
                                ) 
                            }
                        } else {
                            // checkpoint가 있지만 choices가 없으면 입력 잠금 해제
                            _uiState.update { 
                                it.copy(
                                    checkpoint = null,
                                    inputLocked = false
                                ) 
                            }
                        }
                    } ?: run {
                        _uiState.update { 
                            it.copy(
                                checkpoint = null,
                                inputLocked = false
                            ) 
                        }
                    }
                    
                    // 이벤트 처리
                    messageResponse.event?.let { event ->
                        if (event == "END_SIMULATION") {
                            // 시뮬레이션 종료 처리 - 리포트 화면으로 이동
                            _uiEffect.send(SimulationUiEffect.NavigateToReport(sessionId))
                        }
                    }
                } else {
                    val errorMsg = when (response.code()) {
                        400 -> "잘못된 요청입니다."
                        404 -> "세션을 찾을 수 없습니다."
                        500 -> "서버 오류가 발생했습니다."
                        else -> "선택지 전송에 실패했습니다."
                    }
                    _uiState.update { it.copy(isLoading = false) }
                    _uiEffect.send(SimulationUiEffect.ShowError(errorMsg))
                }
            } catch (e: Exception) {
                val errorMessage = when {
                    e.message?.contains("Unable to resolve host") == true -> 
                        "서버에 연결할 수 없습니다."
                    e.message?.contains("timeout") == true -> 
                        "서버 응답 시간이 초과되었습니다."
                    else -> e.message ?: "알 수 없는 오류가 발생했습니다"
                }
                _uiState.update { it.copy(isLoading = false) }
                _uiEffect.send(SimulationUiEffect.ShowError(errorMessage))
            }
        }
    }
    
    private fun resetConversation() {
        viewModelScope.launch {
            _uiState.update { 
                SimulationUiState(
                    sessionId = _uiState.value.sessionId,
                    isConsentGiven = _uiState.value.isConsentGiven
                ) 
            }
        }
    }
}

