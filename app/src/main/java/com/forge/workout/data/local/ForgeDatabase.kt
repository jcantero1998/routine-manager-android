package com.forge.workout.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ExerciseEntity::class,
        RoutineEntity::class,
        RoutineExerciseEntity::class,
        WorkoutSessionEntity::class,
        SessionEntryEntity::class,
        LoggedSetEntity::class,
        BodyweightEntryEntity::class,
        BodyMeasurementEntryEntity::class,
        MesocycleEntity::class,
        SyncOutboxEntity::class,
        SyncTombstoneEntity::class,
        SyncCursorEntity::class,
        UserProfileEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class ForgeDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun routineDao(): RoutineDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun metricsDao(): MetricsDao
    abstract fun mesocycleDao(): MesocycleDao
    abstract fun syncOutboxDao(): SyncOutboxDao
    abstract fun syncTombstoneDao(): SyncTombstoneDao
    abstract fun syncCursorDao(): SyncCursorDao
    abstract fun userProfileDao(): UserProfileDao

    companion object {
        const val DATABASE_NAME = "forge_workout.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE routines ADD COLUMN automatic INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN mesocycleId TEXT")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN mesoWeekIndex INTEGER")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN mesoDay INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_sessions_mesocycleId ON workout_sessions(mesocycleId)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS mesocycles (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        startDate INTEGER,
                        weekCount INTEGER NOT NULL,
                        baseWeek TEXT NOT NULL,
                        weekOverrides TEXT NOT NULL,
                        progression TEXT NOT NULL,
                        isArchived INTEGER NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_outbox (
                        outboxKey TEXT NOT NULL PRIMARY KEY,
                        tableName TEXT NOT NULL,
                        entityId TEXT NOT NULL,
                        op TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        deletedAt INTEGER,
                        enqueuedAt INTEGER NOT NULL,
                        attempts INTEGER NOT NULL,
                        lastError TEXT,
                        fatal INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_outbox_tableName ON sync_outbox(tableName)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_outbox_fatal_enqueuedAt ON sync_outbox(fatal, enqueuedAt)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_tombstones (
                        tombstoneKey TEXT NOT NULL PRIMARY KEY,
                        tableName TEXT NOT NULL,
                        entityId TEXT NOT NULL,
                        deletedAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_tombstones_tableName ON sync_tombstones(tableName)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_cursors (
                        tableName TEXT NOT NULL PRIMARY KEY,
                        lastUpdatedAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS user_profiles (
                        id TEXT NOT NULL PRIMARY KEY,
                        displayName TEXT NOT NULL,
                        avatarUrl TEXT,
                        locale TEXT,
                        isTrainer INTEGER NOT NULL,
                        trainerBusinessName TEXT,
                        trainerBio TEXT,
                        trainerBrandColor TEXT,
                        trainerCertificationsJson TEXT,
                        profileCreatedAt INTEGER NOT NULL,
                        profileUpdatedAt INTEGER NOT NULL,
                        trainerCreatedAt INTEGER,
                        trainerUpdatedAt INTEGER
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE routine_exercises ADD COLUMN supersetGroup TEXT")
                db.execSQL("ALTER TABLE session_entries ADD COLUMN supersetGroup TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE logged_sets ADD COLUMN rightWeightKg REAL")
                db.execSQL("ALTER TABLE logged_sets ADD COLUMN rightReps INTEGER")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE routine_exercises ADD COLUMN tabataWorkSeconds INTEGER")
                db.execSQL("ALTER TABLE routine_exercises ADD COLUMN tabataRestSeconds INTEGER")
                db.execSQL("ALTER TABLE routine_exercises ADD COLUMN tabataRounds INTEGER")
                db.execSQL("ALTER TABLE session_entries ADD COLUMN tabataWorkSeconds INTEGER")
                db.execSQL("ALTER TABLE session_entries ADD COLUMN tabataRestSeconds INTEGER")
                db.execSQL("ALTER TABLE session_entries ADD COLUMN tabataRounds INTEGER")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN modalityConfig TEXT")
                db.execSQL("ALTER TABLE routine_exercises ADD COLUMN kindOverride TEXT")
                db.execSQL("ALTER TABLE routine_exercises ADD COLUMN modalityConfig TEXT")
                db.execSQL("ALTER TABLE session_entries ADD COLUMN modalityConfig TEXT")
                db.execSQL(
                    """
                    UPDATE routine_exercises
                    SET kindOverride = 'TABATA',
                        modalityConfig = '{"tabataWorkSeconds":' || tabataWorkSeconds || ',"tabataRestSeconds":' || COALESCE(tabataRestSeconds, 10) || ',"tabataRounds":' || tabataRounds || '}'
                    WHERE tabataWorkSeconds IS NOT NULL AND tabataWorkSeconds > 0 AND tabataRounds IS NOT NULL AND tabataRounds > 0
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    UPDATE session_entries
                    SET exerciseKindSnapshot = 'TABATA',
                        modalityConfig = '{"tabataWorkSeconds":' || tabataWorkSeconds || ',"tabataRestSeconds":' || COALESCE(tabataRestSeconds, 10) || ',"tabataRounds":' || tabataRounds || '}'
                    WHERE tabataWorkSeconds IS NOT NULL AND tabataWorkSeconds > 0 AND tabataRounds IS NOT NULL AND tabataRounds > 0
                    """.trimIndent(),
                )
            }
        }

        fun create(context: Context): ForgeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                ForgeDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .build()
        }
    }
}
