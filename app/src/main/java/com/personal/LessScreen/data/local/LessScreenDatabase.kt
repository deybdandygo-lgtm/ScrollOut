package com.personal.LessScreen.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    version = 2,
    exportSchema = false,
)
abstract class LessScreenDatabase : RoomDatabase() {
    abstract fun restrictedAppDao(): RestrictedAppDao
    abstract fun dailyUsageLogDao(): DailyUsageLogDao
    abstract fun dailyXpRecordDao(): DailyXpRecordDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE restricted_apps ADD COLUMN perOpenLimitMinutes INTEGER")
            }
        }

        fun create(context: Context): LessScreenDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                LessScreenDatabase::class.java,
                "less_screen.db",
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
