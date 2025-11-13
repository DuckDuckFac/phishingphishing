package com.sajaguys.phishing.auth

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * JWT 토큰을 관리하는 클래스
 * DataStore를 사용해서 토큰을 저장/로드/삭제
 */
@Singleton
class TokenManager @Inject constructor(
    @ApplicationContext context: Context
) {
    
    companion object {
        // DataStore 인스턴스 생성
        private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("tokens")
        
        // 토큰 키 정의
        private val ACCESS_TOKEN_KEY = stringPreferencesKey("access_token")
        private val REFRESH_TOKEN_KEY = stringPreferencesKey("refresh_token")
    }
    
    private val dataStore: DataStore<Preferences> = context.dataStore
    
    /**
     * Access Token 저장
     */
    suspend fun saveAccessToken(token: String) {
        dataStore.edit { preferences ->
            preferences[ACCESS_TOKEN_KEY] = token
        }
    }
    
    /**
     * Refresh Token 저장
     */
    suspend fun saveRefreshToken(token: String) {
        dataStore.edit { preferences ->
            preferences[REFRESH_TOKEN_KEY] = token
        }
    }
    
    /**
     * Access Token 로드 (Flow 형태)
     */
    val accessToken: Flow<String?> = dataStore.data.map { preferences ->
        preferences[ACCESS_TOKEN_KEY]
    }
    
    /**
     * Refresh Token 로드 (Flow 형태)
     */
    val refreshToken: Flow<String?> = dataStore.data.map { preferences ->
        preferences[REFRESH_TOKEN_KEY]
    }
    
    /**
     * Access Token 한번만 읽기 (비동기)
     */
    suspend fun getAccessToken(): String? {
        return dataStore.data.map { it[ACCESS_TOKEN_KEY] }.first()
    }
    
    /**
     * Refresh Token 한번만 읽기 (비동기)
     */
    suspend fun getRefreshToken(): String? {
        return dataStore.data.map { it[REFRESH_TOKEN_KEY] }.first()
    }
    
    /**
     * 모든 토큰 삭제 (로그아웃 시 사용)
     */
    suspend fun clearTokens() {
        dataStore.edit { preferences ->
            preferences.remove(ACCESS_TOKEN_KEY)
            preferences.remove(REFRESH_TOKEN_KEY)
        }
    }
}