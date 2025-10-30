package com.sajaguys.phishing.feature.auth.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kakao.sdk.auth.model.OAuthToken
import com.kakao.sdk.user.UserApiClient
import com.sajaguys.phishing.auth.TokenManager
import com.sajaguys.phishing.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val isLoading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val tokenManager: TokenManager,
    @ApplicationContext private val context: Context
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()
    
    /**
     * 카카오 로그인 처리
     */
    fun loginWithKakao(onSuccess: () -> Unit) {
        val callback: (OAuthToken?, Throwable?) -> Unit = { token, error ->
            if (error != null) {
                _uiState.value = _uiState.value.copy(
                    error = "로그인 실패: ${error.message}"
                )
            } else if (token != null) {
                // 백엔드로 카카오 토큰 전달하고 JWT 받기
                viewModelScope.launch {
                    _uiState.value = _uiState.value.copy(isLoading = true)
                    
                    try {
                        val response = authRepository.loginWithKakao(token.accessToken)
                        
                        if (response.isSuccessful && response.body() != null) {
                            val loginResponse = response.body()!!
                            
                            // JWT 토큰 저장
                            tokenManager.saveAccessToken(loginResponse.accessToken)
                            tokenManager.saveRefreshToken(loginResponse.refreshToken)
                            
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                error = null
                            )
                            
                            onSuccess()
                        } else {
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                error = "로그인 실패"
                            )
                        }
                    } catch (e: Exception) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = "네트워크 오류: ${e.message}"
                        )
                    }
                }
            }
        }
        
        // 카카오톡으로 로그인 시도
        UserApiClient.instance.loginWithKakaoTalk(context) { token, error ->
            if (error != null) {
                // 카카오톡으로 로그인 실패 시 카카오계정으로 로그인
                UserApiClient.instance.loginWithKakaoAccount(context, callback = callback)
            } else if (token != null) {
                // 카카오톡 로그인 성공
                callback(token, null)
            }
        }
    }
}

