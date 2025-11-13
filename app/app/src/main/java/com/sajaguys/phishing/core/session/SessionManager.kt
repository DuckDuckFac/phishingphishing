package com.sajaguys.phishing.core.session

import com.sajaguys.phishing.auth.TokenManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject

/**
 * 세션 상태를 관리하는 인터페이스
 */
interface SessionManager {
    val state: StateFlow<SessionState>
    suspend fun setLoggedIn(loggedIn: Boolean)
}

/**
 * SessionManager 구현체
 * TokenManager의 토큰 상태를 관찰하여 세션 상태를 동기화
 */
class SessionManagerImpl @Inject constructor(
    private val tokenManager: TokenManager
) : SessionManager {
    
    private val _state = MutableStateFlow(SessionState(isLoggedIn = false))
    override val state = _state.asStateFlow()
    
    init {
        // 토큰 Flow를 관찰해 세션 상태 동기화
        tokenManager.accessToken
            .onEach { token ->
                _state.value = SessionState(isLoggedIn = token != null)
            }
            .launchIn(CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }
    
    override suspend fun setLoggedIn(loggedIn: Boolean) {
        // 보통 토큰 저장/삭제로 유도
        // 필요시 명시적으로 상태 업데이트
        _state.value = SessionState(isLoggedIn = loggedIn)
    }
}

