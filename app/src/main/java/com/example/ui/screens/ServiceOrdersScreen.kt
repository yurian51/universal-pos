package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import com.example.data.local.ServiceOrderEntity
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.Product

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceOrdersScreen(
    services: List<Product>,
    orders: List<ServiceOrderEntity>,
    currency: String,
    onCreateOrder: (
        String, String, String, String, String, Long, String, String, String,
        String, String, Long, Long, String, String, String, String, String, Long, Long
    ) -> Unit,
    onUpdateStatus: (ServiceOrderEntity, String, String) -> Unit,
    onOpenServiceCatalog: () -> Unit = {}
) {
    var selectedService by remember(services) { mutableStateOf(services.firstOrNull()) }
    var serviceMenu by remember { mutableStateOf(false) }
    var unitMenu by remember { mutableStateOf(false) }
    var customer by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("Job") }
    var paperSize by remember { mutableStateOf("A4") }
    var paperType by remember { mutableStateOf("80gsm") }
    var sides by remember { mutableStateOf("Single-sided") }
    var colour by remember { mutableStateOf("Black & White") }
    var pages by remember { mutableStateOf("1") }
    var copies by remember { mutableStateOf("1") }
    var finishing by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    var eventDate by remember { mutableStateOf("") }
    var designNotes by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var quote by remember { mutableStateOf("") }
    var deposit by remember { mutableStateOf("0") }
    val showPrintSpecifications = selectedService?.let { requiresPrintSpecifications(it.category) } == true
    val unitOptions = remember(selectedService) {
        (listOfNotNull(selectedService?.unit?.takeIf { it.isNotBlank() }) +
            listOf("Job", "Page", "Copy", "Sheet", "Ream", "Book", "Poster", "Binding", "Hour", "Piece"))
            .distinct()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Service Orders", style = MaterialTheme.typography.headlineSmall)
        Text("Receive service requests, quote customers and track work through delivery.", style = MaterialTheme.typography.bodyMedium)
        if (services.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No service catalogue items yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Add printing, photocopying, binding, lamination, or custom stationery services in Items to quote and track orders.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = onOpenServiceCatalog,
                        modifier = Modifier.testTag("service_orders_open_catalog_button")
                    ) {
                        Text("Open Service Catalog")
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("New service order", style = MaterialTheme.typography.titleMedium)
                ExposedDropdownMenuBox(expanded = serviceMenu, onExpandedChange = { serviceMenu = it }) {
                    OutlinedTextField(
                        value = selectedService?.name.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Service catalogue item") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = serviceMenu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(expanded = serviceMenu, onDismissRequest = { serviceMenu = false }) {
                        services.forEach { service ->
                            DropdownMenuItem(text = { Text(service.name) }, onClick = {
                                selectedService = service
                                unit = service.unit.ifBlank { "Job" }
                                serviceMenu = false
                            })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(customer, { customer = it }, label = { Text("Customer name") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(phone, { phone = it }, label = { Text("Phone") }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(quantity, { quantity = it.filter(Char::isDigit) }, label = { Text("Quantity") }, modifier = Modifier.weight(1f))
                    Box(modifier = Modifier.weight(1f)) {
                        ExposedDropdownMenuBox(expanded = unitMenu, onExpandedChange = { unitMenu = it }) {
                            OutlinedTextField(
                                value = unit,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Unit") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitMenu) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                                    .testTag("service_order_unit_dropdown")
                            )
                            ExposedDropdownMenu(expanded = unitMenu, onDismissRequest = { unitMenu = false }) {
                                unitOptions.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option) },
                                        onClick = {
                                            unit = option
                                            unitMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                if (showPrintSpecifications) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(paperSize, { paperSize = it }, label = { Text("Size (A4/A3/custom)") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(paperType, { paperType = it }, label = { Text("Paper / material") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(sides, { sides = it }, label = { Text("Print sides") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(colour, { colour = it }, label = { Text("Colour mode") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(pages, { pages = it.filter(Char::isDigit) }, label = { Text("Pages") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(copies, { copies = it.filter(Char::isDigit) }, label = { Text("Copies") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(finishing, { finishing = it }, label = { Text("Finishing (binding, lamination, cutting...)") }, modifier = Modifier.fillMaxWidth())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(dueDate, { dueDate = it }, label = { Text("Due date YYYY-MM-DD") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(eventDate, { eventDate = it }, label = { Text("Appointment / event date (optional)") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(designNotes, { designNotes = it }, label = { Text("Work details / specifications") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(instructions, { instructions = it }, label = { Text("Customer instructions") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(quote, { quote = it }, label = { Text("Quoted amount ($currency)") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(deposit, { deposit = it }, label = { Text("Deposit ($currency)") }, modifier = Modifier.weight(1f))
                }
                Button(
                    enabled = selectedService != null && quote.isNotBlank() && customer.isNotBlank(),
                    onClick = {
                        val service = selectedService ?: return@Button
                        onCreateOrder(
                            service.id, service.name, service.category, customer, phone,
                            quantity.toLongOrNull() ?: 1L, unit, paperSize, paperType, sides, colour,
                            pages.toLongOrNull() ?: 0L, copies.toLongOrNull() ?: 1L, finishing,
                            dueDate, eventDate, designNotes, instructions,
                            MoneyFormatter.parseInputToMinor(quote, currency),
                            MoneyFormatter.parseInputToMinor(deposit, currency)
                        )
                        customer = ""; phone = ""; quote = ""; deposit = "0"; designNotes = ""; instructions = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save service order offline") }
            }
        }
        Text("Service queue (${orders.size})", style = MaterialTheme.typography.titleLarge)
        if (orders.isEmpty()) Text("No service orders yet.")
        orders.forEach { order ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("${order.orderNumber} • ${order.serviceName}", style = MaterialTheme.typography.titleMedium)
                    Text("${order.customerName} • ${order.customerPhone}")
                    val printOrder = requiresPrintSpecifications(order.serviceCategory)
                    Text(
                        if (printOrder) {
                            "${order.quantity} ${order.unit} • ${order.paperSize} • ${order.colourMode}"
                        } else {
                            "${order.quantity} ${order.unit} • ${order.serviceCategory}"
                        }
                    )
                    Text("Due: ${order.dueDateIso.ifBlank { "Not set" }} • Status: ${serviceStatusLabel(order.status, printOrder)}")
                    Text("Quote: ${MoneyFormatter.format(order.quotedAmountMinor, currency)} • Balance: ${MoneyFormatter.format(order.balanceAmountMinor, currency)}")
                    val next = when (order.status) {
                        "RECEIVED" -> "DESIGN"
                        "DESIGN" -> "APPROVED"
                        "APPROVED" -> "IN_PRODUCTION"
                        "IN_PRODUCTION" -> "READY"
                        "READY" -> "DELIVERED"
                        else -> null
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (next != null) Button(onClick = { onUpdateStatus(order, next, "") }) {
                            Text("Move to ${serviceStatusLabel(next, printOrder)}")
                        }
                        if (order.status !in listOf("DELIVERED", "CANCELLED")) {
                            TextButton(onClick = { onUpdateStatus(order, "CANCELLED", "Cancelled by operator") }) { Text("Cancel") }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

private fun requiresPrintSpecifications(category: String): Boolean {
    val normalizedCategory = category.lowercase()
    return listOf("print", "photocopy", "binding", "finishing", "photography", "ncr", "registers")
        .any { normalizedCategory.contains(it) }
}

private fun serviceStatusLabel(status: String, printRelated: Boolean): String = when (status) {
    "RECEIVED" -> "Received"
    "DESIGN" -> if (printRelated) "Design" else "Assessment"
    "APPROVED" -> "Approved"
    "IN_PRODUCTION" -> if (printRelated) "In production" else "In progress"
    "READY" -> if (printRelated) "Ready for collection" else "Ready"
    "DELIVERED" -> if (printRelated) "Delivered" else "Completed"
    "CANCELLED" -> "Cancelled"
    else -> status.replace('_', ' ')
}
