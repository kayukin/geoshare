package page.ooooo.geoshare.tests

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import page.ooooo.geoshare.data.database.AppDatabase
import page.ooooo.geoshare.data.database.ConversionCacheEntry

class ConversionCacheDaoTest {
    @Test
    fun insertAndGet_returnsEntry() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.getConversionCacheDao()
            dao.insert(
                ConversionCacheEntry(
                    key = "key",
                    inputId = "input",
                    match = "match",
                    points = "[]",
                    createdAt = 1,
                )
            )
            assertEquals(
                ConversionCacheEntry(
                    key = "key",
                    inputId = "input",
                    match = "match",
                    points = "[]",
                    createdAt = 1,
                    uid = 1,
                ),
                dao.getByKey("key"),
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun deleteOlderThan_removesOnlyOldEntries() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.getConversionCacheDao()
            dao.insert(entry("old", createdAt = 1))
            dao.insert(entry("new", createdAt = 2))
            dao.deleteOlderThan(2)
            assertNull(dao.getByKey("old"))
            assertEquals("new", dao.getByKey("new")?.key)
        } finally {
            db.close()
        }
    }

    private fun entry(key: String, createdAt: Long) = ConversionCacheEntry(
        key = key,
        inputId = "input",
        match = "match",
        points = "[]",
        createdAt = createdAt,
    )
}
