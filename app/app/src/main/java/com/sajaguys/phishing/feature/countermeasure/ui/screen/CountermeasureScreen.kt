package com.sajaguys.phishing.feature.countermeasure.ui.screen

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.R
import com.sajaguys.phishing.feature.countermeasure.state.CountermeasureUiState
import com.sajaguys.phishing.feature.countermeasure.ui.component.CountermeasureHeader
import com.sajaguys.phishing.feature.countermeasure.ui.component.PaginationDots
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.StepIndicator
import com.sajaguys.phishing.ui.theme.BlueLight
import com.sajaguys.phishing.ui.theme.BlueNormal

/**
 * 대처방안 화면
 * 3개의 페이지로 구성된 가이드 화면
 */
@Composable
fun CountermeasureScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var state by remember { 
        mutableStateOf(CountermeasureUiState.initial()) 
    }
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White) // 전체 화면 배경을 흰색으로 변경
    ) {
        CountermeasureHeader()
        
        when (state.currentPage) {
            1 -> Step1Content(
                onNext = { state = state.copy(currentPage = 2) }
            )
            2 -> Step2Content(
                onNext = { state = state.copy(currentPage = 3) },
                onPrevious = { state = state.copy(currentPage = 1) }
            )
            3 -> Step3Content(
                onPrevious = { state = state.copy(currentPage = 2) },
                onComplete = onBackClick
            )
        }
    }
}

@Composable
private fun Step1Content(
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BlueLight) // 카드 시작 부분부터 아래는 하늘색 배경
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        
        // 카드 형식 콘텐츠
        // 카드 높이 조절: weight 값을 줄이면 카드 높이가 줄어듭니다 (기본: 1f)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.85f), // 카드 높이 조절 위치: 이 값을 조절하세요 (0.7f ~ 0.9f 권장)
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp) // 패딩 줄임 (20.dp -> 16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Step 제목
                StepIndicator(
                    stepNumber = "1",
                    stepTitle = "신고하기",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp)
                )
                
                // 이미지 (배경색 하늘색)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(BlueLight, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.countermeasure_step1),
                        contentDescription = "Step 1 이미지",
                        modifier = Modifier.fillMaxSize()
                    )
                }
                
                // 이미지와 본문 사이 간격
                Spacer(modifier = Modifier.height(24.dp))
                
                // 지시사항
                Text(
                    text = "보이스피싱이 의심되면",
                    fontSize = 18.sp, // 글자 크기 증가: 16.sp -> 18.sp
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                
                InstructionItem("통화 즉시 종료")
                InstructionItem("경찰(112) 또는 금감원(1332) 신고")
                InstructionItem("은행/카드사 콜센터 전화 => 계좌 지급정지 요청")
            }
        }
        
        // 신고 버튼 (카드 밑)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 경찰(112) 버튼
            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_DIAL).apply {
                        data = Uri.parse("tel:112")
                    }
                    context.startActivity(intent)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BlueNormal
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "경찰(112)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
            
            // 금감원(1332) 버튼
            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_DIAL).apply {
                        data = Uri.parse("tel:1332")
                    }
                    context.startActivity(intent)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BlueNormal
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "금감원(1332)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
        }
        
        // 하단 네비게이션
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
                .navigationBarsPadding() // 갤럭시 하단 패딩 추가
                .padding(bottom = 16.dp), // 추가 하단 패딩
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 왼쪽: 빈 공간 (이전 버튼 없음)
            Spacer(modifier = Modifier.width(80.dp)) // 고정 너비로 설정하여 페이지네이션 중앙 정렬
            
            // 중간: 페이지네이션
            PaginationDots(
                currentPage = 1,
                totalPages = 3
            )
            
            // 오른쪽: 다음 버튼
            Text(
                text = "다음",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = BlueNormal,
                modifier = Modifier
                    .clickable(onClick = onNext)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun Step2Content(
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BlueLight) // 카드 시작 부분부터 아래는 하늘색 배경
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        
        // 카드 형식 콘텐츠
        // 카드 높이 조절: weight 값을 줄이면 카드 높이가 줄어듭니다 (기본: 1f)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.80f), // 카드 높이 조절 위치: 이 값을 조절하세요 (0.7f ~ 0.9f 권장)
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp) // 패딩 줄임 (20.dp -> 16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Step 제목
                StepIndicator(
                    stepNumber = "2",
                    stepTitle = "악성 앱 삭제 & 폰 초기화",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp)
                )
                
                // 이미지 (배경색 하늘색)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(BlueLight, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.countermeasure_step2),
                        contentDescription = "Step 2 이미지",
                        modifier = Modifier.fillMaxSize()
                    )
                }
                
                // 이미지와 본문 사이 간격
                Spacer(modifier = Modifier.height(24.dp))
                
                // 지시사항
                Text(
                    text = "의심 링크 눌렀다면, 폰부터 차단",
                    fontSize = 18.sp, // 글자 크기 증가: 16.sp -> 18.sp
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                
                InstructionItem("비행기모드 on (인터넷 차단)")
                InstructionItem("의심 앱 삭제 또는 휴대폰 초기화")
                InstructionItem("초기화 전까지는 전원 끄기 유지")
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // 액션 버튼 (카드 밑)
        Button(
            onClick = {
                // 비행기모드 설정 화면으로 이동
                val intent = Intent(android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS)
                context.startActivity(intent)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = BlueNormal
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = "비행기모드",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }
        
        // 하단 네비게이션
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
                .navigationBarsPadding() // 갤럭시 하단 패딩 추가
                .padding(bottom = 16.dp), // 추가 하단 패딩
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 왼쪽: 이전 버튼
            Text(
                text = "이전",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = BlueNormal,
                modifier = Modifier
                    .clickable(onClick = onPrevious)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
            
            // 중간: 페이지네이션
            PaginationDots(
                currentPage = 2,
                totalPages = 3
            )
            
            // 오른쪽: 다음 버튼
            Text(
                text = "다음",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = BlueNormal,
                modifier = Modifier
                    .clickable(onClick = onNext)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun Step3Content(
    onPrevious: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BlueLight) // 카드 시작 부분부터 아래는 하늘색 배경
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        
        // 카드 형식 콘텐츠
        // 카드 높이 조절: weight 값을 줄이면 카드 높이가 줄어듭니다 (기본: 1f)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.85f), // 카드 높이 조절 위치: 이 값을 조절하세요 (0.7f ~ 0.9f 권장)
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp) // 패딩 줄임 (20.dp -> 16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Step 제목
                StepIndicator(
                    stepNumber = "3",
                    stepTitle = "개인정보 잠금 등록",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp)
                )
                
                // 이미지 (배경색 하늘색)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(BlueLight, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.countermeasure_step3),
                        contentDescription = "Step 3 이미지",
                        modifier = Modifier.fillMaxSize()
                    )
                }
                
                // 이미지와 본문 사이 간격
                Spacer(modifier = Modifier.height(24.dp))
                
                // 지시사항 및 버튼
                // 첫 번째 버튼
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://pd.fss.or.kr"))
                        context.startActivity(intent)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(bottom = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlueNormal
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "개인정보 노출 등록 (금융감독원)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
                
                InstructionItem("신규계좌·카드 발급 차단")
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // 두 번째 버튼
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.msafer.or.kr"))
                        context.startActivity(intent)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(bottom = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlueNormal
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "명의도용 조회 (msafer)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
                
                InstructionItem("내 명의 휴대폰 조회")
            }
        }
        
        // 하단 네비게이션
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
                .navigationBarsPadding() // 갤럭시 하단 패딩 추가
                .padding(bottom = 16.dp), // 추가 하단 패딩
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 왼쪽: 이전 버튼
            Text(
                text = "이전",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = BlueNormal,
                modifier = Modifier
                    .clickable(onClick = onPrevious)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
            
            // 중간: 페이지네이션
            PaginationDots(
                currentPage = 3,
                totalPages = 3
            )
            
            // 오른쪽: 완료 버튼
            Text(
                text = "완료",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = BlueNormal,
                modifier = Modifier
                    .clickable(onClick = onComplete)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun InstructionItem(text: String) {
    val annotatedText = buildAnnotatedString {
        // 불릿 포인트는 파란색
        withStyle(style = SpanStyle(color = BlueNormal)) {
            append("•")
        }
        append(" ")
        
        // 텍스트에서 숫자나 화살표를 찾아서 파란색으로 강조
        val regex = Regex("(\\(\\d+\\)|=>)")
        var lastIndex = 0
        
        regex.findAll(text).forEach { matchResult ->
            // 매치 전의 텍스트는 검은색
            if (matchResult.range.first > lastIndex) {
                withStyle(style = SpanStyle(color = Color.Black)) {
                    append(text.substring(lastIndex, matchResult.range.first))
                }
            }
            // 매치된 부분(숫자나 화살표)은 파란색
            withStyle(style = SpanStyle(color = BlueNormal)) {
                append(matchResult.value)
            }
            lastIndex = matchResult.range.last + 1
        }
        
        // 남은 텍스트는 검은색
        if (lastIndex < text.length) {
            withStyle(style = SpanStyle(color = Color.Black)) {
                append(text.substring(lastIndex))
            }
        }
    }
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = annotatedText,
            fontSize = 18.sp, // 글자 크기 증가: 16.sp -> 18.sp
            modifier = Modifier.weight(1f)
        )
    }
}

