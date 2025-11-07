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
import com.google.gson.JsonSyntaxException
import okhttp3.ResponseBody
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
                        
                        // 응답 상세 정보 로깅 (성공 시에도 확인용)
                        Log.d("LoginViewModel", "응답 상태: ${response.code()}, 성공: ${response.isSuccessful}")
                        Log.d("LoginViewModel", "응답 헤더: ${response.headers()}")
                        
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
                            // HTTP 에러 응답 처리 - 상세 정보 수집
                            val responseCode = response.code()
                            val errorBodyString = response.errorBody()?.let { body ->
                                try {
                                    val source = body.source()
                                    source.request(Long.MAX_VALUE)
                                    val buffer = source.buffer
                                    val content = buffer.clone().readUtf8()
                                    content
                                } catch (e: Exception) {
                                    "에러 본문 읽기 실패: ${e.message}"
                                }
                            } ?: "응답 본문 없음"
                            
                            val contentType = response.headers()["Content-Type"] ?: "Content-Type 헤더 없음"
                            val contentLength = response.headers()["Content-Length"] ?: "Content-Length 헤더 없음"
                            
                            // 상세 로그 출력
                            Log.e("LoginViewModel", "=== HTTP 에러 응답 상세 정보 ===")
                            Log.e("LoginViewModel", "HTTP 상태 코드: $responseCode")
                            Log.e("LoginViewModel", "Content-Type: $contentType")
                            Log.e("LoginViewModel", "Content-Length: $contentLength")
                            Log.e("LoginViewModel", "응답 본문 길이: ${errorBodyString.length} bytes")
                            Log.e("LoginViewModel", "응답 본문 내용 (처음 500자): ${errorBodyString.take(500)}")
                            Log.e("LoginViewModel", "응답 본문이 비어있는가: ${errorBodyString.isEmpty()}")
                            Log.e("LoginViewModel", "응답 본문이 HTML인가: ${errorBodyString.trimStart().startsWith("<")}")
                            Log.e("LoginViewModel", "응답 본문이 JSON인가: ${errorBodyString.trimStart().startsWith("{") || errorBodyString.trimStart().startsWith("[")}")
                            Log.e("LoginViewModel", "모든 응답 헤더: ${response.headers()}")
                            
                            val errorMessage = when (responseCode) {
                                401 -> "인증 실패: 카카오 토큰이 유효하지 않습니다."
                                403 -> "접근 거부: 권한이 없습니다."
                                404 -> "요청한 리소스를 찾을 수 없습니다.\n\n확인: API 엔드포인트가 올바른지 확인하세요."
                                500 -> "서버 오류가 발생했습니다. 잠시 후 다시 시도해주세요."
                                503 -> "서비스를 사용할 수 없습니다. 잠시 후 다시 시도해주세요."
                                else -> "로그인 실패 (코드: $responseCode)"
                            }
                            
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                error = errorMessage
                            )
                        }
                    } catch (e: HttpException) {
                        // Retrofit의 HTTP 예외 - 상세 정보 수집
                        val responseCode = e.code()
                        val errorBodyString = try {
                            val errorBody: ResponseBody? = e.response()?.errorBody()
                            if (errorBody != null) {
                                val source = errorBody.source()
                                source.request(Long.MAX_VALUE)
                                val buffer = source.buffer
                                buffer.clone().readUtf8()
                            } else {
                                "응답 본문 없음"
                            }
                        } catch (ex: Exception) {
                            "에러 본문 읽기 실패: ${ex.message}"
                        }
                        
                        val contentType = e.response()?.headers()?.get("Content-Type") ?: "Content-Type 헤더 없음"
                        
                        // 상세 로그 출력
                        Log.e("LoginViewModel", "=== HttpException 상세 정보 ===")
                        Log.e("LoginViewModel", "HTTP 상태 코드: $responseCode")
                        Log.e("LoginViewModel", "Content-Type: $contentType")
                        Log.e("LoginViewModel", "응답 본문 길이: ${errorBodyString.length} bytes")
                        Log.e("LoginViewModel", "응답 본문 내용 (처음 500자): ${errorBodyString.take(500)}")
                        Log.e("LoginViewModel", "응답 본문이 비어있는가: ${errorBodyString.isEmpty()}")
                        Log.e("LoginViewModel", "응답 본문이 HTML인가: ${errorBodyString.trimStart().startsWith("<")}")
                        Log.e("LoginViewModel", "응답 본문이 JSON인가: ${errorBodyString.trimStart().startsWith("{") || errorBodyString.trimStart().startsWith("[")}")
                        Log.e("LoginViewModel", "예외 메시지: ${e.message}")
                        Log.e("LoginViewModel", "예외 스택 트레이스:", e)
                        
                        val errorMessage = when (responseCode) {
                            401 -> "인증 실패: 카카오 토큰이 유효하지 않습니다."
                            403 -> "접근 거부: 권한이 없습니다."
                            404 -> "요청한 리소스를 찾을 수 없습니다.\n\n확인: API 엔드포인트가 올바른지 확인하세요."
                            500, 502, 503 -> "서버 오류가 발생했습니다. 잠시 후 다시 시도해주세요."
                            else -> "서버 오류 (코드: $responseCode)"
                        }
                        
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
                    } catch (e: JsonSyntaxException) {
                        // JSON 파싱 오류 - 상세 정보 수집
                        Log.e("LoginViewModel", "=== JSON 파싱 오류 상세 정보 ===")
                        Log.e("LoginViewModel", "예외 타입: ${e.javaClass.name}")
                        Log.e("LoginViewModel", "예외 메시지: ${e.message}")
                        Log.e("LoginViewModel", "예외 원인: ${e.cause?.message}")
                        Log.e("LoginViewModel", "스택 트레이스:")
                        e.printStackTrace()
                        
                        // 원인 예외가 MalformedJsonException인지 확인
                        val isMalformedJson = e.cause?.javaClass?.simpleName == "MalformedJsonException" 
                                || e.message?.contains("malformed", ignoreCase = true) == true
                        
                        Log.e("LoginViewModel", "MalformedJsonException인가: $isMalformedJson")
                        Log.e("LoginViewModel", "이 오류는 서버가 빈 응답이나 잘못된 형식의 응답을 보냈을 때 발생합니다.")
                        
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = "서버 응답 형식 오류가 발생했습니다.\n\n가능한 원인:\n• 서버가 빈 응답을 반환\n• 서버가 HTML 페이지를 반환 (404 등)\n• 서버가 JSON이 아닌 다른 형식을 반환\n\n로그를 확인하여 상세 정보를 확인하세요."
                        )
                    } catch (e: IOException) {
                        // MalformedJsonException인지 확인
                        if (e is com.google.gson.stream.MalformedJsonException) {
                            Log.e("LoginViewModel", "=== MalformedJsonException 상세 정보 ===")
                            Log.e("LoginViewModel", "예외 타입: ${e.javaClass.name}")
                            Log.e("LoginViewModel", "예외 메시지: ${e.message}")
                            Log.e("LoginViewModel", "스택 트레이스:")
                            e.printStackTrace()
                            
                            Log.e("LoginViewModel", "⚠️ 서버가 빈 응답이나 잘못된 형식의 JSON을 반환했습니다.")
                            Log.e("LoginViewModel", "⚠️ OkHttp 로그에서 실제 서버 응답 본문을 확인하세요.")
                            Log.e("LoginViewModel", "⚠️ 로그캣 필터: 'OkHttp' 태그로 검색하세요.")
                            
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                error = "서버 응답 형식 오류가 발생했습니다.\n\n가능한 원인:\n• 서버가 빈 응답을 반환\n• 서버가 HTML 페이지를 반환 (404 등)\n• 서버가 JSON이 아닌 다른 형식을 반환\n\n로그를 확인하여 상세 정보를 확인하세요."
                            )
                        } else {
                            Log.e("LoginViewModel", "네트워크 IO 예외", e)
                            Log.e("LoginViewModel", "예외 타입: ${e.javaClass.name}")
                            Log.e("LoginViewModel", "예외 메시지: ${e.message}")
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                error = "네트워크 오류가 발생했습니다. 인터넷 연결을 확인해주세요."
                            )
                        }
                    } catch (e: Exception) {
                        // 예상치 못한 예외 - 최대한 상세한 정보 수집
                        Log.e("LoginViewModel", "=== 예상치 못한 예외 상세 정보 ===")
                        Log.e("LoginViewModel", "예외 타입: ${e.javaClass.name}")
                        Log.e("LoginViewModel", "예외 메시지: ${e.message}")
                        Log.e("LoginViewModel", "예외 원인: ${e.cause?.javaClass?.name} - ${e.cause?.message}")
                        Log.e("LoginViewModel", "스택 트레이스:")
                        e.printStackTrace()
                        
                        // MalformedJsonException인지 확인 (IOException으로 감싸진 경우)
                        val rootCause = e.cause
                        if (rootCause is com.google.gson.stream.MalformedJsonException) {
                            Log.e("LoginViewModel", "근본 원인: MalformedJsonException")
                            Log.e("LoginViewModel", "서버가 빈 응답이나 잘못된 형식의 JSON을 반환했습니다.")
                        }
                        
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = "로그인 중 오류가 발생했습니다.\n\n예외 타입: ${e.javaClass.simpleName}\n메시지: ${e.message ?: "알 수 없는 오류"}\n\n로그를 확인하여 상세 정보를 확인하세요."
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

