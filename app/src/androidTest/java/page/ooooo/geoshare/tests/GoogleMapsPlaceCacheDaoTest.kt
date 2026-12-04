package page.ooooo.geoshare.tests

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import page.ooooo.geoshare.data.database.AppDatabase
import page.ooooo.geoshare.data.database.GoogleMapsPlaceAlias
import page.ooooo.geoshare.data.database.GoogleMapsPlaceCacheEntry

class GoogleMapsPlaceCacheDaoTest {
    @Test
    fun insertAndFind_returnsPlaceByUrlAndCid() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.getGoogleMapsPlaceCacheDao()
            val uid = dao.insertPlace(
                GoogleMapsPlaceCacheEntry(
                    cid = "cid",
                    placeName = "Foo",
                    latitude = 1.0,
                    longitude = 2.0,
                    createdAt = 1,
                    coordinatesCreatedAt = 2,
                )
            )
            dao.insertAlias(GoogleMapsPlaceAlias(url = "https://example.com/foo", placeCacheUid = uid))
            assertNotNull(dao.getByUrl("https://example.com/foo"))
            assertEquals("cid", dao.getByCid("cid")?.cid)
        } finally {
            db.close()
        }
    }

    @Test
    fun clearExpiredCoordinates_clearsCoordinates() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.getGoogleMapsPlaceCacheDao()
            dao.insertPlace(
                GoogleMapsPlaceCacheEntry(
                    cid = "cid",
                    placeName = "Foo",
                    latitude = 1.0,
                    longitude = 2.0,
                    createdAt = 1,
                    coordinatesCreatedAt = 2,
                )
            )
            dao.clearExpiredCoordinates(3)
            val place = dao.getByCid("cid")
            assertNotNull(place)
            assertNull(place!!.latitude)
            assertNull(place.longitude)
            assertNull(place.placeName)
        } finally {
            db.close()
        }
    }
}
