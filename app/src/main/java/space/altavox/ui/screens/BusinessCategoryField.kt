package space.altavox.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import space.altavox.domain.model.BusinessCategoryCatalog

@Composable
fun BusinessCategoryField(value: String, onValueChange: (String) -> Unit, isSwahili: Boolean) {
    var showChoices by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = { onValueChange(it.take(80)) },
            label = { Text(if (isSwahili) "Kundi la biashara" else "Business category") },
            supportingText = { Text(if (isSwahili) "Chagua kundi au andika lako mwenyewe" else "Choose a category or enter your own") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("business_category_input")
        )
        OutlinedButton(onClick = { showChoices = true }, modifier = Modifier.testTag("business_category_choose")) {
            Text(if (isSwahili) "Chagua kundi" else "Choose category")
        }
    }
    if (showChoices) {
        var query by remember { mutableStateOf("") }
        val choices = remember(query) { BusinessCategoryCatalog.search(query) }
        AlertDialog(
            onDismissRequest = { showChoices = false },
            title = { Text(if (isSwahili) "Chagua kundi la biashara" else "Select business category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(if (isSwahili) "Tafuta kwa Kiswahili au English" else "Search in English or Swahili") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("business_category_search")
                    )
                    if (choices.isEmpty()) {
                        Text(if (isSwahili) "Hakuna kundi lililopatikana. Unaweza kuandika lako." else "No category found. You can enter your own.")
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).testTag("business_category_list")) {
                            items(choices, key = { it.value }) { choice ->
                                Column(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        onValueChange(choice.value)
                                        showChoices = false
                                    }.padding(vertical = 10.dp)
                                ) {
                                    Text(if (isSwahili) choice.swahili else choice.value, style = MaterialTheme.typography.bodyLarge)
                                    Text(if (isSwahili) choice.value else choice.swahili, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChoices = false }) { Text(if (isSwahili) "Funga" else "Close") }
            }
        )
    }
}
