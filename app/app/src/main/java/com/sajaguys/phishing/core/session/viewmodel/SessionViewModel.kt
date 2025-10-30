package com.sajaguys.phishing.core.session.viewmodel

import androidx.lifecycle.ViewModel
import com.sajaguys.phishing.core.session.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SessionViewModel @Inject constructor(
    val sessionManager: SessionManager
) : ViewModel()

