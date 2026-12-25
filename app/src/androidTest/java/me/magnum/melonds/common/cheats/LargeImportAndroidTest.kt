package me.magnum.melonds.common.cheats

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Debug
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import me.magnum.melonds.database.MelonDatabase
import me.magnum.melonds.database.entities.CheatStatusUpdate
import me.magnum.melonds.impl.RoomCheatsRepository
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.SequenceInputStream
import java.util.Collections
import java.util.Locale
import java.util.UUID

/** Explicit opt-in. Exercises streaming SAX, bounded hand-off and Room with a disposable database. */
@RunWith(AndroidJUnit4::class)
class LargeImportAndroidTest {
    private fun input(): ProgressTrackerInputStream {
        val note = "n".repeat(114)
        val row = "<cheat><name>Test</name><note>$note</note><codes>00000000 00000000</codes></cheat>"
        val body = (("<folder><name>Set</name>" + row.repeat(25) + "</folder>").repeat(40) +
            "</game>").toByteArray()
        val pieces = sequence {
            yield(ByteArrayInputStream("<codelist><name>Test</name>".toByteArray()))
            repeat(710) { id ->
                val game = String.format(Locale.ROOT, "<game><name>Game %d</name><gameid>T%03d %08X</gameid>", id, id, id)
                yield(ByteArrayInputStream(game.toByteArray()))
                yield(ByteArrayInputStream(body))
            }
            yield(ByteArrayInputStream("</codelist>".toByteArray()))
        }
        return ProgressTrackerInputStream(SequenceInputStream(Collections.enumeration(pieces.toList())))
    }

    @Test(timeout = 240000)
    fun normalHeapStreamsLargeCatalogAndRollsBackInterruptedReplacement() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("largeImport") == "true")
        val app = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(0, app.applicationInfo.flags and ApplicationInfo.FLAG_LARGE_HEAP)
        val name = "import-" + UUID.randomUUID()
        val db = Room.databaseBuilder(app, MelonDatabase::class.java, name).build()
        try {
            val repo = RoomCheatsRepository(app, db)
            val runtime = Runtime.getRuntime()
            var used = 0L
            var pss = 0L
            var games = 0
            val stream = input()
            repo.replaceImportedCheats(XmlCheatDatabaseParser().importEvents(stream) {
                if (++games % 10 == 0) {
                    used = maxOf(used, runtime.totalMemory() - runtime.freeMemory())
                    pss = maxOf(pss, Debug.getPss())
                }
            })
            assertEquals(710, games)
            fun count() = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM cheat").use {
                check(it.moveToFirst())
                it.getInt(0)
            }
            assertEquals(710000, count())
            val first = requireNotNull(db.cheatDao().getCheat(1))
            db.cheatDao().updateCheatsStatus(listOf(CheatStatusUpdate(1L, true)))
            val failure = runCatching {
                repo.replaceImportedCheats(XmlCheatDatabaseParser(400000L).importEvents(input()) {})
            }.exceptionOrNull()
            check(failure != null && generateSequence(failure) { it.cause }.any {
                it.message?.contains("Input exceeds") == true
            }) { "Expected input byte limit, got $failure" }
            assertEquals(710000, count())
            assertEquals(first.copy(enabled = true), db.cheatDao().getCheat(1))
            Log.i("UDImport", "rows=710000 bytes=${stream.totalReadBytes} samples=${games / 10} " +
                "maxJavaBytes=$used heapLimit=${runtime.maxMemory()} maxPssKiB=$pss rollback=true")
        } finally {
            db.close()
            app.deleteDatabase(name)
        }
        Unit
    }
}
