package com.sajaguys.phishing.core.session

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * SessionManager 의존성 주입 모듈
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SessionManagerModule {
    
    @Binds
    @Singleton
    abstract fun bindSessionManager(
        sessionManagerImpl: SessionManagerImpl
    ): SessionManager
}

