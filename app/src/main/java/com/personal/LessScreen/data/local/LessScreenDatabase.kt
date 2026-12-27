package com.personal.LessScreen.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.personal.LessScreen.data.local.dao.DailyUsageLogDao
import com.personal.LessScreen.data.local.dao.DailyXpRecordDao
import com.personal.LessScreen.data.local.dao.RestrictedAppDao
import com.personal.LessScreen.data.local.entity.DailyUsageLogEntity
import com.personal.LessScreen.data.local.entity.DailyXpRecordEntity
import com.personal.LessScreen.data.local.entity.RestrictedAppEntity

@Database(
    entities = [
        RestrictedAppEntity::class,
        DailyUsageLogEntity::class,
        DailyXpRecordEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class LessScreenDatabase : RoomDatabase() {
    abstract fun restrictedAppDao(): RestrictedAppDao
    abstract fun dailyUsageLogDao(): DailyUsageLogDao
    abstract fun dailyXpRecordDao(): DailyXpRecordDao

    companion object {
        fun create(context: Context): LessScreenDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                LessScreenDatabase::class.java,
                "less_screen.db",
            ).build()
    }
}
