package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.model.AppBrand
import space.altavox.domain.settings.CloudReadinessDiagnostics
import space.altavox.domain.settings.CloudSetupChecklistItem
import space.altavox.domain.settings.SetupStepState
import space.altavox.ui.theme.LocalPosColors

@Composable
fun CloudSetupGuideScreen(
    isSwahili: Boolean,
    onRecheckConfig: () -> Unit
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val report = remember(context) {
        CloudReadinessDiagnostics.inspectRuntime(context = context)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = posColors.warningContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.CloudOff,
                            contentDescription = if (isSwahili) "Usanidi wa wingu unahitajika" else "Cloud configuration required",
                            tint = posColors.warning
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = AppBrand.APP_NAME,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isSwahili) {
                            "Mwongozo wa Kuunganisha Firebase & Cloud Run"
                        } else {
                            "Offline-First Setup & Cloud Readiness"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (report.localDatabaseReady) posColors.successContainer else posColors.warningContainer,
                border = BorderStroke(
                    1.dp,
                    (if (report.localDatabaseReady) posColors.success else posColors.warning).copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth().testTag("offline_storage_readiness_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Storage,
                        contentDescription = null,
                        tint = if (report.localDatabaseReady) posColors.success else posColors.warning
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isSwahili) {
                                if (report.localDatabaseReady) "Hifadhidata ya Ndani Iko Tayari" else "Hifadhidata ya Ndani Inahitaji Ukaguzi"
                            } else {
                                if (report.localDatabaseReady) "Local Offline Database Ready" else "Local Storage Needs Check"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSwahili) {
                                "Usanidi wa Firebase haupo kwenye toleo hili. Rekodi zilizopo kwenye kifaa zinalindwa na Room."
                            } else {
                                "Firebase config is missing from this build. Existing local device records stay protected in Room until Firebase config is linked."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isSwahili) "Hatua za Kuunganisha Firebase" else "Firebase Setup Checklist",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    report.firebaseChecklist.forEach { step ->
                        CloudChecklistRow(item = step, isSwahili = isSwahili)
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isSwahili) "UPESI SMS (Cloud Run)" else "UPESI SMS (Cloud Run Backend)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isSwahili) {
                            "Baada ya kuingia kwenye biashara yako, fungua Mipangilio -> Miunganisho -> UPESI SMS ili kuweka anuani ya HTTPS ya Cloud Run na kuthibitisha Sender ID yako."
                        } else {
                            "Once signed into your workspace, open Settings -> Integrations -> UPESI SMS to link your Cloud Run HTTPS endpoint and verify your Sender ID."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }

            Button(
                onClick = onRecheckConfig,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("firebase_setup_recheck_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isSwahili) "Kagua Usanidi Tena" else "Recheck Configuration",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun CloudChecklistRow(
    item: CloudSetupChecklistItem,
    isSwahili: Boolean
) {
    val posColors = LocalPosColors.current
    val (icon, tint) = when (item.state) {
        SetupStepState.COMPLETED -> Icons.Filled.CheckCircle to posColors.success
        SetupStepState.OFFLINE_PAUSED -> Icons.Filled.PauseCircle to posColors.warning
        SetupStepState.ACTION_REQUIRED -> Icons.Filled.Schedule to MaterialTheme.colorScheme.primary
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.padding(top = 2.dp).size(18.dp)
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (isSwahili) item.titleSw else item.titleEn,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (isSwahili) item.detailSw else item.detailEn,
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        }
    }
}
