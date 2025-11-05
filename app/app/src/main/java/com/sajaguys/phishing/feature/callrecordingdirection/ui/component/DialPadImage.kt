package com.sajaguys.phishing.feature.callrecordingdirection.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sajaguys.phishing.R

/**
 * 다이얼 패드 이미지를 표시하는 컴포넌트
 * 이미지 파일 위치: app/src/main/res/drawable/dial_pad.png
 * step3 이미지 크기를 기준으로 모든 이미지 크기 통일
 */
@Composable
fun DialPadImage(
    imageResource: Int = R.drawable.dial_pad,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = imageResource),
            contentDescription = "전화 다이얼 패드",
            modifier = Modifier
                .fillMaxWidth(0.65f)
                .heightIn(max = 350.dp) // step3 이미지 크기 기준으로 최대 높이 제한
                .wrapContentHeight(),
            contentScale = ContentScale.Fit
        )
    }
}
