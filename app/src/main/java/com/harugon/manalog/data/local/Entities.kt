package com.harugon.manalog.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tracked_app")
data class TrackedAppEntity(
    @PrimaryKey @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    /** 計測開始時刻（再登録時は再登録した時刻） */
    @ColumnInfo(name = "registered_at") val registeredAt: Long,
    @ColumnInfo(name = "disabled_at") val disabledAt: Long?,
    val enabled: Boolean,
)

@Entity(
    tableName = "usage_session",
    foreignKeys = [
        ForeignKey(
            entity = TrackedAppEntity::class,
            parentColumns = ["package_name"],
            childColumns = ["package_name"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["source_event_key"], unique = true),
        Index(value = ["package_name"]),
        Index(value = ["start_at"]),
    ],
)
data class UsageSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "start_at") val startAt: Long,
    @ColumnInfo(name = "end_at") val endAt: Long,
    /** CLOSED / OPEN（進行中・暫定）/ CUT（終了イベント欠損で打ち切り） */
    val quality: String,
    @ColumnInfo(name = "source_event_key") val sourceEventKey: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "manual_session", indices = [Index(value = ["start_at"])])
data class ManualSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "start_at") val startAt: Long,
    @ColumnInfo(name = "end_at") val endAt: Long,
    val memo: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** 学習グループ（任意）。グループ削除時は null に戻す */
    @ColumnInfo(name = "group_id") val groupId: Long? = null,
    /** 記録元：MANUAL（手入力）/ TIMER（勉強タイマー） */
    @ColumnInfo(name = "source", defaultValue = "MANUAL") val source: String = ManualSource.MANUAL,
)

object ManualSource {
    const val MANUAL = "MANUAL"
    const val TIMER = "TIMER"
}

/** 日付別の目標。effective_date（yyyy-MM-dd）以降に適用。 */
@Entity(tableName = "goal_setting")
data class GoalSettingEntity(
    @PrimaryKey @ColumnInfo(name = "effective_date") val effectiveDate: String,
    @ColumnInfo(name = "goal_seconds") val goalSeconds: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** イベント取得に成功した区間。未計測と学習なしを区別するために使う。 */
@Entity(tableName = "coverage_interval", indices = [Index(value = ["start_at"])])
data class CoverageIntervalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "start_at") val startAt: Long,
    @ColumnInfo(name = "end_at") val endAt: Long,
)

@Entity(
    tableName = "notification_log",
    indices = [Index(value = ["dedupe_key"], unique = true), Index(value = ["local_date"])],
)
data class NotificationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "local_date") val localDate: String,
    val type: String,
    @ColumnInfo(name = "dedupe_key") val dedupeKey: String,
    @ColumnInfo(name = "sent_at") val sentAt: Long,
    @ColumnInfo(name = "notification_id") val notificationId: Int,
    val status: String,
)

@Entity(tableName = "collection_state")
data class CollectionStateEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "last_success_at") val lastSuccessAt: Long?,
    @ColumnInfo(name = "last_attempt_at") val lastAttemptAt: Long?,
    /** 次回取得開始位置（この時刻の状態を checkpoint_payload に保存） */
    @ColumnInfo(name = "checkpoint_at") val checkpointAt: Long?,
    @ColumnInfo(name = "checkpoint_payload") val checkpointPayload: String?,
    @ColumnInfo(name = "coverage_status") val coverageStatus: String,
)

@Entity(tableName = "rest_day")
data class RestDayEntity(
    @PrimaryKey @ColumnInfo(name = "local_date") val localDate: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** 学習グループ */
@Entity(tableName = "study_group")
data class StudyGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "color_key") val colorKey: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** 学習グループに所属するアプリ（アプリは1グループのみ） */
@Entity(
    tableName = "study_group_app",
    primaryKeys = ["package_name"],
    foreignKeys = [
        ForeignKey(
            entity = StudyGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["group_id"])],
)
data class StudyGroupAppEntity(
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "group_id") val groupId: Long,
)

/** 学習グループの日付別目標（effective_date 以降に適用） */
@Entity(
    tableName = "group_goal",
    primaryKeys = ["group_id", "effective_date"],
    foreignKeys = [
        ForeignKey(
            entity = StudyGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class GroupGoalEntity(
    @ColumnInfo(name = "group_id") val groupId: Long,
    @ColumnInfo(name = "effective_date") val effectiveDate: String,
    @ColumnInfo(name = "goal_seconds") val goalSeconds: Int,
)
