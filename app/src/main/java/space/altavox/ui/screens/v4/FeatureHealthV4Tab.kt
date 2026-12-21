package space.altavox.ui.screens.v4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.enterprise.v4.FeatureIntelligenceSnapshot
import space.altavox.domain.enterprise.v4.RecordAndFeatureIntelligenceEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun FeatureHealthV4Tab(
    snapshot: FeatureIntelligenceSnapshot,
    products: List<Product>,
    customers: List<Customer>,
    sales: List<Sale>,
    purchases: List<PurchaseOrder>,
    stockMovements: List<StockMovement>,
    currency: String,
    isSw: Boolean
) {
    val posColors = LocalPosColors.current
    val topProductLinks = remember(products, sales, purchases, stockMovements) {
        products.take(3).map { p ->
            RecordAndFeatureIntelligenceEngine.summarizeProductLinks(p, sales, purchases, stockMovements)
        }
    }
    val topCustomerLinks = remember(customers, sales) {
        customers.sortedByDescending { it.outstandingBalanceMinor }.take(3).map { c ->
            RecordAndFeatureIntelligenceEngine.summarizeCustomerLinks(c, sales)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V4StatCard(if (isSw) "Aina Biashara" else "Profiles", "${snapshot.activeProfilesCount}", Modifier.weight(1f))
                V4StatCard(if (isSw) "Uwezo Hai" else "Capabilities", "${snapshot.enabledCapabilitiesCount}", Modifier.weight(1f))
                V4StatCard(if (isSw) "Rekodi" else "Scanned", "${snapshot.totalRecordsScanned}", Modifier.weight(1f))
            }
        }

        item {
            Text(
                if (isSw) "Afya ya Vipengele (Live)" else "Universal Feature Intelligence (Live)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        items(snapshot.modules, key = { it.moduleName }) { mod ->
            val containerColor = when (mod.status) {
                "NEEDS_REVIEW" -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                "ATTENTION" -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.surface
            }
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = containerColor)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(mod.moduleName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(mod.metricLabel, style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily)
                    }
                    Text("${mod.status} • ${mod.detail}", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                }
            }
        }

        if (topProductLinks.isNotEmpty()) {
            item {
                Text(
                    if (isSw) "Uhusiano wa Bidhaa (Record Graph)" else "Product Record Relationships",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(topProductLinks, key = { "rel_p_${it.entityId}" }) { link ->
                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(link.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Sales: ${link.linkedSalesCount} (${MoneyFormatter.format(link.linkedSalesRevenueMinor, currency)}) • POs: ${link.linkedPurchasesCount} • Stock Moves: ${link.linkedStockMovementsCount}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFamily
                        )
                        if (link.highlights.isNotEmpty()) {
                            Text(link.highlights.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        }
                    }
                }
            }
        }

        if (topCustomerLinks.isNotEmpty()) {
            item {
                Text(
                    if (isSw) "Uhusiano wa Wateja (Record Graph)" else "Customer Record Relationships",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(topCustomerLinks, key = { "rel_c_${it.entityId}" }) { link ->
                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(link.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Sales: ${link.linkedSalesCount} • Revenue: ${MoneyFormatter.format(link.linkedSalesRevenueMinor, currency)} • Est. GP: ${MoneyFormatter.format(link.estimatedGrossProfitMinor, currency)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFamily
                        )
                    }
                }
            }
        }
    }
}
