package com.sajaguys.phishing.platform.onnx.di

import android.content.Context
import com.sajaguys.phishing.core.domain.phishing.EvaluatePhishingUseCase
import com.sajaguys.phishing.platform.onnx.OnnxEvaluatePhishingUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object OnnxModule {
    @Provides
    @Singleton
    fun provideEvaluatePhishingUseCase(
        @ApplicationContext context: Context
    ): EvaluatePhishingUseCase = OnnxEvaluatePhishingUseCase(context)
}




