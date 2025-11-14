package com.sajaguys.phishing.feature.simulation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.core.domain.model.ChatMessage
import com.sajaguys.phishing.core.domain.repository.ChatRepository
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
    private val chatRepository: ChatRepository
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
            is SimulationUiEvent.StartSimulationWithOpeningLines -> startSimulationWithOpeningLines(event.openingLines)
        }
    }
    
    private fun updateInputText(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }
    
    private fun giveConsent() {
        _uiState.update { it.copy(isConsentGiven = true) }
    }
    
    private fun startSimulation() {
        viewModelScope.launch {
            // 시뮬레이션 시작 시 초기 메시지 자동 전송
            delay(500)
            sendInitialMessage()
        }
    }
    
    private fun startSimulationWithOpeningLines(openingLines: String) {
        viewModelScope.launch {
            // opening_lines를 첫 메시지로 표시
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
    
    private fun sendInitialMessage() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            chatRepository.sendMessage("시작")
                .onSuccess { botMessage ->
                    // 타자 효과와 함께 메시지 추가
                    addMessageWithTypingEffect(botMessage)
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isLoading = false, error = error.message) }
                    _uiEffect.send(SimulationUiEffect.ShowError(error.message ?: "메시지 전송 실패"))
                }
        }
    }
    
    private fun sendMessage(text: String) {
        if (text.isBlank()) return
        
        viewModelScope.launch {
            // 사용자 메시지 추가
            val userMessage = ChatMessage(
                id = UUID.randomUUID().toString(),
                text = text,
                isUser = true,
                createdAt = Instant.now(),
                turnCount = _uiState.value.messages.size
            )
            
            _uiState.update { 
                it.copy(
                    messages = it.messages + userMessage,
                    inputText = "",
                    isLoading = true
                )
            }
            
            _uiEffect.send(SimulationUiEffect.ScrollToBottom)
            
            // 봇 응답 요청
            chatRepository.sendMessage(text)
                .onSuccess { botMessage ->
                    // 타자 효과와 함께 메시지 추가
                    addMessageWithTypingEffect(botMessage)
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isLoading = false, error = error.message) }
                    _uiEffect.send(SimulationUiEffect.ShowError(error.message ?: "메시지 전송 실패"))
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
    
    private fun resetConversation() {
        viewModelScope.launch {
            chatRepository.resetConversation()
            _uiState.update { 
                SimulationUiState(isConsentGiven = _uiState.value.isConsentGiven) 
            }
        }
    }
}

