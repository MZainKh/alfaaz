package io.github.mzainkh.alfaaz

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import org.robolectric.RuntimeEnvironment
import io.github.mzainkh.alfaaz.lyrics.LyricsDatabase
import io.github.mzainkh.alfaaz.lyrics.MIGRATION_1_2
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Upgrading from 0.9.0's database keeps the cached lyrics and the user's offsets. */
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

        val db = Room.databaseBuilder(context, LyricsDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
            .also { database = it }
        val dao = db.lyrics()
        assertEquals("[00:01.00] la", dao.find("a|one|200")?.synced)
        assertEquals("plain", dao.find("b|two|180")?.plain)
        assertEquals(700L, dao.offset("a|one|200"))
        assertNull(dao.offset("b|two|180"))
    }
}
