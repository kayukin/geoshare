package page.ooooo.geoshare.data.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update

@Entity(
    indices = [
        Index(value = ["cid"]),
        Index(value = ["featureId"]),
        Index(value = ["placeId"]),
    ],
)
data class GoogleMapsPlaceCacheEntry(
    val cid: String? = null,
    val featureId: String? = null,
    val placeId: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val zoom: Double? = null,
    val placeName: String? = null,
    val createdAt: Long,
    val coordinatesCreatedAt: Long? = null,
    val source: String = "URI",
    @PrimaryKey(autoGenerate = true)
    val uid: Long = 0,
)

@Entity(
    foreignKeys = [
        ForeignKey(
            entity = GoogleMapsPlaceCacheEntry::class,
            parentColumns = ["uid"],
            childColumns = ["placeCacheUid"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["url"], unique = true),
        Index(value = ["placeCacheUid"]),
    ],
)
data class GoogleMapsPlaceAlias(
    val url: String,
    val placeCacheUid: Long,
    @PrimaryKey(autoGenerate = true)
    val uid: Long = 0,
)

@Dao
interface GoogleMapsPlaceCacheDao {
    @Query("SELECT * FROM GoogleMapsPlaceCacheEntry WHERE cid = :cid LIMIT 1")
    suspend fun getByCid(cid: String): GoogleMapsPlaceCacheEntry?

    @Query("SELECT * FROM GoogleMapsPlaceCacheEntry WHERE featureId = :featureId LIMIT 1")
    suspend fun getByFeatureId(featureId: String): GoogleMapsPlaceCacheEntry?

    @Query("SELECT * FROM GoogleMapsPlaceCacheEntry WHERE placeId = :placeId LIMIT 1")
    suspend fun getByPlaceId(placeId: String): GoogleMapsPlaceCacheEntry?

    @Query(
        """
        SELECT p.* FROM GoogleMapsPlaceCacheEntry p
        INNER JOIN GoogleMapsPlaceAlias a ON a.placeCacheUid = p.uid
        WHERE a.`url` = :url
        LIMIT 1
        """
    )
    suspend fun getByUrl(url: String): GoogleMapsPlaceCacheEntry?

    @Insert
    suspend fun insertPlace(place: GoogleMapsPlaceCacheEntry): Long

    @Update
    suspend fun updatePlace(place: GoogleMapsPlaceCacheEntry)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlias(alias: GoogleMapsPlaceAlias)

    @Query(
        """
        DELETE FROM GoogleMapsPlaceCacheEntry
        WHERE coordinatesCreatedAt IS NOT NULL
            AND coordinatesCreatedAt < :threshold
            AND cid IS NULL
            AND featureId IS NULL
            AND placeId IS NULL
        """
    )
    suspend fun deleteExpiredAnonymousPlaces(threshold: Long)

    @Query(
        """
        UPDATE GoogleMapsPlaceCacheEntry
        SET latitude = NULL, longitude = NULL, zoom = NULL, placeName = NULL, coordinatesCreatedAt = NULL
        WHERE coordinatesCreatedAt IS NOT NULL AND coordinatesCreatedAt < :threshold
        """
    )
    suspend fun clearExpiredCoordinates(threshold: Long)

    @Query("DELETE FROM GoogleMapsPlaceCacheEntry")
    suspend fun deleteAll()
}
