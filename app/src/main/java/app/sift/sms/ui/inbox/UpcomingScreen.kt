@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.sift.sms.ui.inbox

import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Alarm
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
    "CUSTOM" -> Icons.Default.Alarm
    "AUTOPAY" -> Icons.Default.Autorenew
    "APPOINTMENT" -> Icons.Default.EventAvailable
    "ON_CALL" -> Icons.Default.SupportAgent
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
fun UpcomingList(vm: MainViewModel, openThread: (Long) -> Unit, modifier: Modifier = Modifier, history: Boolean? = null) {
    val upcoming by vm.upcoming.collectAsStateWithLifecycle()
    val past by vm.pastReminders.collectAsStateWithLifecycle()
    val mine = upcoming.filter { it.isCustom }
    val bills = upcoming.filter { it.isBill || it.isRecharge }
    val autopays = upcoming.filter { it.isAutopay }
    val deliveries = upcoming.filter { it.isDelivery }
    val trips = upcoming.filter { it.isTrip }
    val appointments = upcoming.filter { it.isAppointment }
    val onCall = upcoming.filter { it.isOnCall }
    val showUpcoming = history != true
    val showPast = history != false
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        if (showUpcoming) {
            if (upcoming.isEmpty()) item {
                EmptyState(
                    Art.REMINDERS, "Nothing coming up",
                    "Bill due dates, recharge expiry, deliveries, trips, appointments and on-call shifts from your SMS appear here automatically. Tap + to add your own.",
                )
            }
            listOf("My reminders" to mine, "On-call" to onCall, "Appointments" to appointments, "Autopay & subscriptions" to autopays, "Bills & recharges" to bills, "Deliveries" to deliveries, "Trips" to trips)
                .filter { it.second.isNotEmpty() }.forEach { (label, list) ->
                    item(key = "s$label") { SectionLabel(label) }
                    itemsIndexed(list, key = { _, r -> r.smsId }) { i, r -> ReminderRow(r, i, list.size, vm, openThread) }
                }
        }
        if (showPast) {
            if (history == true && past.isEmpty()) item {
                EmptyState(Art.REMINDERS, "No history yet", "Paid bills, finished trips and past reminders show here.")
            }
            if (past.isNotEmpty()) {
                if (history == null) item { SectionLabel("Done & past") }
                itemsIndexed(past, key = { _, r -> "p${r.smsId}" }) { i, r -> ReminderRow(r, i, past.size, vm, openThread, past = true) }
            }
        }
    }
}

/** "+" on the Reminders tab: your own reminder with a date, optional time and note. */
@Composable
fun AddReminderDialog(onAdd: (String, String?, LocalDate, java.time.LocalTime?) -> Unit, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var day by remember { mutableStateOf(LocalDate.now().plusDays(1)) }
    var time by remember { mutableStateOf<java.time.LocalTime?>(java.time.LocalTime.of(9, 0)) }
    val timeFmt = remember { java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Alarm, null) },
        title = { Text("New reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Remind me to…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AssistChip(onClick = {
                        android.app.DatePickerDialog(ctx, { _, y, m, d -> day = LocalDate.of(y, m + 1, d) }, day.year, day.monthValue - 1, day.dayOfMonth)
                            .apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
                    }, label = { Text(Extractors.pretty(day)) }, leadingIcon = { Icon(Icons.Default.CalendarMonth, null) })
                    AssistChip(onClick = {
                        val t = time ?: java.time.LocalTime.of(9, 0)
                        android.app.TimePickerDialog(ctx, { _, h, mi -> time = java.time.LocalTime.of(h, mi) }, t.hour, t.minute,
                            android.text.format.DateFormat.is24HourFormat(ctx)).show()
                    }, label = { Text(time?.format(timeFmt) ?: "Any time") }, leadingIcon = { Icon(Icons.Default.Schedule, null) })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(title, note, day, time); onDismiss() }, enabled = title.isNotBlank()) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun ReminderRow(r: Reminder, index: Int, count: Int, vm: MainViewModel, openThread: (Long) -> Unit, past: Boolean = false) {
    val days = r.dueEpochDay?.let { Reminders.daysUntil(it) }
    val urgent = !past && days != null && days <= 2
    var ask by remember { mutableStateOf(false) }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text(Reminders.displayTitle(r)) },
        text = { Text(r.route ?: "Your reminder") },
        confirmButton = { TextButton(onClick = { vm.deleteReminder(r.smsId); ask = false }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Close") } },
    )
    GroupedItem(index, count, onClick = { if (r.isCustom || r.threadId <= 0) ask = true else { PendingFocus.set(r.threadId, r.smsId); openThread(r.threadId) } }) {
        Surface(border = app.sift.sms.ui.theme.wireStroke(), 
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
                Reminders.displayTitle(r) + (Reminders.money(r.amount)?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.titleMedium,
                textDecoration = if (r.done) TextDecoration.LineThrough else null,
            )
            val dateLine = r.dueEpochDay?.let { d ->
                val pretty = Extractors.pretty(LocalDate.ofEpochDay(d))
                if (r.isAutopay) "Debits $pretty (${Reminders.whenText(d)})"
                else if (r.isBill) "Due $pretty (${Reminders.whenText(d)})"
                else if (r.isRecharge) "Validity ends $pretty (${Reminders.whenText(d)})"
                else if (r.isDelivery) "${r.minDue ?: "Arriving"} · arriving ${Reminders.whenText(d)}"
                else if (r.isOnCall) "${if (r.seat == "end") "Ends" else "Starts"} ${Reminders.whenText(d)}${r.time?.let { " at $it" } ?: ""}"
                else "$pretty${r.time?.let { " · $it" } ?: ""} (${Reminders.whenText(d)})"
            }.orEmpty()
            Text(dateLine, fontSize = 13.sp, color = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (urgent) FontWeight.SemiBold else FontWeight.Normal)
            val extra = if (r.isBill) Reminders.money(r.minDue)?.let { "Minimum due $it" }
            else if (r.isRecharge) null
            else if (r.isCustom) r.route
            else if (r.isAutopay) listOfNotNull("Mandate (recurring payment)", r.number).joinToString(" · ")
            else if (r.isDelivery) listOfNotNull(r.route, r.number?.let { "Order $it" }).joinToString(" · ").ifEmpty { null }
            else if (r.isAppointment) listOfNotNull(r.route, r.number?.let { "Token $it" }).joinToString(" · ").ifEmpty { null }
            else if (r.isOnCall) r.route
            else listOfNotNull(r.route, r.seat?.let { "Seat $it" }, r.pnr?.let { "PNR $it" }).joinToString(" · ").ifEmpty { null }
            extra?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(8.dp))
        if (!past) FilledTonalButton(onClick = { vm.setReminderDone(r.smsId, true) }) { Text(if (r.isBill || r.isAutopay) "Paid" else if (r.isRecharge) "Recharged" else if (r.isDelivery) "Received" else "Done") }
        else if (r.done) TextButton(onClick = { vm.setReminderDone(r.smsId, false) }) { Text("Undo") }
    }
}
