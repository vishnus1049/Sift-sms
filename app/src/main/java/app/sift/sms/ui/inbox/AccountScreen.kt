package app.sift.sms.ui.inbox

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sift.sms.data.PendingFocus
import app.sift.sms.data.Txn
import app.sift.sms.ui.MainViewModel
import app.sift.sms.ui.common.Art
import app.sift.sms.ui.common.EmptyState
import app.sift.sms.ui.theme.Credit
import app.sift.sms.ui.theme.Debit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One bank account or card: balance, and its credits / debits grouped by month (like SMS Organizer). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(vm: MainViewModel, key: String, onBack: () -> Unit, openThread: (Long) -> Unit) {
    val finance by vm.finance.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (finance == null) vm.loadFinance() }
    val f = finance
    val account = f?.accounts?.firstOrNull { it.key == key }
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 all, 1 credit, 2 debit
    val all = remember(f, key) { f?.txns.orEmpty().filter { "${it.bank}|${it.tail ?: "-"}" == key }.sortedByDescending { it.date } }
    val shown = when (tab) { 1 -> all.filter { !it.debit }; 2 -> all.filter { it.debit }; else -> all }
    val monthFmt = remember { SimpleDateFormat("MMMM yyyy", Locale.ENGLISH) }
    val dayFmt = remember { SimpleDateFormat("dd MMM", Locale.ENGLISH) }
    val title = account?.let { it.bank + (it.tail?.let { t -> " - $t" } ?: "") } ?: "Account"

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                account?.let { a -> IconButton(onClick = { openThread(a.threadId) }) { Icon(Icons.AutoMirrored.Outlined.Chat, "Open bank messages") } }
            },
        )
    }) { padding ->
        if (f == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Surface(border = app.sift.sms.ui.theme.wireStroke(), 
                    shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (account?.isCard == true) Icons.Outlined.CreditCard else Icons.Outlined.AccountBalance, null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                when { account?.isCredit == true -> "Credit card"; account?.isCard == true -> "Debit card"; else -> "Bank account" },
                                color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 14.sp, modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { vm.updatePrefs { it.copy(showBalance = !it.showBalance) } }) {
                                Icon(
                                    if (prefs.showBalance) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    if (prefs.showBalance) "Hide balance" else "Show balance", tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        val bal = account?.balance
                        Text(
                            if (account?.isLimit == true) "Available limit" else "Available balance",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        )
                        Text(
                            when { bal == null -> "Not in SMS"; prefs.showBalance -> rupees(bal); else -> "₹ •••••" },
                            style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (bal != null && (account?.balanceAt ?: 0L) > 0) Text(
                            "Updated on ${dayFmt.format(Date(account?.balanceAt ?: 0L))}", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            Column {
                                Text("In · 4 months", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f))
                                Text(rupees(all.filter { !it.debit && it.isInr }.sumOf { it.amount }), fontWeight = FontWeight.SemiBold, color = Credit)
                            }
                            Column {
                                Text("Out · 4 months", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f))
                                Text(rupees(all.filter { it.debit && it.isInr }.sumOf { it.amount }), fontWeight = FontWeight.SemiBold, color = Debit)
                            }
                        }
                        Text(
                            "Powered by SMS updates. Actual details may vary.", fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f), modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
            item {
                PrimaryTabRow(selectedTabIndex = tab) {
                    listOf("All", "Credit", "Debit").forEachIndexed { i, l ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(l, fontSize = 16.sp) })
                    }
                }
            }
            if (shown.isEmpty()) item {
                EmptyState(Art.FINANCE, "No transactions", "Nothing in the last 4 months for this ${if (account?.isCard == true) "card" else "account"}.", compact = true)
            }
            shown.groupBy { monthFmt.format(Date(it.date)) }.forEach { (month, list) ->
                item(key = "m$month") {
                    Text(month, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 4.dp))
                }
                items(list, key = { it.smsId }) { t ->
                    AccountTxnRow(t, dayFmt) { PendingFocus.set(t.threadId, t.smsId); openThread(t.threadId) }
                }
            }
        }
    }
}

@Composable
private fun AccountTxnRow(t: Txn, dayFmt: SimpleDateFormat, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(dayFmt.format(Date(t.date)), Modifier.width(64.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val tint = if (t.cardPay) Color(0xFF1E88E5) else if (t.debit) Debit else Credit
            Box(Modifier.size(8.dp).background(tint, CircleShape))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (t.cardPay) "Card bill payment" else t.merchant ?: t.mode?.let { "$it ${if (t.debit) "payment" else "received"}" } ?: if (t.debit) "Debit" else "Credit", fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val sub = listOfNotNull(t.mode, t.category.takeIf { t.debit && it != app.sift.sms.classify.Categories.OTHER }).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                (if (t.cardPay) "" else if (t.debit) "− " else "+ ") + t.label, color = tint,
                fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
            )
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}
