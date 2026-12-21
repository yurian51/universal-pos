package space.altavox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.model.PosPermission
import space.altavox.ui.PosUiState
import space.altavox.ui.omnia.UniversalActionMenuButton
import space.altavox.ui.omnia.toOmniaRef

@Composable
fun RecycleBinScreen(
    state: PosUiState,
    onRestore: (space.altavox.domain.model.Product) -> Unit
) {
    val archived = state.products.filterNot { it.isActive }.sortedBy { it.name.lowercase() }
    val canRestore = state.hasPermission(PosPermission.MANAGE_INVENTORY)

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    if (state.language == "sw") "Recycle Bin" else "Recycle Bin",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (state.language == "sw") "${archived.size} bidhaa zilizowekwa kwenye kumbukumbu" else "${archived.size} archived products",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (archived.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.Icon(
                        Icons.Filled.Archive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        if (state.language == "sw") "Recycle Bin haina bidhaa kwa sasa" else "Your recycle bin is empty",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (state.language == "sw") "Bidhaa utakazo-archive zitaonekana hapa na unaweza kuzirejesha." else "Archived products appear here and can be restored to inventory.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("recycle_bin_list"),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(archived, key = { it.id }) { product ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(product.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                "SKU: ${product.sku} • ${product.category} • ${product.stockQty} ${product.unit}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    enabled = canRestore,
                                    onClick = { onRestore(product) },
                                    modifier = Modifier.testTag("restore_product_${product.id}")
                                ) {
                                    androidx.compose.material3.Icon(
                                        Icons.Filled.Restore,
                                        contentDescription = null
                                    )
                                    Text(if (state.language == "sw") " Rejesha" else " Restore")
                                }
                                UniversalActionMenuButton(record = product.toOmniaRef(state.activeBusiness?.currency ?: "TZS"))
                            }
                        }
                    }
                }
            }
        }
    }
}
