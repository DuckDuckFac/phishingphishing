package com.sajaguys.phishing.core.data.local.db

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import android.content.Context
import com.sajaguys.phishing.core.data.local.dao.CallRecordDao
import com.sajaguys.phishing.core.data.local.entity.CallRecordEntity
import com.sajaguys.phishing.core.data.local.entity.TranscriptionEntity

@Database(
    entities = [
        TranscriptionEntity::class,
        CallRecordEntity::class
    ],
    version = 2,  // Entity가 추가되어 버전 업그레이드
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transcriptionDao(): TranscriptionDao
    abstract fun callRecordDao(): CallRecordDao
    
    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null
        
        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "phishing_database"
                )
                    // 버전 업그레이드 시 기존 데이터 유지를 위해 마이그레이션 전략 추가
                    // 개발 중에는 fallbackToDestructiveMigration() 사용 가능
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
