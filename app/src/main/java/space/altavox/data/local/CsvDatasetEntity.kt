package space.altavox.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One offline CSV workspace per business. This table is isolated from POS ledger entities.
 * The raw CSV is retained locally so the dataset can be reopened without the original file.
 */
@Entity(tableName = "bi_csv_datasets")
data class CsvDatasetEntity(
    @PrimaryKey val businessId: String,
    val fileName: String,
    val csvContent: String,
    val rowCount: Int,
    val importedEpochMs: Long = System.currentTimeMillis()
)
