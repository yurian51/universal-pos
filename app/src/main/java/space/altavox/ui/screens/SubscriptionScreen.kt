package space.altavox.ui.screens

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

private data class SubscriptionSnapshot(
    val planId: String = "FREE",
    val status: String = "FREE",
    val expiresAt: String? = null,
    val activeDeviceCount: Int = 0,
    val maxDevices: Int = 1
)

private data class SubscriptionPlanCard(
    val id: String,
    val features: List<String>,
    val deviceLimit: Int,
    val businessLimit: Int,
    val branchLimit: Int,
    val userLimit: Int,
    val productLimit: Int?
)

private fun installationLicenseId(context: Context): String {
    val prefs = context.getSharedPreferences("upos_license_installation", Context.MODE_PRIVATE)
    val existing = prefs.getString("installation_id", null)
    if (!existing.isNullOrBlank()) return existing
    val generated = UUID.randomUUID().toString().replace("-", "")
    prefs.edit().putString("installation_id", generated).apply()
    return generated
}

@Composable
fun SubscriptionScreen(isSw: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val functions = remember { FirebaseFunctions.getInstance("us-central1") }
    val uid = FirebaseAuth.getInstance().currentUser?.uid
    var snapshot by remember { mutableStateOf(SubscriptionSnapshot()) }
    var plans by remember { mutableStateOf<List<SubscriptionPlanCard>>(emptyList()) }
    var licenseKey by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var isActivating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    suspend fun refresh() {
        isLoading = true
        error = null
        try {
            val planResult = functions.getHttpsCallable("listSubscriptionPlans").call().await()
            val planData = planResult.data as? Map<*, *>
            val planItems = planData?.get("plans") as? List<*> ?: emptyList<Any>()
            plans = planItems.mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                val id = map["id"] as? String ?: return@mapNotNull null
                val features = (map["features"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                val deviceLimit = (map["deviceLimit"] as? Number)?.toInt() ?: 1
                val limits = map["limits"] as? Map<*, *> ?: emptyMap<Any, Any>()
                SubscriptionPlanCard(
                    id = id,
                    features = features,
                    deviceLimit = deviceLimit,
                    businessLimit = (limits["businesses"] as? Number)?.toInt() ?: 1,
                    branchLimit = (limits["branches"] as? Number)?.toInt() ?: 1,
                    userLimit = (limits["users"] as? Number)?.toInt() ?: 1,
                    productLimit = (limits["products"] as? Number)?.toInt()
                )
            }
            val currentResult = functions.getHttpsCallable("getMyPlatformSubscription").call().await()
            val current = currentResult.data as? Map<*, *> ?: emptyMap<Any, Any>()
            snapshot = SubscriptionSnapshot(
                planId = current["planId"] as? String ?: "FREE",
                status = current["status"] as? String ?: "FREE",
                expiresAt = current["expiresAt"] as? String,
                activeDeviceCount = (current["activeDeviceCount"] as? Number)?.toInt() ?: 0,
                maxDevices = (current["maxDevices"] as? Number)?.toInt() ?: 1
            )
        } catch (failure: Exception) {
            error = failure.localizedMessage ?: if (isSw) "Imeshindikana kupata taarifa za kifurushi." else "Unable to load subscription details."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(uid) {
        if (uid != null) refresh()
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag("subscription_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (isSw) "KIFURUSHI CHA UNIVERSAL POS" else "UNIVERSAL POS PLAN",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Text(
            if (isSw) "Dhibiti usajili na leseni yako" else "Manage your subscription and license",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        if (uid == null) {
            Text(if (isSw) "Ingia kwenye akaunti yako ili kuona kifurushi." else "Sign in to view your plan.")
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isSw) "KIFURUSHI CHAKO" else "YOUR CURRENT PLAN", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Text(snapshot.status, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(snapshot.planId, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (snapshot.expiresAt == null) {
                            if (isSw) "Hakuna tarehe ya mwisho wa kifurushi cha bure." else "No expiry date for the free plan."
                        } else {
                            (if (isSw) "Inaisha: " else "Expires: ") + snapshot.expiresAt
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        (if (isSw) "Vifaa vilivyoamilishwa: " else "Activated devices: ") +
                            "${snapshot.activeDeviceCount}/${snapshot.maxDevices}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(onClick = { scope.launch { refresh() } }, enabled = !isLoading) {
                        Text(if (isSw) "Onyesha upya taarifa" else "Refresh subscription")
                    }
                }
            }

            Text(if (isSw) "VIFURUSHI VINAVYOPATIKANA" else "AVAILABLE PLANS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (isLoading && plans.isEmpty()) {
                CircularProgressIndicator()
            } else {
                val ordered = listOf("FREE", "PRO", "ENTERPRISE")
                ordered.forEach { planId ->
                    val plan = plans.firstOrNull { it.id == planId }
                    if (plan != null) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (snapshot.planId == planId) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
                            ),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(plan.id, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    if (snapshot.planId == plan.id) Text(if (isSw) "UNATUMIA" else "CURRENT", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    if (isSw) "Biashara: ${plan.businessLimit} • Matawi: ${plan.branchLimit} • Watumiaji: ${plan.userLimit} • Vifaa: ${plan.deviceLimit} • Bidhaa: ${plan.productLimit?.toString() ?: "Bila kikomo"}"
                                    else "Businesses: ${plan.businessLimit} • Branches: ${plan.branchLimit} • Users: ${plan.userLimit} • Devices: ${plan.deviceLimit} • Products: ${plan.productLimit?.toString() ?: "Unlimited"}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                HorizontalDivider()
                                plan.features.forEach { feature ->
                                    Text("• " + feature.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    if (isSw) "Bei na malipo ya kifurushi hiki zitatangazwa baada ya kukamilika kwa miunganisho ya malipo." else "Pricing and checkout will be published when payment-provider integrations are ready.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Text(if (isSw) "AMSHA LESENI" else "ACTIVATE A LICENSE", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = licenseKey,
                onValueChange = { licenseKey = it.uppercase().filter { ch -> ch.isLetterOrDigit() || ch == '-' }.take(40) },
                modifier = Modifier.fillMaxWidth().testTag("subscription_license_key"),
                label = { Text(if (isSw) "License Key" else "License key") },
                placeholder = { Text("UPOS-XXXXXXXXXX-XXXXXXXXXX-XXXXXXXXXX") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters)
            )
            Button(
                onClick = {
                    scope.launch {
                        isActivating = true
                        error = null
                        message = null
                        try {
                            val result = functions.getHttpsCallable("activatePlatformLicense").call(
                                mapOf(
                                    "licenseKey" to licenseKey.trim(),
                                    "deviceId" to installationLicenseId(context),
                                    "deviceName" to Build.MODEL.orEmpty().take(80)
                                )
                            ).await()
                            val activated = result.data as? Map<*, *>
                            snapshot = snapshot.copy(
                                planId = activated?.get("planId") as? String ?: snapshot.planId,
                                status = "ACTIVE",
                                expiresAt = activated?.get("expiresAt") as? String ?: snapshot.expiresAt,
                                maxDevices = (activated?.get("maxDevices") as? Number)?.toInt() ?: snapshot.maxDevices
                            )
                            licenseKey = ""
                            message = if (isSw) "Leseni imeamilishwa. Taarifa za kifurushi zimesasishwa." else "License activated. Subscription details updated."
                            refresh()
                        } catch (failure: Exception) {
                            error = failure.localizedMessage ?: if (isSw) "Leseni haikuweza kuamilishwa." else "License activation failed."
                        } finally {
                            isActivating = false
                        }
                    }
                },
                enabled = !isActivating && licenseKey.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("subscription_activate")
            ) {
                if (isActivating) CircularProgressIndicator() else Text(if (isSw) "Amsha leseni" else "Activate license")
            }
            message?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp)) {
                Text(
                    if (isSw) "Usalama: leseni huthibitishwa na seva. Usiweke taarifa za siri za malipo hapa. Kwa sasa, malipo ya moja kwa moja bado hayajaunganishwa." else "Security: licenses are verified by the server. Do not enter payment secrets here. Direct payment checkout is not connected yet.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
