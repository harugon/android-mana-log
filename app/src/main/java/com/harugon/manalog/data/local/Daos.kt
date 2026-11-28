package com.harugon.manalog.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackedAppDao {
    @Query("SELECT * FROM tracked_app ORDER BY display_name COLLATE NOCASE")
    fun observeAll(): Flow<List<TrackedAppEntity>>

    @Query("SELECT * FROM tracked_app")
    suspend fun getAll(): List<TrackedAppEntity>

    @Query("SELECT * FROM tracked_app WHERE package_name = :pkg")
    suspend fun get(pkg: String): TrackedAppEntity?

    @Upsert
    suspend fun upsert(entity: TrackedAppEntity)

    @Query("DELETE FROM tracked_app WHERE package_name = :pkg")
    suspend fun delete(pkg: String)
}

@Dao
interface UsageSessionDao {
    @Query("SELECT * FROM usage_session ORDER BY start_at")
    fun observeAll(): Flow<List<UsageSessionEntity>>

    @Query("SELECT * FROM usage_session ORDER BY start_at")
    suspend fun getAll(): List<UsageSessionEntity>

    @Query("SELECT * FROM usage_session WHERE source_event_key = :key")
    suspend fun findByKey(key: String): UsageSessionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: UsageSessionEntity): Long

    @Query("UPDATE usage_session SET end_at = :endAt, quality = :quality, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateEnd(id: Long, endAt: Long, quality: String, updatedAt: Long)

    /** 前回「進行中」として保存した区間を、いったん打ち切り扱いにする（今回も進行中なら再度OPENで更新される） */
    @Query("UPDATE usage_session SET quality = 'CUT' WHERE quality = 'OPEN'")
    suspend fun markOpenAsCut()

    @Query("SELECT package_name FROM usage_session WHERE package_name IN (:packages) ORDER BY end_at DESC LIMIT 1")
    suspend fun lastUsedPackage(packages: List<String>): String?

    @Query("DELETE FROM usage_session WHERE start_at > :now")
    suspend fun deleteFutureSessions(now: Long)

    @Query("DELETE FROM usage_session WHERE package_name = :pkg")
    suspend fun deleteByPackage(pkg: String)

    @Query("DELETE FROM usage_session")
    suspend fun deleteAll()
}

@Dao
interface ManualSessionDao {
    @Query("SELECT * FROM manual_session ORDER BY start_at")
    fun observeAll(): Flow<List<ManualSessionEntity>>

    @Query("SELECT * FROM manual_session ORDER BY start_at")
    suspend fun getAll(): List<ManualSessionEntity>

    @Query("SELECT * FROM manual_session WHERE id = :id")
    suspend fun get(id: Long): ManualSessionEntity?

    @Upsert
    suspend fun upsert(entity: ManualSessionEntity): Long

    @Query("DELETE FROM manual_session WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM manual_session")
    suspend fun deleteAll()
}

@Dao
interface GoalSettingDao {
    @Query("SELECT * FROM goal_setting ORDER BY effective_date")
    fun observeAll(): Flow<List<GoalSettingEntity>>

    @Query("SELECT * FROM goal_setting ORDER BY effective_date")
    suspend fun getAll(): List<GoalSettingEntity>

    @Upsert
    suspend fun upsert(entity: GoalSettingEntity)

    @Query("DELETE FROM goal_setting WHERE effective_date > :date")
    suspend fun deleteAfter(date: String)
}

@Dao
interface CoverageDao {
    @Query("SELECT * FROM coverage_interval ORDER BY start_at")
    fun observeAll(): Flow<List<CoverageIntervalEntity>>

    @Query("SELECT * FROM coverage_interval ORDER BY start_at")
    suspend fun getAll(): List<CoverageIntervalEntity>

    @Insert
    suspend fun insertAll(list: List<CoverageIntervalEntity>)

    @Query("DELETE FROM coverage_interval")
    suspend fun deleteAll()
}

@Dao
interface NotificationLogDao {
    @Query("SELECT * FROM notification_log WHERE local_date = :date ORDER BY sent_at")
    suspend fun forDate(date: String): List<NotificationLogEntity>

    @Query("SELECT * FROM notification_log WHERE local_date = :date ORDER BY sent_at")
    fun observeForDate(date: String): Flow<List<NotificationLogEntity>>

    /** 一意キーの重複時は挿入しない（-1を返す） */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: NotificationLogEntity): Long

    @Query("DELETE FROM notification_log")
    suspend fun deleteAll()
}

@Dao
interface CollectionStateDao {
    @Query("SELECT * FROM collection_state WHERE id = 1")
    suspend fun get(): CollectionStateEntity?

    @Query("SELECT * FROM collection_state WHERE id = 1")
    fun observe(): Flow<CollectionStateEntity?>

    @Upsert
    suspend fun upsert(entity: CollectionStateEntity)

    @Query("DELETE FROM collection_state")
    suspend fun deleteAll()
}

@Dao
interface RestDayDao {
    @Query("SELECT * FROM rest_day")
    fun observeAll(): Flow<List<RestDayEntity>>

    @Query("SELECT * FROM rest_day")
    suspend fun getAll(): List<RestDayEntity>

    @Upsert
    suspend fun upsert(entity: RestDayEntity)

    @Query("DELETE FROM rest_day WHERE local_date = :date")
    suspend fun delete(date: String)
}

@Dao
interface StudyGroupDao {
    @Query("SELECT * FROM study_group ORDER BY sort_order, id")
    fun observeGroups(): Flow<List<StudyGroupEntity>>

    @Query("SELECT * FROM study_group_app")
    fun observeApps(): Flow<List<StudyGroupAppEntity>>

    @Query("SELECT * FROM group_goal ORDER BY effective_date")
    fun observeGoals(): Flow<List<GroupGoalEntity>>

    @Query("SELECT * FROM study_group ORDER BY sort_order, id")
    suspend fun getGroups(): List<StudyGroupEntity>

    @Query("SELECT * FROM study_group_app")
    suspend fun getApps(): List<StudyGroupAppEntity>

    @Query("SELECT * FROM group_goal ORDER BY effective_date")
    suspend fun getGoals(): List<GroupGoalEntity>

    @Query("SELECT * FROM group_goal WHERE group_id = :groupId ORDER BY effective_date")
    suspend fun goalsOf(groupId: Long): List<GroupGoalEntity>

    @Insert
    suspend fun insertGroup(entity: StudyGroupEntity): Long

    @Upsert
    suspend fun upsertGroup(entity: StudyGroupEntity)

    @Query("DELETE FROM study_group WHERE id = :id")
    suspend fun deleteGroup(id: Long)

    @Query("DELETE FROM study_group_app WHERE group_id = :groupId")
    suspend fun clearApps(groupId: Long)

    @Query("DELETE FROM study_group_app WHERE package_name IN (:packages)")
    suspend fun removePackages(packages: List<String>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertApps(list: List<StudyGroupAppEntity>)

    @Upsert
    suspend fun upsertGoal(entity: GroupGoalEntity)

    @Query("DELETE FROM group_goal WHERE group_id = :groupId AND effective_date > :date")
    suspend fun deleteGoalsAfter(groupId: Long, date: String)

    @Query("UPDATE manual_session SET group_id = NULL WHERE group_id = :groupId")
    suspend fun detachManual(groupId: Long)

    @Query("SELECT COALESCE(MAX(sort_order), -1) FROM study_group")
    suspend fun maxSortOrder(): Int
}
