package com.sajaguys.phishing.feature.phishingtypes.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.feature.phishingtypes.model.PhishingTypesData
import com.sajaguys.phishing.feature.phishingtypes.model.PhishingType
import com.sajaguys.phishing.feature.phishingtypes.state.PhishingTypesUiState
import com.sajaguys.phishing.ui.theme.BlueNormal
import com.sajaguys.phishing.ui.theme.BlueLight

@Composable
fun PhishingTypesScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var state by remember { mutableStateOf(PhishingTypesUiState.initial()) }
    
    val filteredTypes = remember(state.searchQuery) {
        if (state.searchQuery.isBlank()) {
            PhishingTypesData.types
        } else {
            PhishingTypesData.types.filter {
                it.title.contains(state.searchQuery, ignoreCase = true) ||
                it.description.contains(state.searchQuery, ignoreCase = true) ||
                it.actions.any { action -> action.contains(state.searchQuery, ignoreCase = true) }
            }
        }
    }
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        // 헤더
        PhishingTypesHeader(
            onBackClick = onBackClick,
            modifier = Modifier.fillMaxWidth()
        )
        
        // 검색 바
        SearchBar(
            query = state.searchQuery,
            onQueryChange = { query ->
                state = state.copy(searchQuery = query)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        )
        
        // 리스트
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
        ) {
            filteredTypes.forEach { phishingType ->
                PhishingTypeItem(
                    phishingType = phishingType,
                    isExpanded = state.expandedItemId == phishingType.id,
                    onItemClick = {
                        state = state.copy(
                            expandedItemId = if (state.expandedItemId == phishingType.id) null else phishingType.id
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                )
            }
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

@Composable
private fun PhishingTypesHeader(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .statusBarsPadding()
            .background(Color.White)
            .padding(vertical = 16.dp, horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        IconButton(
            onClick = onBackClick,
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Icon(
                imageVector = Icons.Default.ArrowBack,
                contentDescription = "뒤로가기",
                tint = Color.Black
            )
        }
        Text(
            text = "주요 사기 유형",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier,
        placeholder = {
            Text(
                text = "주요 사기 유형 검색",
                color = Color.Gray
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "검색",
                tint = Color.Gray
            )
        },
        singleLine = true,
        shape = RoundedCornerShape(8.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color(0xFFF5F5F5),
            unfocusedContainerColor = Color(0xFFF5F5F5),
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent
        )
    )
}

@Composable
private fun PhishingTypeItem(
    phishingType: PhishingType,
    isExpanded: Boolean,
    onItemClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clickable(onClick = onItemClick),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = if (!isExpanded) {
            BorderStroke(1.dp, BlueNormal)
        } else null
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            // 제목 부분
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = if (isExpanded) BlueNormal else Color.White
                    )
                    .padding(16.dp)
            ) {
                Text(
                    text = phishingType.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isExpanded) Color.White else Color.Black
                )
            }
            
            // 내용 부분 (확장되었을 때만 표시)
            if (isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BlueLight)
                        .padding(16.dp)
                ) {
                    Text(
                        text = phishingType.description,
                        fontSize = 14.sp,
                        color = Color.Black,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    
                    phishingType.actions.forEachIndexed { index, action ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "${index + 1}. ",
                                fontSize = 14.sp,
                                color = Color.Black,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = action,
                                fontSize = 14.sp,
                                color = Color.Black,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

