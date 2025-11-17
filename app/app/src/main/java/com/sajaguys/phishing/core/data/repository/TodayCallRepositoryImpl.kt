package com.sajaguys.phishing.core.data.repository

import android.content.Context
import android.provider.CallLog
import android.util.Log
import com.sajaguys.phishing.core.domain.model.CallDirection
import com.sajaguys.phishing.core.domain.model.TodayCall
import com.sajaguys.phishing.core.domain.model.TodayCallResponse
import com.sajaguys.phishing.core.domain.repository.TodayCallRepository
import com.sajaguys.phishing.core.util.PhoneNumberUtil
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 오늘 통화 내역 조회 Repository 구현체
 */
@Singleton
class TodayCallRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : TodayCallRepository {
    
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    
    override suspend fun getTodayCalls(): TodayCallResponse = withContext(Dispatchers.IO) {
        // 권한 체크
        val hasPermission = hasCallLogPermission()
        Log.d(TAG, "권한 체크: $hasPermission")
        
        if (!hasPermission) {
            Log.e(TAG, "READ_CALL_LOG 권한이 없습니다.")
            throw SecurityException("READ_CALL_LOG 권한이 필요합니다.")
        }
        
        val calendar = Calendar.getInstance()
        val today = calendar.time
        
        // 오늘 00:00:00 타임스탬프
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfDay = calendar.timeInMillis
        
        // 내일 00:00:00 타임스탬프
        calendar.add(Calendar.DAY_OF_MONTH, 1)
        val endOfDay = calendar.timeInMillis
        
        Log.d(TAG, "오늘 날짜 범위: ${dateFormat.format(startOfDay)} ~ ${dateFormat.format(endOfDay)}")
        Log.d(TAG, "타임스탬프 범위: $startOfDay ~ $endOfDay")
        
        val calls = mutableListOf<TodayCall>()
        
        try {
            // 먼저 전체 통화 개수 확인 (디버깅용) - LIMIT는 SQLite에서 지원하지 않으므로 제거
            val allCallsCursor = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls._ID),
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )
            val allCallsCount = allCallsCursor?.count ?: 0
            allCallsCursor?.close()
            Log.d(TAG, "전체 통화 내역 개수: $allCallsCount")
            
            // 최근 10개만 확인
            val recentCallsCursor = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.DATE),
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )
            var recentCount = 0
            recentCallsCursor?.use {
                while (it.moveToNext() && recentCount < 10) {
                    val dateIndex = it.getColumnIndex(CallLog.Calls.DATE)
                    if (dateIndex >= 0) {
                        val timestamp = it.getLong(dateIndex)
                        Log.d(TAG, "최근 통화 ${recentCount + 1}: timestamp=$timestamp, 날짜=${dateFormat.format(timestamp)}")
                        recentCount++
                    }
                }
            }
            Log.d(TAG, "최근 통화 확인 개수: $recentCount")
            
            // 오늘 통화 조회
            val cursor = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DATE,
                    CallLog.Calls.DURATION
                ),
                "${CallLog.Calls.DATE} >= ? AND ${CallLog.Calls.DATE} < ?",
                arrayOf(startOfDay.toString(), endOfDay.toString()),
                "${CallLog.Calls.DATE} DESC"
            )
            
            Log.d(TAG, "쿼리 실행 완료, cursor: ${cursor != null}")
            
            cursor?.use {
                val count = it.count
                Log.d(TAG, "오늘 통화 개수: $count")
                
                val numberIndex = it.getColumnIndex(CallLog.Calls.NUMBER)
                val typeIndex = it.getColumnIndex(CallLog.Calls.TYPE)
                val dateIndex = it.getColumnIndex(CallLog.Calls.DATE)
                val durationIndex = it.getColumnIndex(CallLog.Calls.DURATION)
                
                Log.d(TAG, "컬럼 인덱스: number=$numberIndex, type=$typeIndex, date=$dateIndex, duration=$durationIndex")
                
                var processedCount = 0
                while (it.moveToNext()) {
                    val number = it.getString(numberIndex) ?: ""
                    val callType = it.getInt(typeIndex)
                    val timestamp = it.getLong(dateIndex)
                    val duration = it.getInt(durationIndex)
                    
                    Log.d(TAG, "통화 $processedCount: number=$number, type=$callType, timestamp=$timestamp, duration=$duration")
                    
                    val normalizedNumber = PhoneNumberUtil.normalize(number)
                    val displayNumber = PhoneNumberUtil.formatDisplayNumber(number)
                    val direction = CallDirection.fromCallType(callType)
                    val time = timeFormat.format(timestamp)
                    
                    calls.add(
                        TodayCall(
                            number = normalizedNumber,
                            displayNumber = displayNumber,
                            direction = direction,
                            time = time,
                            timestamp = timestamp,
                            durationSec = duration,
                            risk = "분석 안 됨"
                        )
                    )
                    processedCount++
                }
                
                Log.d(TAG, "처리된 통화 개수: $processedCount")
            } ?: run {
                Log.w(TAG, "Cursor가 null입니다.")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "CallLog 읽기 권한 없음", e)
            throw SecurityException("READ_CALL_LOG 권한이 필요합니다.", e)
        } catch (e: Exception) {
            Log.e(TAG, "CallLog 조회 실패", e)
            e.printStackTrace()
            throw RuntimeException("통화 내역 조회 중 오류가 발생했습니다.", e)
        }
        
        Log.d(TAG, "최종 반환할 통화 개수: ${calls.size}")
        
        TodayCallResponse(
            date = dateFormat.format(today),
            calls = calls
        )
    }
    
    /**
     * READ_CALL_LOG 권한이 있는지 확인
     */
    private fun hasCallLogPermission(): Boolean {
        return android.content.pm.PackageManager.PERMISSION_GRANTED ==
                context.checkSelfPermission(android.Manifest.permission.READ_CALL_LOG)
    }
    
    companion object {
        private const val TAG = "TodayCallRepository"
    }
}

