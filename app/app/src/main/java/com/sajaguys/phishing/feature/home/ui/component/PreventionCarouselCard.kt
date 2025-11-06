package com.sajaguys.phishing.feature.home.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sajaguys.phishing.R

@Composable
fun PreventionCarouselCard(
    pagerState: PagerState,
    modifier: Modifier = Modifier
) {
    // 예방 정보 이미지 리소스 리스트
    val preventionImages = listOf(
        R.drawable.prevention_carousel_1,
        R.drawable.prevention_carousel_2,
        R.drawable.prevention_carousel_3
    )
    
    Card(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1024f / 768f), // 1024x768 비율 (4:3)
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFE3F2FD)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                Image(
                    painter = painterResource(id = preventionImages[page]),
                    contentDescription = "보이스피싱 예방 정보 ${page + 1}",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )
            }
            
            // 페이지 인디케이터
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(pagerState.pageCount) { index ->
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(
                                if (index == pagerState.currentPage) 
                                    Color(0xFF2196F3) 
                                else 
                                    Color(0xFFBBDEFB), 
                                RoundedCornerShape(3.dp)
                            )
                    )
                }
            }
        }
    }
}

