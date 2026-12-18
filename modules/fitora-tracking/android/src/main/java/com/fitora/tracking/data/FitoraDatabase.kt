package com.fitora.tracking.data

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers

@Database(
  entities = [
    RunEntity::class,
    LocationSampleEntity::class,
    SplitEntity::class,
    CoachingEventEntity::class,
    ActiveSessionEntity::class,
    SyncOutboxEntity::class,
    PreferencesEntity::class,
  ],
  version = FitoraDatabase.SCHEMA_VERSION,
  exportSchema = false,
)
abstract class FitoraDatabase : RoomDatabase() {
  abstract fun runs(): RunDao
  abstract fun session(): SessionDao
  abstract fun outbox(): OutboxDao
  abstract fun preferences(): PreferencesDao

  companion object {
    const val SCHEMA_VERSION = 1
    private const val NAME = "fitora-tracking.db"

    @Volatile private var instance: FitoraDatabase? = null

    fun get(context: Context): FitoraDatabase =
      instance ?: synchronized(this) {
        instance ?: create(context, NAME).also { instance = it }
      }

    /** Same configuration for the app and for instrumented tests; `name = null` → in-memory. */
    internal fun create(context: Context, name: String?): FitoraDatabase {
      val app = context.applicationContext
      val builder = if (name == null) Room.inMemoryDatabaseBuilder(app, FitoraDatabase::class.java)
      else Room.databaseBuilder(app, FitoraDatabase::class.java, name)
      return builder
        .setDriver(ForeignKeysDriver(AndroidSQLiteDriver()))
        .setQueryCoroutineContext(Dispatchers.IO)
        // No destructive fallback: run history is user data. Future versions add Migrations.
        .build()
    }
  }
}

/**
 * Room 3 does not issue `PRAGMA foreign_keys = ON` (verified from room3-runtime 3.0.3 classes),
 * so enable it on every connection the driver opens. Repository deletes children explicitly too.
 */
internal class ForeignKeysDriver(private val delegate: SQLiteDriver) : SQLiteDriver by delegate {
  override fun open(fileName: String): SQLiteConnection =
    delegate.open(fileName).also { it.execSQL("PRAGMA foreign_keys = ON") }
}
