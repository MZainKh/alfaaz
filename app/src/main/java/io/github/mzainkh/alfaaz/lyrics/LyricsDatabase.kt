package io.github.mzainkh.alfaaz.lyrics

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** A row with no lyrics and `instrumental = false` records that LRCLIB had nothing. */
@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val trackKey: String,
    val synced: String?,
    val plain: String?,
    val instrumental: Boolean,
    val fetchedAt: Long,
    /** The LRCLIB record these lyrics came from; null for a miss and for rows cached before version 4. */
    val lrclibId: Long? = null,
    /** Chosen by the user in Search lyrics. Refresh fetches the same record again instead of matching anew. */
    @ColumnInfo(defaultValue = "0") val picked: Boolean = false,
)

/**
 * The user's timing correction for a song. Kept apart from the cache, so evicting lyrics never loses it. It has
 * its own limit instead, by [changedAt], since the rows also record which songs were played.
 */
@Entity(tableName = "offsets")
data class OffsetEntity(
    @PrimaryKey val trackKey: String,
    val offsetMs: Long,
    // Rows from version 2 have no time, so they count as the oldest.
    @ColumnInfo(defaultValue = "0") val changedAt: Long,
)

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE trackKey = :trackKey")
    suspend fun find(trackKey: String): LyricsEntity?

    @Upsert
    suspend fun upsert(entity: LyricsEntity)

    @Query("SELECT offsetMs FROM offsets WHERE trackKey = :trackKey")
    suspend fun offset(trackKey: String): Long?

    @Upsert
    suspend fun upsertOffset(entity: OffsetEntity)

    @Query("DELETE FROM offsets WHERE trackKey = :trackKey")
    suspend fun deleteOffset(trackKey: String)

    @Query("SELECT COUNT(*) FROM offsets")
    suspend fun countOffsets(): Int

    /** Keeps the [keep] most recently changed offsets. */
    @Query("DELETE FROM offsets WHERE trackKey NOT IN (SELECT trackKey FROM offsets ORDER BY changedAt DESC LIMIT :keep)")
    suspend fun trimOffsets(keep: Int)

    @Query("SELECT COUNT(*) FROM lyrics")
    suspend fun count(): Int

    /** Keeps the [keep] most recently fetched songs, picked ones first: a lost pick would bring back the wrong song. */
    @Query(
        "DELETE FROM lyrics WHERE trackKey NOT IN " +
            "(SELECT trackKey FROM lyrics ORDER BY picked DESC, fetchedAt DESC LIMIT :keep)",
    )
    suspend fun trim(keep: Int)

    @Query("DELETE FROM lyrics")
    suspend fun deleteLyrics()

    @Query("DELETE FROM offsets")
    suspend fun deleteOffsets()

    @Transaction
    suspend fun clear() {
        deleteLyrics()
        deleteOffsets()
    }
}

@Database(entities = [LyricsEntity::class, OffsetEntity::class], version = 4, exportSchema = true)
abstract class LyricsDatabase : RoomDatabase() {
    abstract fun lyrics(): LyricsDao
}

/** Version 1 kept offsets in the lyrics table. They move to their own table; the column goes. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `offsets` (`trackKey` TEXT NOT NULL, `offsetMs` INTEGER NOT NULL, PRIMARY KEY(`trackKey`))")
        db.execSQL("INSERT INTO offsets (trackKey, offsetMs) SELECT trackKey, offsetMs FROM lyrics WHERE offsetMs != 0")
        db.execSQL(
            "CREATE TABLE `lyrics_new` (`trackKey` TEXT NOT NULL, `synced` TEXT, `plain` TEXT, " +
                "`instrumental` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`trackKey`))",
        )
        db.execSQL("INSERT INTO lyrics_new SELECT trackKey, synced, plain, instrumental, fetchedAt FROM lyrics")
        db.execSQL("DROP TABLE lyrics")
        db.execSQL("ALTER TABLE lyrics_new RENAME TO lyrics")
    }
}

/** Version 3 records when each offset changed, so the table can be kept to a limit. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE offsets ADD COLUMN `changedAt` INTEGER NOT NULL DEFAULT 0")
    }
}

/** Version 4 records which LRCLIB record each song came from, and which ones the user picked. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE lyrics ADD COLUMN `lrclibId` INTEGER")
        db.execSQL("ALTER TABLE lyrics ADD COLUMN `picked` INTEGER NOT NULL DEFAULT 0")
    }
}
