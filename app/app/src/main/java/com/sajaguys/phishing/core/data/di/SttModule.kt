package com.sajaguys.phishing.core.data.di

import com.sajaguys.phishing.core.data.repository.SttRepositoryImpl
import com.sajaguys.phishing.core.domain.repository.SttRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * STT 관련 의존성 주입 모듈
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SttModule {
    
    @Binds
    @Singleton
    abstract fun bindSttRepository(
        sttRepositoryImpl: SttRepositoryImpl
    ): SttRepository
}



