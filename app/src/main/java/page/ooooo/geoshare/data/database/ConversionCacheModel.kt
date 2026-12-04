package page.ooooo.geoshare.data.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(
    indices = [
        Index(value = ["key"], unique = true),
    ],
)
data class ConversionCacheEntry(
    val key: String,
    val inputId: String,
    val match: String,
    val points: String,
    val createdAt: Long,
    @PrimaryKey(autoGenerate = true)
    val uid: Int = 0,
)

@Dao
interface ConversionCacheDao {
    @Query("SELECT * FROM conversioncacheentry WHERE `key` = :key LIMIT 1")
    suspend fun getByKey(key: String): ConversionCacheEntry?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ConversionCacheEntry): Long

    @Query("DELETE FROM conversioncacheentry WHERE `key` = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM conversioncacheentry WHERE createdAt < :threshold")
    suspend fun deleteOlderThan(threshold: Long)

    @Query("DELETE FROM conversioncacheentry")
    suspend fun deleteAll()
}
