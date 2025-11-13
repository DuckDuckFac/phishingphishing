package com.sajaguys.phishing.feature.auth.ui.screen

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.auth.ui.viewmodel.LoginViewModel

@Composable
fun LoginRoute(
    onSuccess: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel()
) {
    LoginScreen(
        onKakaoLogin = {
            viewModel.loginWithKakao(onSuccess)
        },
        viewModel = viewModel
    )
}

