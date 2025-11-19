package com.sajaguys.phishing.platform.call

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Compose 등 Hilt가 직접 주입할 수 없는 위치에서 CallAnalyzer를 가져오기 위한 EntryPoint
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface CallAnalyzerEntryPoint {
    fun callAnalyzer(): CallAnalyzer
}

