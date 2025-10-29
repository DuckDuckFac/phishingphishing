package com.sajaguys.phishing.feature.phishing.di

import android.content.Context
import androidx.room.Room
import com.sajaguys.phishing.core.data.local.db.AppDatabase
import com.sajaguys.phishing.core.data.ml.PhishingOrtRunner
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
    
    @Provides
    @Singleton
    fun providePhishingOrtRunner(): PhishingOrtRunner {
        return PhishingOrtRunner()
    }
    
    @Provides
    @Singleton
    fun provideTranscriptionRepository(
        database: AppDatabase
    ): TranscriptionRepository {
        return TranscriptionRepositoryImpl(database)
    }
    
    @Provides
    @Singleton
    fun providePhishingDetectionRepository(
        ortRunner: PhishingOrtRunner
    ): PhishingDetectionRepository {
        return PhishingDetectionRepositoryImpl(ortRunner)
    }
}
