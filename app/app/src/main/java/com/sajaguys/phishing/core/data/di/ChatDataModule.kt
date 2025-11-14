package com.sajaguys.phishing.core.data.di

import com.sajaguys.phishing.core.data.fake.FakeChatRepository
import com.sajaguys.phishing.core.domain.repository.ChatRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Chat Data 모듈
 * 향후 실제 API 연결 시 이 모듈에서 구현체만 교체
 */
@Module
@InstallIn(SingletonComponent::class)
object ChatDataModule {
    
    @Provides
    @Singleton
    fun provideChatRepository(): ChatRepository {
        // TODO: 실제 API 연동 시 ChatRepositoryImpl로 교체
        return FakeChatRepository()
    }
}

