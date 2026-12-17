package app.sift.sms.ui

import app.sift.sms.ui.common.Security
import app.sift.sms.data.PendingFocus
import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Telephony
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import android.graphics.Color as AColor
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.sift.sms.sift
import app.sift.sms.SmsRole
import app.sift.sms.ui.conversation.ConversationScreen
import app.sift.sms.ui.inbox.BinScreen
import app.sift.sms.ui.inbox.AccountScreen
import app.sift.sms.ui.inbox.InboxScreen
import app.sift.sms.ui.inbox.ArchivedScreen
import app.sift.sms.ui.common.AppIcon
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import app.sift.sms.ui.inbox.UpcomingScreen
import app.sift.sms.ui.search.NewMessageScreen
import app.sift.sms.ui.search.SearchScreen
import app.sift.sms.ui.settings.SettingsScreen
import app.sift.sms.ui.settings.MessageRulesScreen
import app.sift.sms.ui.settings.SpamScreen
import app.sift.sms.ui.theme.SiftTheme
import app.sift.sms.ui.theme.isDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    companion object {
        const val ACTION_OPEN_THREAD = "app.sift.sms.OPEN_THREAD"
        const val EXTRA_THREAD_ID = "thread_id"
        const val EXTRA_MESSAGE_ID = "message_id"
    }

    private val pendingRoute = MutableStateFlow<String?>(null)
    private var isDefault by mutableStateOf(false)
    private var roleStatus by mutableStateOf<String?>(null)
    /** Sift was the default SMS app before: when it isn't now, show "paused", not the first-run welcome. */
    private var setupDone by mutableStateOf(false)

    private val permissions = buildList {
        add(Manifest.permission.READ_SMS); add(Manifest.permission.SEND_SMS); add(Manifest.permission.RECEIVE_SMS)
        add(Manifest.permission.READ_CONTACTS); add(Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        checkDefault()
        if (!isDefault) roleStatus = "Android didn't switch the default (result ${res.resultCode}). " +
            "Use the button below and pick Sift SMS under \"SMS app\"."
    }

    /** App lock: false until fingerprint / screen lock succeeds; reset when Sift leaves the screen. */
    private var appUnlocked by mutableStateOf(true)

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("appUnlocked", appUnlocked)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appUnlocked = savedInstanceState?.getBoolean("appUnlocked") ?: !sift.settings.current.appLock
        enableEdgeToEdge()
        checkDefault()
        handleIntent(intent)
        setContent {
            val prefs by sift.settings.state.collectAsStateWithLifecycle()
            val dark = isDark(prefs)
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT),
                )
            }
            // Block screenshots / blank recent-apps preview when asked.
            LaunchedEffect(prefs.secureScreen) {
                if (prefs.secureScreen) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            }
            SiftTheme(prefs) {
                CrashDialog()
                Surface(Modifier.fillMaxSize()) {
                    if (isDefault && prefs.appLock && !appUnlocked) AppLockScreen { unlockApp() }
                    else if (isDefault) { SiftNavHost(pendingRoute); WhatsNewDialog() } // once after an update, after unlock
                    else if (setupDone) PausedScreen(roleStatus, ::requestDefault, ::openDefaultAppsSettings)
                    else Onboarding(roleStatus, ::requestDefault, ::openDefaultAppsSettings)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        checkDefault()
    }

    private val mainVm: MainViewModel by viewModels()

    private var stoppedAt = 0L

    private fun relock() {
        // Touching the ViewModel creates it (and it reads SMS): only while Sift is the default app.
        if (isDefault) mainVm.financeUnlocked.value = false
        if (sift.settings.current.appLock) appUnlocked = false
    }

    override fun onStop() {
        super.onStop()
        // Android cancels an open fingerprint prompt when we leave; some phones (e.g. Vivo) don't
        // report it, so forget it here or the next Unlock would be ignored.
        prompting = false
        if (isChangingConfigurations) return
        // Lock again after leaving the app: right away, or after the chosen auto-lock delay.
        if (sift.settings.current.lockDelaySec <= 0) relock() else stoppedAt = android.os.SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        val delayMs = sift.settings.current.lockDelaySec * 1000L
        if (stoppedAt > 0 && android.os.SystemClock.elapsedRealtime() - stoppedAt >= delayMs) relock()
        stoppedAt = 0L
    }

    private var prompting = false
    private var promptAt = 0L
    private fun unlockApp() {
        // Only ask while Sift is actually on screen.
        if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (prompting && now - promptAt < 30_000) return // a prompt is really open
        prompting = true
        promptAt = now
        Security.authenticate(this, "Unlock Sift SMS") { ok ->
            prompting = false
            if (ok) appUnlocked = true
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun checkDefault() {
        // On Android 10+ ask RoleManager directly; getDefaultSmsPackage() can return
        // null/stale values on some OEM builds (seen on Samsung One UI).
        val roleHeld = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        val nowDefault = roleHeld || Telephony.Sms.getDefaultSmsPackage(this) == packageName
        if (nowDefault) SmsRole.markSetupDone(this)
        setupDone = SmsRole.setupDone(this)
        if (nowDefault && !isDefault) {
            isDefault = true
            roleStatus = null
            permLauncher.launch(permissions)
        } else if (!nowDefault) {
            isDefault = false
        }
    }

    private fun openDefaultAppsSettings() {
        val intents = listOf(
            Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(android.provider.Settings.ACTION_SETTINGS),
        )
        for (i in intents) {
            if (runCatching { startActivity(i) }.isSuccess) return
        }
    }

    private fun requestDefault() {
        roleStatus = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            when {
                rm == null || !rm.isRoleAvailable(RoleManager.ROLE_SMS) ->
                    roleStatus = "This phone doesn't offer the SMS role to apps. Use the button below."
                rm.isRoleHeld(RoleManager.ROLE_SMS) -> checkDefault()
                else -> runCatching { roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_SMS)) }
                    .onFailure { roleStatus = "Couldn't open the system prompt (${it.javaClass.simpleName}). Use the button below." }
            }
        } else {
            @Suppress("DEPRECATION")
            roleLauncher.launch(
                Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName),
            )
        }
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            ACTION_OPEN_THREAD -> intent.getLongExtra(EXTRA_THREAD_ID, -1).takeIf { it > 0 }?.let { t ->
                intent.getLongExtra(EXTRA_MESSAGE_ID, 0L).takeIf { it != 0L }?.let { PendingFocus.set(t, it) }
                pendingRoute.value = "thread/$t"
            }
            Intent.ACTION_SENDTO, Intent.ACTION_VIEW, Intent.ACTION_SEND -> {
                val body = intent.getStringExtra("sms_body") ?: intent.getStringExtra(Intent.EXTRA_TEXT)
                val address = intent.data?.schemeSpecificPart?.substringBefore("?")?.split(",", ";")?.firstOrNull()?.trim()
                if (address.isNullOrBlank()) {
                    pendingRoute.value = "new?body=${Uri.encode(body.orEmpty())}"
                } else lifecycleScope.launch {
                    val id = withContext(Dispatchers.IO) { sift.repo.threadIdFor(address) }
                    pendingRoute.value = "thread/$id?draft=${Uri.encode(body.orEmpty())}"
                }
            }
        }
    }
}

@Composable
private fun AppLockScreen(onUnlock: () -> Unit) {
    // Ask each time the app comes to the front (not while it's being drawn in the background).
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { onUnlock() }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Default.Lock, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(18.dp))
        Text("Sift SMS is locked", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Use your fingerprint or screen lock to open your messages.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlock) { Text("Unlock") }
    }
}

@Composable
private fun SiftNavHost(pendingRoute: MutableStateFlow<String?>) {
    val nav = rememberNavController()
    val app = LocalContext.current.applicationContext as Application
    val mainVm: MainViewModel = viewModel { MainViewModel(app) }
    val pending by pendingRoute.collectAsStateWithLifecycle()

    LaunchedEffect(pending) {
        pending?.let { nav.navigate(it) { launchSingleTop = true }; pendingRoute.value = null }
    }
    val open: (Long) -> Unit = { nav.navigate("thread/$it") }

    NavHost(nav, startDestination = "home") {
        composable("home") {
            InboxScreen(
                vm = mainVm, openThread = open, newMessage = { nav.navigate("new?body=") },
                openSearch = { nav.navigate("search") { launchSingleTop = true } }, openSettings = { nav.navigate("settings") { launchSingleTop = true } },
                openSpam = { nav.navigate("spam") { launchSingleTop = true } },
                openArchived = { nav.navigate("archived") { launchSingleTop = true } },
                openBin = { nav.navigate("bin") { launchSingleTop = true } },
                openAccount = { key -> nav.navigate("account/${Uri.encode(key)}") },
            )
        }
        composable(
            "thread/{threadId}?draft={draft}",
            arguments = listOf(
                navArgument("threadId") { type = NavType.LongType },
                navArgument("draft") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { entry ->
            val threadId = entry.arguments?.getLong("threadId") ?: return@composable
            val vm: ThreadViewModel = viewModel(key = "thread-$threadId") { ThreadViewModel(app, threadId) }
            ConversationScreen(vm, entry.arguments?.getString("draft"), onBack = { nav.safePop(entry) })
        }
        composable(
            "new?body={body}",
            arguments = listOf(navArgument("body") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) { entry ->
            val body = entry.arguments?.getString("body").orEmpty()
            NewMessageScreen(onBack = { nav.safePop(entry) }, openThread = { id ->
                nav.navigate("thread/$id?draft=${Uri.encode(body)}") { popUpTo("home") }
            })
        }
        composable("search") { SearchScreen(onBack = { nav.safePop(it) }, openThread = open) }
        composable("settings") { SettingsScreen(mainVm, onBack = { nav.safePop(it) }, openRules = { nav.navigate("rules") }) }
        composable(
            "account/{key}", arguments = listOf(navArgument("key") { type = NavType.StringType }),
        ) { entry ->
            AccountScreen(mainVm, Uri.decode(entry.arguments?.getString("key").orEmpty()), onBack = { nav.safePop(entry) }, openThread = open)
        }
        composable("bin") { BinScreen(mainVm, onBack = { nav.safePop(it) }) }
        composable("archived") { ArchivedScreen(mainVm, onBack = { nav.safePop(it) }, openThread = open) }
        composable("rules") { MessageRulesScreen(mainVm, onBack = { nav.safePop(it) }) }
        composable("spam") { SpamScreen(mainVm, onBack = { nav.safePop(it) }, openThread = open) }
        composable("upcoming") { UpcomingScreen(mainVm, onBack = { nav.safePop(it) }, openThread = open) }
    }
}

@Composable
private fun PausedScreen(status: String?, onSetDefault: () -> Unit, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Default.PauseCircle, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.size(24.dp))
        Text("Sift is paused", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.size(16.dp))
        Text(
            "Another app is your default SMS app, so Sift has stopped reading messages and won't send notifications.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.size(12.dp))
        Text(
            "Nothing is lost: your settings, rules and reminders are kept. Set Sift as default again and new messages " +
                "are sorted and Finance and Reminders catch up.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(32.dp))
        Button(onClick = onSetDefault, Modifier.fillMaxWidth().height(56.dp)) { Text("Set as default SMS app") }
        Spacer(Modifier.size(10.dp))
        OutlinedButton(onClick = onOpenSettings, Modifier.fillMaxWidth().height(56.dp)) { Text("Choose in Settings → Default apps") }
        if (status != null) {
            Spacer(Modifier.size(16.dp))
            Text(status, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.size(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.TextButton(onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://vstechlabs-apps.github.io/sift/privacy.html"))) }
            }) { Text("Privacy policy") }
            androidx.compose.material3.TextButton(onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:vstechlabs.apps@gmail.com"))) }
            }) { Text("Contact") }
        }
    }
}

@Composable
private fun Onboarding(status: String?, onSetDefault: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        val appIcon = AppIcon.current(LocalContext.current)
        Surface(shape = RoundedCornerShape(28.dp), color = appIcon.bg, modifier = Modifier.size(88.dp)) {
            Image(painterResource(appIcon.fg), null, Modifier.fillMaxSize().scale(1.5f))
        }
        Spacer(Modifier.size(28.dp))
        Text("Your SMS,\nsorted.", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.size(24.dp))
        listOf(
            Icons.Default.Inbox to "Personal, Transactions, OTPs and Promotions tabs",
            Icons.Default.Event to "Bill due dates and train/flight reminders",
            Icons.Default.Lock to "Works offline. No internet permission, no ads",
        ).forEach { (icon, text) ->
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(16.dp))
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Spacer(Modifier.size(20.dp))
        Text(
            "Android only lets the default SMS app receive and manage messages. Your existing messages stay where they are.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(32.dp))
        Button(onClick = onSetDefault, Modifier.fillMaxWidth().height(56.dp)) { Text("Set as default SMS app") }
        Spacer(Modifier.size(10.dp))
        OutlinedButton(onClick = onOpenSettings, Modifier.fillMaxWidth().height(56.dp)) { Text("Choose in Settings → Default apps") }
        if (status != null) {
            Spacer(Modifier.size(16.dp))
            Text(status, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Shows the last crash report once, with a button to copy it. */
@Composable
private fun CrashDialog() {
    val ctx = LocalContext.current
    var report by remember { mutableStateOf(app.sift.sms.CrashLog.read(ctx)) }
    val text = report ?: return
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { app.sift.sms.CrashLog.clear(ctx); report = null },
        title = { Text("Sift crashed last time") },
        text = {
            Column {
                Text("Copy this report and send it to the developer so it can be fixed.")
                Spacer(Modifier.size(8.dp))
                Text(text.lines().take(8).joinToString("\n"), style = MaterialTheme.typography.bodySmall, maxLines = 8)
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                app.sift.sms.notify.Notifier.copyToClipboard(ctx, "Sift crash report", text)
                app.sift.sms.CrashLog.clear(ctx); report = null
            }) { Text("Copy report") }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = { app.sift.sms.CrashLog.clear(ctx); report = null }) { Text("Dismiss") }
        },
    )
}

/**
 * Back from a screen only while that screen is fully shown, and never past the home screen.
 * A second tap during the exit animation (e.g. on the spot where the back arrow was) used to pop
 * "home" too and leave a blank screen.
 */
private fun androidx.navigation.NavController.safePop(entry: androidx.navigation.NavBackStackEntry) {
    if (entry.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) && previousBackStackEntry != null) {
        popBackStack()
    }
}
