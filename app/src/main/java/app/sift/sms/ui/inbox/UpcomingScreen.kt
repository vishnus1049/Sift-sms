@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.sift.sms.ui.inbox

import app.sift.sms.data.PendingFocus
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import app.sift.sms.ui.common.Art
import app.sift.sms.ui.common.EmptyState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sift.sms.classify.Extractors
import app.sift.sms.data.Reminder
import app.sift.sms.ui.MainViewModel
import app.sift.sms.ui.common.GroupedItem
import app.sift.sms.ui.common.SectionLabel
import app.sift.sms.work.Reminders
import java.time.LocalDate

fun reminderIcon(kind: String): ImageVector = when (kind) {
    "TRAIN" -> Icons.Default.Train
    "FLIGHT" -> Icons.Default.Flight
    "BUS" -> Icons.Default.DirectionsBus
    "RECHARGE" -> Icons.Default.PhoneAndroid
    "DELIVERY" -> Icons.Default.LocalShipping
    "DATA" -> Icons.Default.DataUsage
    else -> Icons.AutoMirrored.Filled.ReceiptLong
}

@Composable
fun UpcomingScreen(vm: MainViewModel, onBack: () -> Unit, openThread: (Long) -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Bills & trips") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { IconButton(onClick = { vm.backfillReminders(force = true) }) { Icon(Icons.Default.Refresh, "Rescan messages") } },
                scrollBehavior = scroll,
            )
        },
    ) { padding -> UpcomingList(vm, openThread, Modifier.padding(padding)) }
}

/** Bills & trips list; used both as a screen and as the Reminders tab. */
@Composable
fun UpcomingList(vm: MainViewModel, openThread: (Long) -> Unit, modifier: Modifier = Modifier) {
    val upcoming by vm.upcoming.collectAsStateWithLifecycle()
    val past by vm.pastReminders.collectAsStateWithLifecycle()
    val bills = upcoming.filter { it.isBill || it.isRecharge }
    val deliveries = upcoming.filter { it.isDelivery }
    val trips = upcoming.filter { it.isTrip }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            if (upcoming.isEmpty()) item {
                EmptyState(
                    Art.REMINDERS, "Nothing coming up",
                    "Bill due dates, recharge expiry, deliveries and train, flight or bus trips from your SMS appear here automatically.",
                )
            }
            if (bills.isNotEmpty()) {
                item { SectionLabel("Bills & recharges") }
                itemsIndexed(bills, key = { _, r -> r.smsId }) { i, r -> ReminderRow(r, i, bills.size, vm, openThread) }
            }
            if (deliveries.isNotEmpty()) {
                item { SectionLabel("Deliveries") }
                itemsIndexed(deliveries, key = { _, r -> r.smsId }) { i, r -> ReminderRow(r, i, deliveries.size, vm, openThread) }
            }
            if (trips.isNotEmpty()) {
                item { SectionLabel("Trips") }
                itemsIndexed(trips, key = { _, r -> r.smsId }) { i, r -> ReminderRow(r, i, trips.size, vm, openThread) }
            }
            if (past.isNotEmpty()) {
                item { SectionLabel("Done & past") }
                itemsIndexed(past, key = { _, r -> "p${r.smsId}" }) { i, r -> ReminderRow(r, i, past.size, vm, openThread, past = true) }
            }
    }
}

@Composable
internal fun ReminderRow(r: Reminder, index: Int, count: Int, vm: MainViewModel, openThread: (Long) -> Unit, past: Boolean = false) {
    val days = r.dueEpochDay?.let { Reminders.daysUntil(it) }
    val urgent = !past && days != null && days <= 2
    GroupedItem(index, count, onClick = { PendingFocus.set(r.threadId, r.smsId); openThread(r.threadId) }) {
        Surface(
            shape = CircleShape,
            color = if (urgent) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    reminderIcon(r.kind), null,
                    tint = if (urgent) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                r.title + (r.amount?.let { " · ₹$it" } ?: ""),
                style = MaterialTheme.typography.titleMedium,
                textDecoration = if (r.done) TextDecoration.LineThrough else null,
            )
            val dateLine = r.dueEpochDay?.let { d ->
                val pretty = Extractors.pretty(LocalDate.ofEpochDay(d))
                if (r.isBill) "Due $pretty (${Reminders.whenText(d)})"
                else if (r.isRecharge) "Validity ends $pretty (${Reminders.whenText(d)})"
                else if (r.isDelivery) "${r.minDue ?: "Arriving"} · arriving ${Reminders.whenText(d)}"
                else "$pretty${r.time?.let { " · $it" } ?: ""} (${Reminders.whenText(d)})"
            }.orEmpty()
            Text(dateLine, fontSize = 13.sp, color = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (urgent) FontWeight.SemiBold else FontWeight.Normal)
            val extra = if (r.isBill) r.minDue?.let { "Minimum due ₹$it" }
            else if (r.isRecharge) null
            else if (r.isDelivery) listOfNotNull(r.route, r.number?.let { "Order $it" }).joinToString(" · ").ifEmpty { null }
            else listOfNotNull(r.route, r.seat?.let { "Seat $it" }, r.pnr?.let { "PNR $it" }).joinToString(" · ").ifEmpty { null }
            extra?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(8.dp))
        if (!past) FilledTonalButton(onClick = { vm.setReminderDone(r.smsId, true) }) { Text(if (r.isBill) "Paid" else if (r.isRecharge) "Recharged" else if (r.isDelivery) "Received" else "Done") }
        else if (r.done) TextButton(onClick = { vm.setReminderDone(r.smsId, false) }) { Text("Undo") }
    }
}
