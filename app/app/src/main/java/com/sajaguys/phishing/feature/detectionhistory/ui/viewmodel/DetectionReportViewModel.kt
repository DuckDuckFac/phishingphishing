package com.sajaguys.phishing.feature.detectionhistory.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.core.data.local.entity.CallRecordEntity
import com.sajaguys.phishing.core.domain.repository.CallRecordRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DetectionReportViewModel @Inject constructor(
    private val callRecordRepository: CallRecordRepository
) : ViewModel() {
    
    private val _uiState = MutableStateFlow<DetectionReportUiState>(DetectionReportUiState.Loading)
    val uiState: StateFlow<DetectionReportUiState> = _uiState.asStateFlow()
    
    fun loadCallRecord(recordId: String) {
        viewModelScope.launch {
            try {
                val id = recordId.toLongOrNull()
                if (id == null) {
                    _uiState.value = DetectionReportUiState.Error("잘못된 ID입니다")
                    return@launch
                }
                
                val record = callRecordRepository.getCallRecordById(id)
                if (record != null) {
                    _uiState.value = DetectionReportUiState.Success(record)
                } else {
                    _uiState.value = DetectionReportUiState.Error("통화 기록을 찾을 수 없습니다")
                }
            } catch (e: Exception) {
                android.util.Log.e("DetectionReportViewModel", "통화 기록 조회 실패", e)
                _uiState.value = DetectionReportUiState.Error("데이터를 불러오는데 실패했습니다")
            }
        }
    }
}

sealed class DetectionReportUiState {
    object Loading : DetectionReportUiState()
    data class Success(val record: CallRecordEntity) : DetectionReportUiState()
    data class Error(val message: String) : DetectionReportUiState()
}

