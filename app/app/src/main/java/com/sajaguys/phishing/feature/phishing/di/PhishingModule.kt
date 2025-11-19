package com.sajaguys.phishing.feature.phishing.di

import android.content.Context
import androidx.room.Room
import com.sajaguys.phishing.core.data.local.db.AppDatabase
import com.sajaguys.phishing.core.data.ml.*
import com.sajaguys.phishing.core.data.repository.PhishingDetectionRepositoryImpl
import com.sajaguys.phishing.core.data.repository.TranscriptionRepositoryImpl
import com.sajaguys.phishing.core.domain.repository.PhishingDetectionRepository
import com.sajaguys.phishing.core.domain.repository.TranscriptionRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PhishingModule {
    
    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.getDatabase(context)
    }
    
    /**
     * TF-IDF 전처리기 제공
     */
    @Provides
    @Singleton
    fun provideTfidfPreprocessor(@ApplicationContext context: Context): TfidfPreprocessor {
        return TfidfPreprocessor(context)
    }
    
    /**
     * 1단계 모델 제공
     */
    @Provides
    @Singleton
    fun provideStage1Model(): Stage1Model {
        return Stage1Model()
    }
    
    /**
     * 2단계 모델 제공 (ONNX LLM)
     * 
     * ⚠️ 무거운 초기화는 실제 사용 시점에 IO 스레드에서 수행
     */
    @Provides
    @Singleton
    fun provideStage2Model(): Stage2Model {
        return Stage2Model()
        // init()은 호출하지 않음 - 지연 로딩
    }
    
    /**
     * 피싱 탐지 매니저 제공 및 초기화
     * ⚠️ 서버에서 모든 분석을 처리하므로 초기화하지 않음
     */
    @Provides
    @Singleton
    fun providePhishingDetectionManager(
        @ApplicationContext context: Context,
        stage1Model: Stage1Model,
        stage2Model: Stage2Model,
        tfidfPreprocessor: TfidfPreprocessor
    ): PhishingDetectionManager {
        val manager = PhishingDetectionManager(stage1Model, stage2Model, tfidfPreprocessor)
        // 초기화하지 않음 - 서버에서 모든 분석 처리
        // manager.init(context)
        return manager
    }
    
    /**
     * 레거시 PhishingOrtRunner 제공 (기존 코드 호환성을 위해 유지)
     */
    @Provides
    @Singleton
    fun providePhishingOrtRunner(@ApplicationContext context: Context): PhishingOrtRunner {
        val runner = PhishingOrtRunner()
        runner.init(context)
        return runner
    }
    
    @Provides
    @Singleton
    fun provideTranscriptionRepository(
        database: AppDatabase
    ): TranscriptionRepository {
        return TranscriptionRepositoryImpl(database)
    }
    
    /**
     * 피싱 탐지 Repository 제공
     */
    @Provides
    @Singleton
    fun providePhishingDetectionRepository(
        detectionManager: PhishingDetectionManager
    ): PhishingDetectionRepository {
        return PhishingDetectionRepositoryImpl(detectionManager)
    }
    
    /**
     * 통화 기록 Repository 제공
     */
    @Provides
    @Singleton
    fun provideCallRecordRepository(
        database: AppDatabase
    ): com.sajaguys.phishing.core.domain.repository.CallRecordRepository {
        return com.sajaguys.phishing.core.data.repository.CallRecordRepositoryImpl(database.callRecordDao())
    }
}
