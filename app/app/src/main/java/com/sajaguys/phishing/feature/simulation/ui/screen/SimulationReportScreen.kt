package com.sajaguys.phishing.feature.simulation.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.simulation.viewmodel.SimulationReportViewModel
import com.sajaguys.phishing.ui.theme.BlueNormal
import com.sajaguys.phishing.ui.theme.RedLight
import com.sajaguys.phishing.ui.theme.RedNormal

/**
 * 시뮬레이션 리포트 화면
 * Route 함수
 */
@Composable
fun SimulationReportRoute(
    sessionId: String,
    onBackClick: () -> Unit,
    onComplete: () -> Unit,
    viewModel: SimulationReportViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    
    // 리포트 로드
    LaunchedEffect(sessionId) {
        viewModel.loadReport(sessionId)
    }
    
    // 에러 처리
    LaunchedEffect(Unit) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is com.sajaguys.phishing.feature.simulation.state.SimulationReportUiEffect.ShowError -> {
                    snackbarHostState.showSnackbar(effect.message)
                }
            }
        }
    }
    
    SimulationReportScreen(
        uiState = uiState,
        onBackClick = onBackClick,
        onComplete = onComplete,
        snackbarHostState = snackbarHostState
    )
}

/**
 * 시뮬레이션 리포트 화면
 * Screen 함수
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimulationReportScreen(
    uiState: com.sajaguys.phishing.feature.simulation.state.SimulationReportUiState,
    onBackClick: () -> Unit,
    onComplete: () -> Unit,
    snackbarHostState: SnackbarHostState
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        "시뮬레이션 결과",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "뒤로 가기"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFF5F5F5))
        ) {
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                uiState.error != null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "리포트를 불러올 수 없습니다",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = uiState.error,
                                fontSize = 14.sp,
                                color = Color.Gray
                            )
                        }
                    }
                }
                uiState.report != null -> {
                    ReportContent(
                        report = uiState.report,
                        onComplete = onComplete
                    )
                }
            }
        }
    }
}

@Composable
fun ReportContent(
    report: com.sajaguys.phishing.data.model.SimulationReportResponse,
    onComplete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 결과 카드
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "시뮬레이션 결과",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                
                // 점수 표시
                report.score?.let { score ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "점수",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${score}점",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = BlueNormal
                        )
                    }
                }
                
                Divider()
                
                // 결과
                report.result?.let { result ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "결과",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = result,
                            fontSize = 14.sp,
                            color = Color.Gray
                        )
                    }
                }
            }
        }
        
        // 피드백 카드
        report.feedback?.let { feedback ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.White
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "피드백",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = feedback,
                        fontSize = 14.sp,
                        color = Color.Gray,
                        lineHeight = 20.sp
                    )
                }
            }
        }
        
        // 교육 콘텐츠 카드
        report.educationalContent?.let { educationalContent ->
            if (educationalContent.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color.White
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Text(
                            text = "교육 콘텐츠",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        
                        // 요약
                        educationalContent["summary"]?.let { summary ->
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "요약",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BlueNormal
                                )
                                Text(
                                    text = summary.toString(),
                                    fontSize = 14.sp,
                                    color = Color.Gray,
                                    lineHeight = 22.sp
                                )
                            }
                        }
                        
                        // 보이스피싱 패턴
                        educationalContent["warning_signs"]?.let { warningSigns ->
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "보이스피싱 패턴",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BlueNormal
                                )
                                Text(
                                    text = warningSigns.toString(),
                                    fontSize = 14.sp,
                                    color = Color.Gray,
                                    lineHeight = 22.sp
                                )
                            }
                        }
                        
                        // 대응 방법
                        educationalContent["how_to_respond"]?.let { howToRespond ->
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "대응 방법",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BlueNormal
                                )
                                Text(
                                    text = howToRespond.toString(),
                                    fontSize = 14.sp,
                                    color = Color.Gray,
                                    lineHeight = 22.sp
                                )
                            }
                        }
                    }
                }
            }
        }
        
        // 완료하기 버튼
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onComplete,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = BlueNormal
            )
        ) {
            Text(
                text = "완료하기",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

