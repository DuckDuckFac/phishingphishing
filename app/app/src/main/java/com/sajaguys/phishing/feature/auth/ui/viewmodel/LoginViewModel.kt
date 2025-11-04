package com.sajaguys.phishing.feature.auth.ui.viewmodel

import android.content.Context
import android.util.Log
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
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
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
                            
                            Log.i("LoginViewModel", "로그인 성공. AccessToken 저장 완료")
                            
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                error = null
                            )
                            
                            onSuccess()
                        } else {
                            // HTTP 에러 응답 처리
                            val errorMessage = when (response.code()) {
                                401 -> "인증 실패: 카카오 토큰이 유효하지 않습니다."
                                403 -> "접근 거부: 권한이 없습니다."
                                404 -> "요청한 리소스를 찾을 수 없습니다."
                                500 -> "서버 오류가 발생했습니다. 잠시 후 다시 시도해주세요."
                                503 -> "서비스를 사용할 수 없습니다. 잠시 후 다시 시도해주세요."
                                else -> "로그인 실패 (코드: ${response.code()})"
                            }
                            
                            Log.e("LoginViewModel", "로그인 실패: HTTP ${response.code()}")
                            if (response.errorBody() != null) {
                                try {
                                    val errorBody = response.errorBody()?.string()
                                    Log.e("LoginViewModel", "에러 응답 본문: $errorBody")
                                } catch (e: Exception) {
                                    // 에러 본문 파싱 실패는 무시
                                }
                            }
                            
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                error = errorMessage
                            )
                        }
                    } catch (e: HttpException) {
                        // Retrofit의 HTTP 예외
                        val errorMessage = when (e.code()) {
                            401 -> "인증 실패: 카카오 토큰이 유효하지 않습니다."
                            403 -> "접근 거부: 권한이 없습니다."
                            404 -> "요청한 리소스를 찾을 수 없습니다."
                            500, 502, 503 -> "서버 오류가 발생했습니다. 잠시 후 다시 시도해주세요."
                            else -> "서버 오류 (코드: ${e.code()})"
                        }
                        
                        Log.e("LoginViewModel", "HTTP 예외 발생: ${e.code()}", e)
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = errorMessage
                        )
                    } catch (e: SocketTimeoutException) {
                        Log.e("LoginViewModel", "타임아웃 예외", e)
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = "서버 연결 시간이 초과되었습니다.\n\n확인 사항:\n• 서버가 실행 중인지 확인해주세요\n• 네트워크 연결 상태를 확인해주세요\n• 잠시 후 다시 시도해주세요"
                        )
                    } catch (e: UnknownHostException) {
                        Log.e("LoginViewModel", "호스트 확인 실패", e)
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = "서버에 연결할 수 없습니다. 인터넷 연결을 확인해주세요."
                        )
                    } catch (e: IOException) {
                        Log.e("LoginViewModel", "네트워크 IO 예외", e)
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = "네트워크 오류가 발생했습니다. 인터넷 연결을 확인해주세요."
                        )
                    } catch (e: Exception) {
                        Log.e("LoginViewModel", "예상치 못한 예외", e)
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = "로그인 중 오류가 발생했습니다: ${e.message ?: "알 수 없는 오류"}"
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

