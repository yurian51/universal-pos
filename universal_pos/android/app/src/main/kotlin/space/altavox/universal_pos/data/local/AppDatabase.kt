package space.altavox.universal_pos.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "hybrid_outbox_queue")
data class HybridOutboxEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val idempotencyKey: String,
    val payloadJson: String,
    val status: String,
    val createdAtMs: Long
)

@Dao
interface HybridOutboxDao {
    @Query("SELECT * FROM hybrid_outbox_queue WHERE businessId = :businessId ORDER BY createdAtMs ASC")
    fun observePending(businessId: String): Flow<List<HybridOutboxEntity>>

    @Query("SELECT COUNT(*) FROM hybrid_outbox_queue WHERE businessId = :businessId AND status != 'SYNCED'")
    suspend fun pendingCount(businessId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: HybridOutboxEntity)
}

@Database(
    entities = [
        Product::class,
        HybridOutboxEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun hybridOutboxDao(): HybridOutboxDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "universal_pos_hybrid.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
