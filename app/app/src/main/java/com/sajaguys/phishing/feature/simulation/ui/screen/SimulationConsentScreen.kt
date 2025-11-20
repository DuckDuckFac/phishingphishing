package com.sajaguys.phishing.feature.simulation.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.simulation.viewmodel.SimulationConsentViewModel
import com.sajaguys.phishing.ui.theme.BlueNormal

/**
 * 시뮬레이션 카테고리 선택 화면
 * Route 함수
 */
@Composable
fun SimulationConsentRoute(
    onStartSimulation: (String, String, String) -> Unit, // sessionId, openingLines, scenarioTitle를 받음
    onBackClick: () -> Unit
) {
    SimulationConsentScreen(
        onStartSimulation = onStartSimulation,
        onBackClick = onBackClick
    )
}

/**
 * 시뮬레이션 카테고리 선택 화면
 * Screen 함수
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimulationConsentScreen(
    onStartSimulation: (String, String, String) -> Unit, // sessionId, openingLines, scenarioTitle
    onBackClick: () -> Unit,
    viewModel: SimulationConsentViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        "시뮬레이션 유형 선택",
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
        }
    ) { paddingValues ->
        SimulationConsentContent(
            uiState = uiState,
            onScenarioClick = { scenario ->
                viewModel.selectScenario(scenario)
                viewModel.startSimulation(
                    scenarioId = scenario.id,
                    onSuccess = { sessionId, openingLines ->
                        // 다이얼로그에서 확인 버튼을 누르면 호출됨
                    },
                    onError = { error ->
                        // 에러는 UI 상태에 저장되어 표시됨
                    }
                )
            },
            onRetry = { viewModel.retryLoadScenarios() },
            modifier = Modifier.padding(paddingValues)
        )
        
        // 사용자 프로필 다이얼로그
        uiState.userProfile?.let { userProfile ->
            if (uiState.showUserProfileDialog) {
                UserProfileDialog(
                    userProfile = userProfile,
                    onConfirm = {
                        viewModel.confirmUserProfileAndStart { sessionId, openingLines, scenarioTitle ->
                            onStartSimulation(sessionId, openingLines, scenarioTitle)
                        }
                    },
                    onDismiss = {
                        viewModel.dismissUserProfileDialog()
                    }
                )
            }
        }
    }
}

/**
 * 시뮬레이션 카테고리 선택 화면
 * Content 함수
 */
@Composable
fun SimulationConsentContent(
    uiState: com.sajaguys.phishing.feature.simulation.viewmodel.SimulationConsentUiState,
    onScenarioClick: (com.sajaguys.phishing.data.model.ScenarioItem) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        when {
            uiState.isLoading -> {
                // 로딩 중
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            
            uiState.error != null -> {
                // 에러 표시
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = uiState.error,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 16.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BlueNormal
                        )
                    ) {
                        Text("다시 시도")
                    }
                }
            }
            
            uiState.startError != null -> {
                // 시뮬레이션 시작 에러 표시
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = uiState.startError,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 16.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            
            uiState.scenarios.isEmpty() -> {
                // 시나리오 없음
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "사용 가능한 시나리오가 없습니다",
                        fontSize = 16.sp,
                        color = Color.Gray
                    )
                }
            }
            
            else -> {
                // 시나리오 목록 표시 (스크롤 가능)
                // 같은 제목을 가진 항목 중복 제거 (v2 우선, 없으면 v1)
                val uniqueScenarios = uiState.scenarios
                    .groupBy { it.title }
                    .mapValues { (_, scenarios) ->
                        // 같은 제목을 가진 항목 중 v2가 있으면 v2, 없으면 첫 번째 항목
                        scenarios.firstOrNull { it.id.contains("_v2") } 
                            ?: scenarios.firstOrNull { it.id.contains("_v1") }
                            ?: scenarios.first()
                    }
                    .values
                    .toList()
                // 활성화된 항목(soon으로 시작하지 않는 것)이 먼저 오도록 정렬
                val sortedScenarios = uniqueScenarios.sortedBy { it.id.startsWith("soon") }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(sortedScenarios) { scenario ->
                        val isSoon = scenario.id.startsWith("soon")
                        SimulationCategoryCard(
                            scenarioId = scenario.id,
                            title = scenario.title,
                            summary = scenario.summary,
                            icon = getIconForScenario(scenario),
                            isEnabled = !uiState.isStarting && !isSoon,
                            isLoading = uiState.isStarting && uiState.selectedScenario?.id == scenario.id,
                            isSoon = isSoon,
                            onClick = { onScenarioClick(scenario) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

/**
 * 시나리오에 따라 아이콘 반환
 */
private fun getIconForScenario(scenario: com.sajaguys.phishing.data.model.ScenarioItem): androidx.compose.ui.graphics.vector.ImageVector {
    // 시나리오 ID와 제목에 따라 아이콘 결정
    return when {
        // 검찰/수사기관
        scenario.id.contains("agency") || scenario.title.contains("검찰") || scenario.title.contains("수사관") -> Icons.Default.Gavel
        // 은행
        scenario.id.contains("bank") || scenario.title.contains("은행") -> Icons.Default.AccountBalance
        // 카드 관련
        scenario.id.contains("card") || scenario.title.contains("카드") -> Icons.Default.CreditCard
        // 배송 관련
        scenario.id.contains("delivery") || scenario.title.contains("배송") -> Icons.Default.LocalShipping
        // 가족 사칭
        scenario.id.contains("family") || scenario.title.contains("가족") -> Icons.Default.People
        // 딥보이스피싱
        scenario.id.contains("deepvoice") || scenario.title.contains("딥보이스") -> Icons.Default.People
        // 기본값 (기관 사칭)
        else -> Icons.Default.AccountBalance
    }
}

@Composable
private fun SimulationCategoryCard(
    scenarioId: String,
    title: String,
    summary: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isEnabled: Boolean,
    isLoading: Boolean = false,
    isSoon: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardColor = if (isEnabled) Color.White else Color(0xFFF5F5F5)
    val iconColor = if (isEnabled) Color.Black else Color(0xFF9E9E9E)
    val textColor = if (isEnabled) Color.Black else Color(0xFF9E9E9E)
    val buttonColor = if (isSoon) Color(0xFF9E9E9E) else if (isEnabled) BlueNormal else Color(0xFF9E9E9E)
    val buttonText = if (isSoon) "준비중입니다." else "체험 시작하기"
    
    Card(
        modifier = modifier
            .clickable(enabled = isEnabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = cardColor
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isEnabled) 4.dp else 2.dp
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 아이콘
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconColor,
                modifier = Modifier.size(64.dp)
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // 제목
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
            
            // 요약
            if (summary.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = summary,
                    fontSize = 14.sp,
                    color = textColor.copy(alpha = 0.7f),
                    lineHeight = 20.sp
                )
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // 체험 시작하기 버튼
            Button(
                onClick = onClick,
                enabled = isEnabled && !isLoading && !isSoon,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = buttonColor,
                    disabledContainerColor = Color(0xFF9E9E9E)
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = buttonText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

/**
 * 사용자 프로필 정보를 표시하는 다이얼로그
 */
@Composable
fun UserProfileDialog(
    userProfile: Map<String, String>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "현재 체험자의 정보입니다",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 이름
                userProfile["name"]?.let { name ->
                    ProfileInfoRow(label = "이름", value = name)
                }
                
                // 성별
                userProfile["gender"]?.let { gender ->
                    ProfileInfoRow(label = "성별", value = gender)
                }
                
                // 연령대
                userProfile["age"]?.let { age ->
                    ProfileInfoRow(label = "연령대", value = age)
                }
                
                // 주민번호
                userProfile["ssn"]?.let { ssn ->
                    ProfileInfoRow(label = "주민번호", value = ssn)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = BlueNormal
                )
            ) {
                Text("확인")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        },
        containerColor = Color.White,
        shape = RoundedCornerShape(16.dp)
    )
}

/**
 * 프로필 정보 행 컴포넌트
 */
@Composable
private fun ProfileInfoRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = Color.Gray
        )
        Text(
            text = value,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black
        )
    }
}

