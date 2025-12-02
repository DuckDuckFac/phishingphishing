package com.sajaguys.phishing.core.domain.phishing

fun interface EvaluatePhishingUseCase {
    suspend operator fun invoke(transcript: String): PhishingResult
}




