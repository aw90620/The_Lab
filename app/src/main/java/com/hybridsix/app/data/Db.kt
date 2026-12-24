package com.hybridsix.app.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** One logged set. id = "cycle|week|day|exerciseId|setIndex". kg and reps are kept as typed. */
@Serializable
@Entity(tableName = "set_log")
data class SetLog(
    @PrimaryKey val id: String,
    val cycle: Int, val week: Int, val day: String, val exerciseId: String, val setIndex: Int,
    val kg: String = "", val reps: String = "", val done: Boolean = false, val ts: Long = 0,
    @ColumnInfo(defaultValue = "athx") val plan: String = "athx",
    /** Reps in reserve as logged, "" if not. */
    @ColumnInfo(defaultValue = "") val rir: String = "",
) {
    val isWarmup get() = exerciseId.startsWith("wu:")
    companion object {
        fun id(plan: String, cycle: Int, week: Int, day: String, ex: String, i: Int) = "$plan|$cycle|$week|$day|$ex|$i"
    }
}

/** Per-day session: done flag plus the conditioning and run result fields. id = "cycle|week|day". */
@Serializable
@Entity(tableName = "session_log")
data class SessionLog(
    @PrimaryKey val id: String,
    val cycle: Int, val week: Int, val day: String,
    val done: Boolean = false,
    val condTime: String = "", val condRounds: String = "", val condNotes: String = "",
    val runA: String = "", val runDistance: String = "", val runHr: String = "", val runNotes: String = "",
    @ColumnInfo(defaultValue = "athx") val plan: String = "athx",
    /** Rep-by-rep verdicts from the watch's laps: "4:18 on|4:27 on|4:41 slow" then "||summary". */
    @ColumnInfo(defaultValue = "") val runLaps: String = "",
    /** Hyrox simulation / brick splits as JSON (Hyrox.Sim). */
    @ColumnInfo(defaultValue = "") val sim: String = "",
    /** The run / conditioning replaced today ("Stairmaster"), empty when done as planned. */
    @ColumnInfo(defaultValue = "") val runSwap: String = "",
    @ColumnInfo(defaultValue = "") val condSwap: String = "",
    /** What the watch recorded for the day (Garmin file or Health Connect): "sec|hr|maxHr|kcal|sport|km". Longest activity of the day wins. */
    @ColumnInfo(defaultValue = "") val watch: String = "",
    /** The day was skipped on purpose ("Can't do it today"): counts as missed, never as trained. */
    @ColumnInfo(defaultValue = "0") val skipped: Boolean = false,
) {
    companion object { fun id(plan: String, cycle: Int, week: Int, day: String) = "$plan|$cycle|$week|$day" }
}

@Serializable
@Entity(tableName = "recovery_tick")
data class RecoveryTick(@PrimaryKey val id: String, val cycle: Int, val week: Int, val item: Int, val done: Boolean, @ColumnInfo(defaultValue = "athx") val plan: String = "athx") {
    companion object { fun id(plan: String, cycle: Int, week: Int, item: Int) = "$plan|$cycle|$week|$item" }
}

@Serializable
@Entity(tableName = "food")
data class Food(
    @PrimaryKey val id: String, val name: String, val serving: String,
    val protein: Double, val carbs: Double, val fat: Double, val note: String = "", val builtIn: Boolean = false,
)

@Serializable
@Entity(tableName = "food_entry")
data class FoodEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String, val foodId: String, val name: String, val servings: Double,
    val protein: Double, val carbs: Double, val fat: Double, val ts: Long,
)

@Serializable
@Entity(tableName = "check_in")
data class CheckInRow(
    @PrimaryKey val id: String, val cycle: Int, val week: Int,
    val avgWeight: String = "", val avgSleep: String = "", val energy: String = "", val soreness: String = "",
    val avgProtein: String = "", val best: String = "", val applied: String = "",
    @ColumnInfo(defaultValue = "athx") val plan: String = "athx",
) {
    companion object { fun id(plan: String, cycle: Int, week: Int) = "$plan|$cycle|$week" }
}

@Serializable
@Entity(tableName = "photo")
data class Photo(@PrimaryKey(autoGenerate = true) val id: Long = 0, val date: String, val file: String, val note: String = "", val weightKg: String = "")

@Serializable
@Entity(tableName = "time_trial")
data class TimeTrial(@PrimaryKey val id: String, val cycle: Int, val week1: String = "", val week6: String = "", @ColumnInfo(defaultValue = "athx") val plan: String = "athx")

@Dao
interface LogDao {
    @Query("SELECT * FROM set_log WHERE plan = :plan AND cycle = :cycle AND week = :week AND day = :day")
    fun sets(plan: String, cycle: Int, week: Int, day: String): Flow<List<SetLog>>
    @Query("SELECT * FROM set_log WHERE plan = :plan AND cycle = :cycle")
    fun allSets(plan: String, cycle: Int): Flow<List<SetLog>>
    @Query("SELECT * FROM set_log")
    suspend fun allSetsOnce(): List<SetLog>
    @Upsert suspend fun upsert(s: SetLog)
    @Upsert suspend fun upsertSets(s: List<SetLog>)

    @Query("SELECT * FROM session_log WHERE plan = :plan AND cycle = :cycle")
    fun sessions(plan: String, cycle: Int): Flow<List<SessionLog>>
    @Query("SELECT * FROM session_log") suspend fun allSessionsOnce(): List<SessionLog>
    @Upsert suspend fun upsert(s: SessionLog)
    @Upsert suspend fun upsertSessions(s: List<SessionLog>)

    @Query("SELECT * FROM recovery_tick WHERE plan = :plan AND cycle = :cycle")
    fun recovery(plan: String, cycle: Int): Flow<List<RecoveryTick>>
    @Query("SELECT * FROM recovery_tick") suspend fun allRecoveryOnce(): List<RecoveryTick>
    @Query("SELECT * FROM photo ORDER BY date, id") fun photos(): Flow<List<Photo>>
    @Insert suspend fun insert(p: Photo)
    @Update suspend fun update(p: Photo)
    @Delete suspend fun delete(p: Photo)

    @Upsert suspend fun upsert(t: RecoveryTick)
    @Upsert suspend fun upsertTicks(t: List<RecoveryTick>)

    @Query("SELECT * FROM food ORDER BY builtIn DESC, name") fun foods(): Flow<List<Food>>
    @Query("SELECT COUNT(*) FROM food") suspend fun foodCount(): Int
    @Query("SELECT * FROM food") suspend fun foodsOnce(): List<Food>
    @Upsert suspend fun upsertFoods(f: List<Food>)
    @Delete suspend fun delete(f: Food)

    @Query("SELECT * FROM food_entry WHERE date = :date ORDER BY ts") fun entries(date: String): Flow<List<FoodEntry>>
    @Query("SELECT * FROM food_entry WHERE date BETWEEN :from AND :to") fun entriesBetween(from: String, to: String): Flow<List<FoodEntry>>
    @Query("SELECT * FROM food_entry") suspend fun allEntriesOnce(): List<FoodEntry>
    @Insert suspend fun insert(e: FoodEntry)
    @Insert suspend fun insertEntries(e: List<FoodEntry>)
    @Delete suspend fun delete(e: FoodEntry)

    @Query("SELECT * FROM check_in WHERE plan = :plan AND cycle = :cycle") fun checkIns(plan: String, cycle: Int): Flow<List<CheckInRow>>
    @Query("SELECT * FROM check_in") fun allCheckIns(): Flow<List<CheckInRow>>
    @Query("SELECT * FROM check_in") suspend fun allCheckInsOnce(): List<CheckInRow>
    @Upsert suspend fun upsert(c: CheckInRow)
    @Upsert suspend fun upsertCheckIns(c: List<CheckInRow>)

    @Query("SELECT * FROM time_trial WHERE plan = :plan AND cycle = :cycle") fun timeTrial(plan: String, cycle: Int): Flow<TimeTrial?>
    @Query("SELECT * FROM time_trial") suspend fun allTimeTrialsOnce(): List<TimeTrial>
    @Upsert suspend fun upsert(t: TimeTrial)
    @Upsert suspend fun upsertTimeTrials(t: List<TimeTrial>)

    @Query("DELETE FROM set_log") suspend fun clearSets()
    @Query("DELETE FROM session_log") suspend fun clearSessions()
    @Query("DELETE FROM recovery_tick") suspend fun clearRecovery()
    @Query("DELETE FROM food_entry") suspend fun clearEntries()
    @Query("DELETE FROM check_in") suspend fun clearCheckIns()
    @Query("DELETE FROM time_trial") suspend fun clearTimeTrials()
}

@Database(
    entities = [SetLog::class, SessionLog::class, RecoveryTick::class, Food::class, FoodEntry::class, CheckInRow::class, TimeTrial::class, Photo::class],
    version = 9, exportSchema = false,
)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): LogDao
    companion object {
        private val M1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                listOf("set_log", "session_log", "recovery_tick", "check_in", "time_trial").forEach {
                    db.execSQL("ALTER TABLE $it ADD COLUMN plan TEXT NOT NULL DEFAULT 'athx'")
                }
            }
        }
        private val M2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("ALTER TABLE set_log ADD COLUMN rir TEXT NOT NULL DEFAULT ''") }
        }
        private val M3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("CREATE TABLE IF NOT EXISTS photo (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, date TEXT NOT NULL, file TEXT NOT NULL, note TEXT NOT NULL, weightKg TEXT NOT NULL)") }
        }
        private val M8_9 = object : androidx.room.migration.Migration(8, 9) { override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("ALTER TABLE session_log ADD COLUMN skipped INTEGER NOT NULL DEFAULT 0") } }
        private val M7_8 = object : androidx.room.migration.Migration(7, 8) { override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("ALTER TABLE session_log ADD COLUMN watch TEXT NOT NULL DEFAULT ''") } }
        private val M6_7 = object : androidx.room.migration.Migration(6, 7) { override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("ALTER TABLE session_log ADD COLUMN runSwap TEXT NOT NULL DEFAULT ''"); db.execSQL("ALTER TABLE session_log ADD COLUMN condSwap TEXT NOT NULL DEFAULT ''") } }
        private val M5_6 = object : androidx.room.migration.Migration(5, 6) { override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("ALTER TABLE session_log ADD COLUMN sim TEXT NOT NULL DEFAULT ''") } }
        private val M4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("ALTER TABLE session_log ADD COLUMN runLaps TEXT NOT NULL DEFAULT ''") }
        }
        fun build(context: Context): AppDb =
            Room.databaseBuilder(context, AppDb::class.java, "hybridsix.db").addMigrations(M1_2, M2_3, M3_4, M4_5, M5_6, M6_7, M7_8, M8_9).fallbackToDestructiveMigration().build()
    }
}
