package com.sajaguys.phishing.core.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.core.session.viewmodel.SessionViewModel

/**
 * 세션 상태를 관찰하는 Composable 함수
 */
@Composable
fun rememberSessionState(): SessionState {
    val viewModel: SessionViewModel = hiltViewModel()
    val state by viewModel.sessionManager.state.collectAsState()
    return state
}

