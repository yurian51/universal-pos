package space.altavox.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "service_orders", indices = [Index(value = ["businessId", "createdEpochMs"])])
data class ServiceOrderEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val orderNumber: String,
    val customerId: String,
    val customerName: String,
    val customerPhone: String,
    val serviceProductId: String,
    val serviceName: String,
    val serviceCategory: String,
    val quantity: Long,
    val unit: String,
    val paperSize: String,
    val paperType: String,
    val printSides: String,
    val colourMode: String,
    val pageCount: Long,
    val copyCount: Long,
    val finishingJson: String,
    val eventDateIso: String,
    val dueDateIso: String,
    val designNotes: String,
    val customerInstructions: String,
    val quotedAmountMinor: Long,
    val depositAmountMinor: Long,
    val balanceAmountMinor: Long,
    val status: String,
    val statusNote: String,
    val createdEpochMs: Long,
    val updatedEpochMs: Long
)
