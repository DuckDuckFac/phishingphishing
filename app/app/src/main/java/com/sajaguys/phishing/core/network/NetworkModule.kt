package com.sajaguys.phishing.core.network

import com.sajaguys.phishing.BuildConfig
import com.sajaguys.phishing.data.api.AuthApiService
import com.sajaguys.phishing.data.api.CallAnalysisApiService
import com.sajaguys.phishing.data.api.SimulationApiService
import com.sajaguys.phishing.data.repository.AuthRepository
import com.sajaguys.phishing.data.repository.SimulationRepository
import com.sajaguys.phishing.core.data.repository.CallAnalysisRepositoryImpl
import com.sajaguys.phishing.core.domain.repository.CallAnalysisRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * 네트워크 요청 실패 시 자동 재시도하는 인터셉터
 */
class RetryInterceptor(
    private val maxRetries: Int = 3,
    private val retryDelayMs: Long = 1000L
) : Interceptor {
    
    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var response: Response? = null
        var lastException: IOException? = null
        
        // 최대 재시도 횟수만큼 시도
        for (attempt in 1..maxRetries) {
            try {
                response = chain.proceed(request)
                
                // 성공한 경우 응답 반환
                if (response.isSuccessful) {
                    return response
                }
                
                // 5xx 서버 오류인 경우 재시도
                if (response.code in 500..599 && attempt < maxRetries) {
                    response.close()
                    Thread.sleep(retryDelayMs * attempt) // 지수 백오프
                    continue
                }
                
                // 다른 오류는 즉시 반환
                return response
                
            } catch (e: SocketTimeoutException) {
                lastException = e
                // 타임아웃인 경우 재시도
                if (attempt < maxRetries) {
                    try {
                        Thread.sleep(retryDelayMs * attempt) // 지수 백오프
                    } catch (ie: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw IOException("재시도 중 인터럽트", ie)
                    }
                    continue
                } else {
                    throw e
                }
            } catch (e: IOException) {
                lastException = e
                // 네트워크 오류인 경우 재시도
                if (attempt < maxRetries && isRetryable(e)) {
                    try {
                        Thread.sleep(retryDelayMs * attempt) // 지수 백오프
                    } catch (ie: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw IOException("재시도 중 인터럽트", ie)
                    }
                    continue
                } else {
                    throw e
                }
            }
        }
        
        // 모든 재시도 실패 시 마지막 예외 던지기
        throw lastException ?: IOException("요청 실패")
    }
    
    /**
     * 재시도 가능한 예외인지 확인
     */
    private fun isRetryable(e: IOException): Boolean {
        return e is SocketTimeoutException ||
                e.message?.contains("timeout", ignoreCase = true) == true ||
                e.message?.contains("connection", ignoreCase = true) == true
    }
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    
    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
        
        // 재시도 인터셉터 추가
        val retryInterceptor = RetryInterceptor(
            maxRetries = 3, // 최대 3번 재시도
            retryDelayMs = 1000L // 1초, 2초, 3초 간격으로 재시도
        )
        
        return OkHttpClient.Builder()
            .addInterceptor(retryInterceptor) // 재시도 인터셉터를 먼저 추가
            .addInterceptor(loggingInterceptor)
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS) // 연결 타임아웃: 15초 (재시도 포함)
            .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS) // 읽기 타임아웃: 20초
            .writeTimeout(20, java.util.concurrent.TimeUnit.SECONDS) // 쓰기 타임아웃: 20초
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
    
    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }
    
    @Provides
    @Singleton
    fun provideAuthApiService(retrofit: Retrofit): AuthApiService {
        return retrofit.create(AuthApiService::class.java)
    }
    
    @Provides
    @Singleton
    fun provideAuthRepository(apiService: AuthApiService): AuthRepository {
        return AuthRepository(apiService)
    }
    
    @Provides
    @Singleton
    fun provideSimulationApiService(retrofit: Retrofit): SimulationApiService {
        return retrofit.create(SimulationApiService::class.java)
    }
    
    @Provides
    @Singleton
    fun provideSimulationRepository(apiService: SimulationApiService): SimulationRepository {
        return SimulationRepository(apiService)
    }
    
    @Provides
    @Singleton
    fun provideCallAnalysisApiService(retrofit: Retrofit): CallAnalysisApiService {
        return retrofit.create(CallAnalysisApiService::class.java)
    }
    
    @Provides
    @Singleton
    fun provideCallAnalysisRepository(
        apiService: CallAnalysisApiService
    ): CallAnalysisRepository {
        return CallAnalysisRepositoryImpl(apiService)
    }
}

