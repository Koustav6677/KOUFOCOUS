package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProtectedAppDao {
    @Query("SELECT * FROM protected_apps ORDER BY displayName ASC")
    fun observeAll(): Flow<List<ProtectedApp>>

    @Query("SELECT * FROM protected_apps")
    suspend fun getAllOnce(): List<ProtectedApp>

    @Query("SELECT * FROM protected_apps WHERE packageName = :pkg LIMIT 1")
    suspend fun getByPackage(pkg: String): ProtectedApp?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(app: ProtectedApp)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(apps: List<ProtectedApp>)

    @Update
    suspend fun update(app: ProtectedApp)
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routines ORDER BY id ASC")
    fun observeAll(): Flow<List<Routine>>

    @Query("SELECT * FROM routines WHERE enabled = 1")
    suspend fun getEnabledOnce(): List<Routine>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(routine: Routine): Long

    @Delete
    suspend fun delete(routine: Routine)
}

@Dao
interface PledgeDao {
    @Query("SELECT * FROM pledges ORDER BY startAtMs DESC")
    fun observeAll(): Flow<List<Pledge>>

    @Query("SELECT * FROM pledges WHERE active = 1 AND broken = 0 AND endAtMs > :nowMs ORDER BY endAtMs DESC LIMIT 1")
    fun observeActive(nowMs: Long): Flow<Pledge?>

    @Query("SELECT * FROM pledges WHERE active = 1 AND broken = 0 AND endAtMs > :nowMs")
    suspend fun getActiveOnce(nowMs: Long): List<Pledge>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(pledge: Pledge): Long

    @Update
    suspend fun update(pledge: Pledge)
}

@Dao
interface LockSessionDao {
    @Query("SELECT * FROM lock_sessions ORDER BY startAtMs DESC")
    fun observeAll(): Flow<List<LockSession>>

    @Query("SELECT * FROM lock_sessions WHERE active = 1 AND endAtMs > :nowMs ORDER BY endAtMs DESC")
    fun observeActive(nowMs: Long): Flow<List<LockSession>>

    @Query("SELECT * FROM lock_sessions WHERE active = 1 AND endAtMs > :nowMs")
    suspend fun getActiveOnce(nowMs: Long): List<LockSession>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: LockSession): Long

    @Update
    suspend fun update(session: LockSession)

    @Query("UPDATE lock_sessions SET active = 0 WHERE id = :id")
    suspend fun deactivate(id: Long)

    @Query("UPDATE lock_sessions SET active = 0 WHERE type = :type AND active = 1")
    suspend fun deactivateByType(type: String)
}

@Dao
interface StudyDao {
    @Query("SELECT * FROM study_subjects ORDER BY id ASC")
    fun observeSubjects(): Flow<List<StudySubject>>

    @Query("SELECT * FROM study_subjects")
    suspend fun getSubjectsOnce(): List<StudySubject>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubject(subject: StudySubject): Long

    @Delete
    suspend fun deleteSubject(subject: StudySubject)

    @Query("UPDATE study_subjects SET totalMinutes = totalMinutes + :addMinutes WHERE id = :subjectId")
    suspend fun addMinutesToSubject(subjectId: Long, addMinutes: Int)

    @Query("SELECT * FROM study_sessions ORDER BY startAtMs DESC")
    fun observeSessions(): Flow<List<StudySession>>

    @Query("SELECT * FROM study_sessions WHERE dateKey = :dateKey ORDER BY startAtMs DESC")
    fun observeSessionsForDate(dateKey: String): Flow<List<StudySession>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: StudySession): Long
}

@Dao
interface BlockEventDao {
    @Query("SELECT * FROM block_events ORDER BY timestampMs DESC LIMIT 200")
    fun observeRecent(): Flow<List<BlockEvent>>

    @Query("SELECT * FROM block_events ORDER BY timestampMs DESC LIMIT 20")
    fun observeLast20(): Flow<List<BlockEvent>>

    @Query("SELECT COUNT(*) FROM block_events WHERE dateKey = :dateKey")
    fun observeCountForDate(dateKey: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM block_events WHERE dateKey = :dateKey")
    suspend fun getCountForDateOnce(dateKey: String): Int

    @Query("SELECT COUNT(*) FROM block_events")
    fun observeTotalCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: BlockEvent): Long
}

@Dao
interface ReelLoanDao {
    @Query("SELECT * FROM reel_loans ORDER BY startAt DESC LIMIT 100")
    fun observeAll(): Flow<List<ReelLoan>>

    @Query("SELECT * FROM reel_loans WHERE active = 1 ORDER BY startAt DESC LIMIT 1")
    fun observeActiveLoan(): Flow<ReelLoan?>

    @Query("SELECT * FROM reel_loans WHERE active = 1 ORDER BY startAt DESC LIMIT 1")
    suspend fun getActiveLoanOnce(): ReelLoan?

    @Query("SELECT * FROM reel_loans WHERE dateKey = :dateKey ORDER BY startAt DESC")
    fun observeLoansForDate(dateKey: String): Flow<List<ReelLoan>>

    @Query("SELECT * FROM reel_loans WHERE dateKey = :dateKey ORDER BY startAt DESC")
    suspend fun getLoansForDateOnce(dateKey: String): List<ReelLoan>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(loan: ReelLoan): Long

    @Update
    suspend fun update(loan: ReelLoan)

    @Query("SELECT * FROM loan_debt ORDER BY date DESC")
    fun observeDebts(): Flow<List<LoanDebt>>

    @Query("SELECT * FROM loan_debt WHERE date = :date LIMIT 1")
    suspend fun getDebtForDate(date: String): LoanDebt?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebt(debt: LoanDebt)
}

@Dao
interface AllowanceDayDao {
    @Query("SELECT * FROM allowance_days ORDER BY date DESC LIMIT 30")
    fun observeRecent(): Flow<List<AllowanceDay>>

    @Query("SELECT * FROM allowance_days WHERE date = :date LIMIT 1")
    fun observeForDate(date: String): Flow<AllowanceDay?>

    @Query("SELECT * FROM allowance_days WHERE date = :date LIMIT 1")
    suspend fun getForDateOnce(date: String): AllowanceDay?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(day: AllowanceDay)
}

@Dao
interface PauseAppStatDao {
    @Query("SELECT * FROM pause_app_stats WHERE date = :date")
    fun observeForDate(date: String): Flow<List<PauseAppStat>>

    @Query("SELECT * FROM pause_app_stats WHERE pkg = :pkg AND date = :date LIMIT 1")
    suspend fun getOnce(pkg: String, date: String): PauseAppStat?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stat: PauseAppStat)
}

@Dao
interface TurnOffAttemptDao {
    @Query("SELECT * FROM turn_off_attempts ORDER BY timestampMs DESC LIMIT 50")
    fun observeAll(): Flow<List<TurnOffAttempt>>

    @Query("SELECT * FROM turn_off_attempts WHERE timestampMs >= :sinceMs ORDER BY timestampMs DESC")
    suspend fun getSinceOnce(sinceMs: Long): List<TurnOffAttempt>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(attempt: TurnOffAttempt): Long
}

@Dao
interface UsageDailyDao {
    @Query("SELECT * FROM usage_daily WHERE dateKey = :dateKey ORDER BY totalMinutes DESC")
    fun observeForDate(dateKey: String): Flow<List<UsageDaily>>

    @Query("SELECT * FROM usage_daily ORDER BY dateKey DESC")
    fun observeAll(): Flow<List<UsageDaily>>

    @Query("SELECT * FROM usage_daily WHERE dateKey = :dateKey AND packageName = :pkg LIMIT 1")
    suspend fun getOnce(dateKey: String, pkg: String): UsageDaily?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(usage: UsageDaily)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM task_items ORDER BY completed ASC, createdAtMs DESC")
    fun observeAll(): Flow<List<TaskItem>>

    @Query("SELECT * FROM task_items WHERE dateKey = :dateKey ORDER BY completed ASC, createdAtMs DESC")
    fun observeForDate(dateKey: String): Flow<List<TaskItem>>

    @Query("SELECT * FROM task_items WHERE dateKey = :dateKey ORDER BY completed ASC, createdAtMs DESC")
    suspend fun getForDateOnce(dateKey: String): List<TaskItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskItem): Long

    @Delete
    suspend fun delete(task: TaskItem)
}

@Dao
interface KeyholderDao {
    @Query("SELECT * FROM keyholder_config WHERE id = 1 LIMIT 1")
    fun observeConfig(): Flow<KeyholderConfig?>

    @Query("SELECT * FROM keyholder_config WHERE id = 1 LIMIT 1")
    suspend fun getConfigOnce(): KeyholderConfig?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(config: KeyholderConfig)

    @Query("DELETE FROM keyholder_config")
    suspend fun clear()
}

@Dao
interface ClassSessionDao {
    @Query("SELECT * FROM class_sessions ORDER BY dayOfWeek ASC, CASE WHEN startMinuteOfDay < 0 THEN 9999 ELSE startMinuteOfDay END ASC, id ASC")
    fun observeAll(): Flow<List<ClassSession>>

    @Query("SELECT * FROM class_sessions ORDER BY dayOfWeek ASC, startMinuteOfDay ASC")
    suspend fun getAllOnce(): List<ClassSession>

    @Query("SELECT * FROM class_sessions WHERE enabled = 1 AND startMinuteOfDay >= 0 ORDER BY dayOfWeek ASC, startMinuteOfDay ASC")
    suspend fun getScheduledEnabledOnce(): List<ClassSession>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: ClassSession): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<ClassSession>)

    @Delete
    suspend fun delete(session: ClassSession)
}

@Dao
interface JeePlanDao {
    @Query("SELECT * FROM jee_plan_items ORDER BY completed ASC, CASE WHEN kind = 'MOCK_TEST' THEN 1 ELSE 0 END ASC, id ASC")
    fun observeAll(): Flow<List<JeePlanItem>>

    @Query("SELECT * FROM jee_plan_items ORDER BY id ASC")
    suspend fun getAllOnce(): List<JeePlanItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: JeePlanItem): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<JeePlanItem>)

    @Query("DELETE FROM jee_plan_items WHERE kind = :kind AND completed = 0")
    suspend fun deleteIncompleteByKind(kind: String)

    @Delete
    suspend fun delete(item: JeePlanItem)
}
