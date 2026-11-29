package com.harugon.manalog.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** v1.0.0（DB v1）の利用者が v2（学習グループ）・v3（勉強タイマー）へ更新してもデータが残ること */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], application = android.app.Application::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), ManaLogDatabase::class.java)

    @Test
    fun migrate1To2KeepsData() {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL("INSERT INTO tracked_app (package_name, display_name, registered_at, disabled_at, enabled) VALUES ('com.duolingo', 'Duolingo', 1000, NULL, 1)")
            db.execSQL("INSERT INTO usage_session (package_name, start_at, end_at, quality, source_event_key, updated_at) VALUES ('com.duolingo', 2000, 62000, 'CLOSED', 'com.duolingo@2000', 3000)")
            db.execSQL("INSERT INTO manual_session (start_at, end_at, memo, created_at, updated_at) VALUES (5000, 65000, '単語', 1, 1)")
            db.execSQL("INSERT INTO goal_setting (effective_date, goal_seconds, created_at) VALUES ('2026-11-01', 600, 1)")
        }
        // Room の自動マイグレーション（AutoMigration 1→2）を適用し、スキーマを検証する
        helper.runMigrationsAndValidate(DB, 2, true).use { db ->
            db.query("SELECT memo, group_id FROM manual_session").use { c ->
                c.moveToFirst()
                assertEquals("単語", c.getString(0))
                assertTrue("既存の手動記録はグループなし", c.isNull(1))
            }
            db.query("SELECT COUNT(*) FROM usage_session").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
            db.query("SELECT COUNT(*) FROM goal_setting").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
            db.query("SELECT COUNT(*) FROM study_group").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        }
    }

    @Test
    fun migrate2To3KeepsManualRecordsAsManual() {
        helper.createDatabase(DB3, 2).use { db ->
            db.execSQL("INSERT INTO study_group (id, name, color_key, sort_order, created_at) VALUES (1, '英語', 'blue', 0, 1)")
            db.execSQL("INSERT INTO manual_session (start_at, end_at, memo, created_at, updated_at, group_id) VALUES (5000, 65000, '単語', 1, 1, 1)")
        }
        // v3：勉強タイマー（manual_session.source の追加）
        helper.runMigrationsAndValidate(DB3, 3, true).use { db ->
            db.query("SELECT memo, group_id, source FROM manual_session").use { c ->
                c.moveToFirst()
                assertEquals("単語", c.getString(0))
                assertEquals(1L, c.getLong(1))
                assertEquals("既存の記録は手入力として扱う", "MANUAL", c.getString(2))
            }
        }
    }

    private companion object {
        const val DB3 = "migration-test-3"
        const val DB = "migration-test"
    }
}
