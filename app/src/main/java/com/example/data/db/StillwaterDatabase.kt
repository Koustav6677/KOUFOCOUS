package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProtectedApp::class,
        Routine::class,
        Pledge::class,
        LockSession::class,
        StudySubject::class,
        StudySession::class,
        BlockEvent::class,
        ReelLoan::class,
        LoanDebt::class,
        AllowanceDay::class,
        PauseAppStat::class,
        TurnOffAttempt::class,
        UsageDaily::class,
        TaskItem::class,
        KeyholderConfig::class,
        ClassSession::class,
        JeePlanItem::class
    ],
    version = 7,
    exportSchema = false
)
abstract class StillwaterDatabase : RoomDatabase() {
    abstract fun protectedAppDao(): ProtectedAppDao
    abstract fun routineDao(): RoutineDao
    abstract fun pledgeDao(): PledgeDao
    abstract fun lockSessionDao(): LockSessionDao
    abstract fun studyDao(): StudyDao
    abstract fun blockEventDao(): BlockEventDao
    abstract fun reelLoanDao(): ReelLoanDao
    abstract fun allowanceDayDao(): AllowanceDayDao
    abstract fun pauseAppStatDao(): PauseAppStatDao
    abstract fun turnOffAttemptDao(): TurnOffAttemptDao
    abstract fun usageDailyDao(): UsageDailyDao
    abstract fun taskDao(): TaskDao
    abstract fun keyholderDao(): KeyholderDao
    abstract fun classSessionDao(): ClassSessionDao
    abstract fun jeePlanDao(): JeePlanDao

    companion object {
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `class_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `subject` TEXT NOT NULL,
                        `mode` TEXT NOT NULL,
                        `dayOfWeek` INTEGER NOT NULL,
                        `startMinuteOfDay` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `customLeadMinutes` INTEGER
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE protected_apps SET strictPartLock = 0")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `jee_plan_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `subject` TEXT NOT NULL,
                        `topicsSummary` TEXT NOT NULL,
                        `scheduledDayLabel` TEXT NOT NULL,
                        `scheduledTimeSlot` TEXT NOT NULL,
                        `durationMinutes` INTEGER NOT NULL,
                        `priority` TEXT NOT NULL,
                        `completed` INTEGER NOT NULL,
                        `mockScoreOutOf300` INTEGER,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `allowance_days` ADD COLUMN `creditsUsed` INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun build(context: Context): StillwaterDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                StillwaterDatabase::class.java,
                "stillwater_local.db"
            )
                .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
