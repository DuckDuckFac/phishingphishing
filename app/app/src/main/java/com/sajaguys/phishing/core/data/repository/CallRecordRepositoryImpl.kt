package com.sajaguys.phishing.core.data.repository

import android.util.Log
import com.sajaguys.phishing.core.data.local.dao.CallRecordDao
import com.sajaguys.phishing.core.data.local.entity.CallRecordEntity
import com.sajaguys.phishing.core.domain.repository.CallRecordRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject

/**
 * 통화 기록 Repository 구현
 * CallRecordDao를 사용하여 로컬 데이터베이스에 접근
 */
class CallRecordRepositoryImpl @Inject constructor(
    private val callRecordDao: CallRecordDao
) : CallRecordRepository {
    
    companion object {
        private const val TAG = "CallRecordRepository"
    }
    
    override fun getAllCallRecords(): Flow<List<CallRecordEntity>> {
        return callRecordDao.getAllCallRecords()
            .onEach { records ->
                Log.d(TAG, "📊 전체 통화 기록 조회: ${records.size}건")
            }
    }
    
    override suspend fun getCallRecordById(id: Long): CallRecordEntity? {
        return callRecordDao.getCallRecordById(id)
    }
    
    override fun getCallRecordsByPhoneNumber(phoneNumber: String): Flow<List<CallRecordEntity>> {
        return callRecordDao.getCallRecordsByPhoneNumber(phoneNumber)
    }
    
    override fun getPhishingCallRecords(): Flow<List<CallRecordEntity>> {
        return callRecordDao.getPhishingCallRecords()
    }
    
    override fun getCallRecordsByDate(date: String): Flow<List<CallRecordEntity>> {
        return callRecordDao.getCallRecordsByDate(date)
            .onEach { records ->
                Log.d(TAG, "📅 날짜별 통화 기록 조회 ($date): ${records.size}건")
                records.forEach { record ->
                    Log.d(TAG, "   └─ ID:${record.id}, 전화번호:${record.phoneNumber}, 시간:${record.callTime}")
                }
            }
    }
    
    override suspend fun insertCallRecord(record: CallRecordEntity): Long {
        Log.d(TAG, "📝 DB 저장 전 데이터 확인:")
        Log.d(TAG, "   └─ 날짜: ${record.callDate} (형식 확인)")
        Log.d(TAG, "   └─ 시간: ${record.callTime}")
        
        val id = callRecordDao.insertCallRecord(record)
        
        Log.d(TAG, "✅ DB에 통화 기록 저장 완료 - ID: $id")
        Log.d(TAG, "   └─ 전화번호: ${record.phoneNumber}")
        Log.d(TAG, "   └─ 날짜: ${record.callDate}")
        Log.d(TAG, "   └─ 시간: ${record.callTime}")
        Log.d(TAG, "   └─ 피싱: ${record.isPhishing}")
        return id
    }
    
    override suspend fun insertCallRecords(records: List<CallRecordEntity>) {
        callRecordDao.insertCallRecords(records)
    }
    
    override suspend fun updateCallRecord(record: CallRecordEntity) {
        callRecordDao.updateCallRecord(record)
    }
    
    override suspend fun deleteCallRecord(record: CallRecordEntity) {
        callRecordDao.deleteCallRecord(record)
    }
    
    override suspend fun deleteCallRecordById(id: Long) {
        Log.d(TAG, "🗑️ DB에서 통화 기록 삭제 시작: ID=$id")
        callRecordDao.deleteCallRecordById(id)
        Log.d(TAG, "✅ DB에서 통화 기록 삭제 완료: ID=$id")
    }
    
    override suspend fun deleteAllCallRecords() {
        callRecordDao.deleteAllCallRecords()
    }
    
    override suspend fun getCallRecordCount(): Int {
        return callRecordDao.getCallRecordCount()
    }
    
    override suspend fun getPhishingCallRecordCount(): Int {
        return callRecordDao.getPhishingCallRecordCount()
    }
}

