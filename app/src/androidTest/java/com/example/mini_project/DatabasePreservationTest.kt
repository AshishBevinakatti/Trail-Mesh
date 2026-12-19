package com.example.mini_project

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mini_project.data.database.DatabaseOpenException
import com.example.mini_project.data.database.TrailMeshDatabase
import java.util.UUID
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabasePreservationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun newDatabaseOpensNormally() = isolated { name ->
        TrailMeshDatabase.openDatabase(context, name).use { helper ->
            assertEquals(TrailMeshDatabase.DATABASE_VERSION, helper.writableDatabase.version)
        }
    }

    @Test fun corruptDatabaseRemainsOnDisk() = isolated { name ->
        val file = context.getDatabasePath(name)
        checkNotNull(file.parentFile).mkdirs()
        val original = ByteArray(4096) { 0x41 }
        file.writeBytes(original)
        assertBlocked(name)
        assertArrayEquals(original, file.readBytes())
    }

    @Test fun newerSchemaIsNotReset() = isolated { name ->
        preserveVersionAndRow(name, TrailMeshDatabase.DATABASE_VERSION + 1)
    }

    @Test fun failedMigrationKeepsOriginalRowsAndVersion() = isolated { name ->
        preserveVersionAndRow(name, 1)
    }

    private fun preserveVersionAndRow(name: String, version: Int) {
        context.openOrCreateDatabase(name, 0, null).use { db ->
            db.execSQL("CREATE TABLE sentinel (value TEXT NOT NULL)")
            db.execSQL("INSERT INTO sentinel VALUES ('keep this row')")
            db.version = version
        }
        assertBlocked(name)
        val path = context.getDatabasePath(name).path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(version, db.version)
            db.rawQuery("SELECT value FROM sentinel", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("keep this row", cursor.getString(0))
            }
        }
    }

    private fun assertBlocked(name: String) {
        val error = runCatching {
            TrailMeshDatabase.openDatabase(context, name).close()
        }.exceptionOrNull()
        assertTrue("Expected DatabaseOpenException, was $error", error is DatabaseOpenException)
    }

    private inline fun isolated(test: (String) -> Unit) {
        val name = "db-preservation-${UUID.randomUUID()}.db"
        try {
            test(name)
        } finally {
            context.deleteDatabase(name)
        }
    }
}
