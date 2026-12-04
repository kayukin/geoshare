package page.ooooo.geoshare.data.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        Server::class,
        Link::class,
        ConversionCacheEntry::class,
        GoogleMapsPlaceCacheEntry::class,
        GoogleMapsPlaceAlias::class,
    ],
    version = 17,
    autoMigrations = [
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 15, to = 16),
        AutoMigration(from = 16, to = 17),
    ]
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun getLinkDao(): LinkDao
    abstract fun getServerDao(): ServerDao
    abstract fun getConversionCacheDao(): ConversionCacheDao
    abstract fun getGoogleMapsPlaceCacheDao(): GoogleMapsPlaceCacheDao
}
