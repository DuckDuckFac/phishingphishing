package com.sajaguys.phishing.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext

/**
 * 앱 설정을 관리하는 클래스
 * DataStore를 사용해서 설정 값을 저장/로드
 */
@Singleton
class SettingsManager @Inject constructor(
    @ApplicationContext private val appContext: Context
) {
    companion object {
        // DataStore 인스턴스 생성 (외부에서도 사용 가능하도록 internal)
        internal val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore("settings")
        
        // 설정 키 정의 (외부에서도 사용 가능하도록 internal)
        internal val VOICE_PHISHING_DETECTION_ENABLED_KEY = booleanPreferencesKey("voice_phishing_detection_enabled")
    }
    
    private val dataStore: DataStore<Preferences> = appContext.settingsDataStore
    
    /**
     * 보이스 피싱 탐지 활성화 여부 저장
     */
    suspend fun setVoicePhishingDetectionEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[VOICE_PHISHING_DETECTION_ENABLED_KEY] = enabled
        }
    }
    
    /**
     * 보이스 피싱 탐지 활성화 여부 로드 (Flow 형태)
     */
    val isVoicePhishingDetectionEnabled: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[VOICE_PHISHING_DETECTION_ENABLED_KEY] ?: true // 기본값: true
    }
    
    /**
     * 보이스 피싱 탐지 활성화 여부 한번만 읽기 (비동기)
     */
    suspend fun getVoicePhishingDetectionEnabled(): Boolean {
        return dataStore.data.map { it[VOICE_PHISHING_DETECTION_ENABLED_KEY] ?: true }.first()
    }
}

