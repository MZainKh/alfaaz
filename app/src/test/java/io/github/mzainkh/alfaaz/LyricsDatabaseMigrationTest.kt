package io.github.mzainkh.alfaaz

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import org.robolectric.RuntimeEnvironment
import io.github.mzainkh.alfaaz.lyrics.LyricsDatabase
import io.github.mzainkh.alfaaz.lyrics.LyricsEntity
import io.github.mzainkh.alfaaz.lyrics.MIGRATION_1_2
import io.github.mzainkh.alfaaz.lyrics.MIGRATION_2_3
import io.github.mzainkh.alfaaz.lyrics.MIGRATION_3_4
import io.github.mzainkh.alfaaz.lyrics.OffsetEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Upgrading from older databases keeps the cached lyrics and the user's offsets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LyricsDatabaseMigrationTest {
    private val context = RuntimeEnvironment.getApplication() as Context
    private val name = "migration-test.db"
    private var database: LyricsDatabase? = null

    @After
    fun close() {
        database?.close()
        context.deleteDatabase(name)
    }

    @Test
    fun version1MovesOffsetsToTheirOwnTable() = runTest {
        // Version 1 exactly as Room created it (app/schemas/.../1.json).
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `lyrics` (`trackKey` TEXT NOT NULL, `synced` TEXT, `plain` TEXT, " +
                    "`instrumental` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, `offsetMs` INTEGER NOT NULL, PRIMARY KEY(`trackKey`))",
            )
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'bd6d22468fc193faf07325e3d600b583')")
            db.execSQL("INSERT INTO lyrics VALUES ('a|one|200', '[00:01.00] la', NULL, 0, 5, 700)")
            db.execSQL("INSERT INTO lyrics VALUES ('b|two|180', NULL, 'plain', 0, 6, 0)")
            db.version = 1
        }

        val dao = open().lyrics()
        assertEquals("[00:01.00] la", dao.find("a|one|200")?.synced)
        assertEquals("plain", dao.find("b|two|180")?.plain)
        assertEquals(700L, dao.offset("a|one|200"))
        assertNull(dao.offset("b|two|180"))
    }

    @Test
    fun version2KeepsOffsetsAndCanTrimThem() = runTest {
        // Version 2 exactly as Room created it (app/schemas/.../2.json).
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `lyrics` (`trackKey` TEXT NOT NULL, `synced` TEXT, `plain` TEXT, " +
                    "`instrumental` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`trackKey`))",
            )
            db.execSQL("CREATE TABLE IF NOT EXISTS `offsets` (`trackKey` TEXT NOT NULL, `offsetMs` INTEGER NOT NULL, PRIMARY KEY(`trackKey`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'd4b9ab9d9ac9b1dda879ce653f5f077c')")
            db.execSQL("INSERT INTO lyrics VALUES ('a|one|200', '[00:01.00] la', NULL, 0, 5)")
            db.execSQL("INSERT INTO offsets VALUES ('a|one|200', 700)")
            db.version = 2
        }

        val dao = open().lyrics()
        assertEquals("[00:01.00] la", dao.find("a|one|200")?.synced)
        assertEquals(700L, dao.offset("a|one|200"))

        // Offsets from before the upgrade count as the oldest, so they go first.
        dao.upsertOffset(OffsetEntity("b|two|180", 100, changedAt = 10))
        dao.upsertOffset(OffsetEntity("c|three|90", 200, changedAt = 20))
        assertEquals(3, dao.countOffsets())
        dao.trimOffsets(2)
        assertNull(dao.offset("a|one|200"))
        assertEquals(100L, dao.offset("b|two|180"))
        assertEquals(200L, dao.offset("c|three|90"))
    }

    @Test
    fun version3KeepsEverySongUnpickedAndTrimsPicksLast() = runTest {
        // Version 3 exactly as Room created it (app/schemas/.../3.json).
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `lyrics` (`trackKey` TEXT NOT NULL, `synced` TEXT, `plain` TEXT, " +
                    "`instrumental` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`trackKey`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `offsets` (`trackKey` TEXT NOT NULL, `offsetMs` INTEGER NOT NULL, " +
                    "`changedAt` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`trackKey`))",
            )
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '3208a7ab7885dfc34815747d9992a70b')")
            db.execSQL("INSERT INTO lyrics VALUES ('a|one|200', '[00:01.00] la', NULL, 0, 5)")
            db.version = 3
        }

        val dao = open().lyrics()
        val old = dao.find("a|one|200")!!
        assertEquals("[00:01.00] la", old.synced)
        assertNull(old.lrclibId)
        assertFalse(old.picked)

        // A pick fetched longest ago still outlasts newer songs that weren't picked.
        dao.upsert(LyricsEntity("p|picked|100", null, "by hand", false, fetchedAt = 1, lrclibId = 42, picked = true))
        dao.upsert(LyricsEntity("b|two|180", null, "plain", false, fetchedAt = 10, lrclibId = 7))
        dao.trim(2)
        assertNull(dao.find("a|one|200"))
        assertEquals(42L, dao.find("p|picked|100")?.lrclibId)
        assertTrue(dao.find("p|picked|100")!!.picked)
        assertEquals(7L, dao.find("b|two|180")?.lrclibId)
    }

    private fun open(): LyricsDatabase = Room.databaseBuilder(context, LyricsDatabase::class.java, name)
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
        .allowMainThreadQueries()
        .build()
        .also { database = it }
}
