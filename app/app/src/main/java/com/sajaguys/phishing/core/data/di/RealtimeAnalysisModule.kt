package com.sajaguys.phishing.core.data.di

import com.sajaguys.phishing.core.data.repository.RealtimeAnalysisRepositoryImpl
import com.sajaguys.phishing.core.domain.repository.RealtimeAnalysisRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 실시간 분석 모듈
 * Repository 구현체를 DI 컨테이너에 등록
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RealtimeAnalysisModule {
    
    @Binds
    @Singleton
    abstract fun bindRealtimeAnalysisRepository(
        impl: RealtimeAnalysisRepositoryImpl
    ): RealtimeAnalysisRepository
}












