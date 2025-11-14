package com.sajaguys.phishing.feature.simulation.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.simulation.state.SimulationUiEffect
import com.sajaguys.phishing.feature.simulation.state.SimulationUiEvent
import com.sajaguys.phishing.feature.simulation.ui.component.ChatBubble
import com.sajaguys.phishing.feature.simulation.ui.component.ChatInputField
import com.sajaguys.phishing.feature.simulation.ui.component.DateDivider
import com.sajaguys.phishing.feature.simulation.ui.component.TypingBubble
import com.sajaguys.phishing.feature.simulation.viewmodel.SimulationViewModel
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
    onBackClick: () -> Unit,
    viewModel: SimulationViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    
    // 초기 시작 - opening_lines를 첫 메시지로 표시
    LaunchedEffect(sessionId, openingLines) {
        viewModel.onEvent(SimulationUiEvent.StartSimulationWithOpeningLines(openingLines))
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
            }
        }
    }
    
    SimulationChatScreen(
        uiState = uiState,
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
                            "의심스러운 요구를 거절하는 연습을 하세요",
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
            modifier = Modifier.padding(paddingValues)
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
                contentPadding = PaddingValues(16.dp)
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
        
        // 입력 영역
        ChatInputField(
            value = uiState.inputText,
            onValueChange = { onEvent(SimulationUiEvent.UpdateInputText(it)) },
            onSend = { 
                onEvent(SimulationUiEvent.SendMessage(uiState.inputText))
            },
            enabled = !uiState.isLoading && !uiState.isTyping
        )
    }
}

