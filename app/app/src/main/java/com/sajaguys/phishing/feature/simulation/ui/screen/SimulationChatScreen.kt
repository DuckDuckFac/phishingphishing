package com.sajaguys.phishing.feature.simulation.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.simulation.state.SimulationUiEffect
import com.sajaguys.phishing.feature.simulation.state.SimulationUiEvent
import com.sajaguys.phishing.feature.simulation.ui.component.ChatBubble
import com.sajaguys.phishing.feature.simulation.ui.component.ChatInputField
import com.sajaguys.phishing.feature.simulation.ui.component.DateDivider
import com.sajaguys.phishing.feature.simulation.ui.component.TypingBubble
import com.sajaguys.phishing.data.model.Checkpoint
import com.sajaguys.phishing.feature.simulation.viewmodel.SimulationViewModel
import com.sajaguys.phishing.ui.theme.BlueNormal
import com.sajaguys.phishing.ui.theme.RedLight
import com.sajaguys.phishing.ui.theme.RedNormal
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * 시뮬레이션 채팅 화면
 * Route 함수
 */
@Composable
fun SimulationChatRoute(
    sessionId: String,
    openingLines: String,
    scenarioTitle: String,
    onBackClick: () -> Unit,
    onNavigateToReport: (String) -> Unit,
    viewModel: SimulationViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    
    // 초기 시작 - opening_lines를 첫 메시지로 표시
    LaunchedEffect(sessionId, openingLines) {
        viewModel.onEvent(SimulationUiEvent.StartSimulationWithOpeningLines(sessionId, openingLines))
    }
    
    // UiEffect 처리
    LaunchedEffect(Unit) {
        viewModel.uiEffect.collectLatest { effect ->
            when (effect) {
                is SimulationUiEffect.ShowError -> {
                    snackbarHostState.showSnackbar(effect.message)
                }
                is SimulationUiEffect.ScrollToBottom -> {
                    coroutineScope.launch {
                        if (uiState.messages.isNotEmpty()) {
                            listState.animateScrollToItem(uiState.messages.size)
                        }
                    }
                }
                is SimulationUiEffect.FocusInput -> {
                    // 입력창 포커스 처리 (필요시)
                }
                is SimulationUiEffect.NavigateToReport -> {
                    onNavigateToReport(effect.sessionId)
                }
            }
        }
    }
    
    SimulationChatScreen(
        uiState = uiState,
        scenarioTitle = scenarioTitle,
        onEvent = viewModel::onEvent,
        onBackClick = onBackClick,
        snackbarHostState = snackbarHostState,
        listState = listState
    )
}

/**
 * 시뮬레이션 채팅 화면
 * Screen 함수
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimulationChatScreen(
    uiState: com.sajaguys.phishing.feature.simulation.state.SimulationUiState,
    scenarioTitle: String,
    onEvent: (SimulationUiEvent) -> Unit,
    onBackClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
    listState: androidx.compose.foundation.lazy.LazyListState
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Column {
                        Text(
                            "보이스피싱 시뮬레이션",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            scenarioTitle.ifEmpty { "의심스러운 요구를 거절하는 연습을 하세요" },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "뒤로 가기"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onEvent(SimulationUiEvent.ResetConversation) }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "대화 초기화"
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
        SimulationChatContent(
            uiState = uiState,
            onEvent = onEvent,
            listState = listState,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(paddingValues)
                .padding(top = 8.dp)
        )
    }
}

/**
 * 시뮬레이션 채팅 화면
 * Content 함수
 */
@Composable
fun SimulationChatContent(
    uiState: com.sajaguys.phishing.feature.simulation.state.SimulationUiState,
    onEvent: (SimulationUiEvent) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    
    // 키보드가 열릴 때 최신 메시지로 스크롤
    val imeInsets = WindowInsets.ime
    val imeBottom = with(LocalDensity.current) {
        imeInsets.asPaddingValues().calculateBottomPadding().toPx().toInt()
    }
    
    LaunchedEffect(imeBottom) {
        if (imeBottom > 0 && uiState.messages.isNotEmpty()) {
            // 키보드가 열렸을 때
            coroutineScope.launch {
                kotlinx.coroutines.delay(150) // 키보드 애니메이션 대기
                listState.animateScrollToItem(uiState.messages.size - 1)
            }
        }
    }
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        // 경고 배너
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = RedLight
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "⚠️",
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = "이것은 시뮬레이션입니다. 실제 정보를 입력하지 마세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RedNormal,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        
        // 채팅 영역
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 25.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 날짜 구분선
                if (uiState.messages.isNotEmpty()) {
                    item {
                        DateDivider(date = uiState.messages.first().createdAt)
                    }
                }
                
                // 메시지 목록
                items(
                    items = uiState.messages,
                    key = { it.id }
                ) { message ->
                    ChatBubble(
                        text = message.text,
                        isUser = message.isUser,
                        timestamp = message.createdAt
                    )
                }
                
                // 타이핑 인디케이터
                if (uiState.isTyping) {
                    item {
                        TypingBubble(text = uiState.typingText)
                    }
                }
                
                // 로딩 인디케이터
                if (uiState.isLoading) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
        
        // 체크포인트 선택 옵션이 있으면 선택 옵션 표시, 없으면 입력 필드 표시
        if (uiState.checkpoint != null && uiState.checkpoint.choices.isNotEmpty()) {
            CheckpointChoiceOptions(
                checkpoint = uiState.checkpoint,
                onChoiceSelected = { checkpointId, choiceId ->
                    onEvent(SimulationUiEvent.SelectCheckpointChoice(checkpointId, choiceId))
                },
                enabled = !uiState.isLoading && !uiState.isTyping
            )
        } else {
            ChatInputField(
                value = uiState.inputText,
                onValueChange = { onEvent(SimulationUiEvent.UpdateInputText(it)) },
                onSend = { 
                    onEvent(SimulationUiEvent.SendMessage(uiState.inputText))
                },
                enabled = !uiState.isLoading && !uiState.isTyping && !uiState.inputLocked
            )
        }
    }
}

/**
 * 체크포인트 선택 옵션 컴포넌트
 */
@Composable
fun CheckpointChoiceOptions(
    checkpoint: Checkpoint,
    onChoiceSelected: (String, String) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.White,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            checkpoint.choices.forEach { choice ->
                Button(
                    onClick = {
                        if (enabled) {
                            onChoiceSelected(checkpoint.id, choice.id)
                        }
                    },
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlueNormal,
                        disabledContainerColor = Color(0xFF9E9E9E)
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = formatChoiceText(choice.label),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp
                    )
                }
            }
        }
    }
}

/**
 * 선택지 텍스트 포맷팅: ",", ".", "하거나" 뒤에 줄바꿈 추가
 */
private fun formatChoiceText(text: String): String {
    return text
        .replace(",", ",\n")
        .replace(".", ".\n")
        .replace("하거나", "하거나\n")
        .replace("\n\n", "\n") // 연속된 줄바꿈 제거
        .trim()
}

