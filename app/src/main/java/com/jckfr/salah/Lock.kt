package com.jckfr.salah

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZonedDateTime

/** Amiri Quran (OFL-1.1), drawn for the Uthmani Quran text from Tanzil. */
val QuranFont = FontFamily(Font(R.font.amiri_quran))

object Lock {
    /** The prayer that should block the phone right now, or -1. */
    fun activePrayer(ctx: Context): Int {
        val p = Prefs(ctx)
        if (!p.lockEnabled || p.period || System.currentTimeMillis() < p.snoozeUntil) return -1
        val now = ZonedDateTime.now()
        val day = p.day(now.toLocalDate()) ?: return -1
        return activeIndex(day, now, LogDb.get(ctx).day(day.date), p.lockDelay)
    }

    /** Pure lock rule: the running prayer, once [delayMin] has passed, if it isn't logged yet; else -1. */
    fun activeIndex(day: DayTimes, now: ZonedDateTime, logged: IntArray, delayMin: Int): Int {
        val i = day.current(now)
        if (i < 0 || now.isBefore(day.prayers[i].plusMinutes(delayMin.toLong()))) return -1
        return if (logged[i] == St.NONE) i else -1
    }

    /** Running, not just switched on: after a force-stop Android leaves it enabled but unbound until toggled again. */
    fun serviceOn(ctx: Context): Boolean =
        ctx.getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == ctx.packageName }

    /** Straight to this service's own switch where Android allows it, else the accessibility list. */
    fun openSettings(ctx: Context) {
        val detail = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(Intent.EXTRA_COMPONENT_NAME, android.content.ComponentName(ctx, LockService::class.java).flattenToString())
        try { ctx.startActivity(detail) } catch (_: Exception) { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }

    /** Puts the block screen up if a prayer is due, and keeps it up. The running accessibility service is what lets it start from the background. */
    fun show(ctx: Context) {
        LockService.watch()
        val i = activePrayer(ctx)
        if (i < 0 || !serviceOn(ctx) || inCall(ctx)) return
        ctx.startActivity(Intent(ctx, LockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK).putExtra("prayer", i))
    }

    /** Never cover a call, ringing included: some phones ring from a package that isn't the default dialer. */
    private fun inCall(ctx: Context): Boolean {
        val mode = ctx.getSystemService(AudioManager::class.java).mode
        return mode == AudioManager.MODE_RINGTONE || mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
    }
}

/**
 * Watches which app comes to the foreground; nothing else is read. Any app but calls and Salah itself brings the block back,
 * and while a prayer is due it checks every [TICK_MS] too: Android can refuse a start just after Home is pressed.
 */
class LockService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    /** The app underneath; the shade and system dialogs float over it and don't count. */
    private var app: String? = null
    private var watching = false

    private val tick = object : Runnable {
        override fun run() {
            if (Lock.activePrayer(this@LockService) < 0) { watching = false; return }
            val awake = getSystemService(PowerManager::class.java).isInteractive // never wake a sleeping screen over and over
            if (awake && app?.let(::allowed) == false) Lock.show(this@LockService)
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onServiceConnected() { instance = this; start() }

    override fun onDestroy() { instance = null; handler.removeCallbacks(tick); super.onDestroy() }

    private fun start() { if (!watching) { watching = true; handler.post(tick) } }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg in OVERLAYS) return
        app = pkg
        if (!allowed(pkg)) Lock.show(this)
    }

    private fun allowed(pkg: String) = pkg == packageName || pkg in ALLOWED ||
        pkg == getSystemService(TelecomManager::class.java)?.defaultDialerPackage ||
        pkg == Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')

    override fun onInterrupt() = Unit

    companion object {
        private const val TICK_MS = 1500L
        private var instance: LockService? = null
        /** Called on the main thread whenever a block may be due. */
        fun watch() { instance?.start() }

        private val OVERLAYS = setOf("android", "com.android.systemui")
        private val ALLOWED = setOf(
            "com.android.phone", "com.android.server.telecom", "com.android.emergency",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        )
    }
}

class LockActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.localized())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit // the block stays until they choose
        })
        val prayer = intent.getIntExtra("prayer", 0).coerceIn(PRAYERS.indices)
        setContent { LockScreen(prayer, onPrayed = { stopAdhan(); finish() }, onLater = ::finish) }
    }

    private fun stopAdhan() = stopService(Intent(this, AdhanService::class.java))

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) && AdhanService.playing) {
            stopAdhan(); return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

// The block screen is the icon itself: its deep green field and cream type, the same in light and dark mode.
private val LockColors = darkColorScheme(
    background = Color(0xFF0F3D33), surface = Color(0xFF0F3D33), onSurface = Color(0xFFF2ECE0), onSurfaceVariant = Color(0xFFB9CDC5),
    surfaceContainerHighest = Color(0xFF15493D), outline = Color(0xFF7FA397), outlineVariant = Color(0xFF2B5D51),
    primary = Color(0xFFF2ECE0), onPrimary = Color(0xFF0F3D33), secondaryContainer = Color(0xFF235A4D), onSecondaryContainer = Color(0xFFF2ECE0),
)

@Composable
private fun LockScreen(prayer: Int, onPrayed: () -> Unit, onLater: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { Prefs(ctx) }
    val dua = remember { LockContent.duas(ctx).random() }
    val quiz = remember { LockContent.quiz(ctx).random() }
    val time = remember { p.day(LocalDate.now())?.prayers?.get(prayer)?.let(ctx::hm).orEmpty() }
    var showQuiz by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Int?>(null) }

    MaterialTheme(colorScheme = LockColors) { Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp)) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 48.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(NowGold, RoundedCornerShape(4.dp)))
                    Text("${prayerName(prayer)} · $time", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(stringResource(R.string.lock_title, prayerName(prayer)), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Medium)
                Text(stringResource(R.string.lock_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !showQuiz, onClick = { showQuiz = false }, label = { Text(stringResource(R.string.dua)) })
                    FilterChip(selected = showQuiz, onClick = { showQuiz = true }, label = { Text(stringResource(R.string.quiz)) })
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!showQuiz) {
                            Text(dua.arabic, Modifier.fillMaxWidth(), fontFamily = QuranFont, fontSize = 24.sp, lineHeight = 44.sp,
                                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Rtl))
                            if (!ctx.isArabic() && dua.translit.isNotBlank()) Text(dua.translit, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            if (dua.meaning.isNotBlank()) Text(dua.meaning, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(dua.source, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
                        } else {
                            Text(quiz.question, style = MaterialTheme.typography.titleMedium)
                            quiz.options.forEachIndexed { i, o ->
                                val mark = when { picked == null -> ""; i == quiz.answer -> "  ✓"; i == picked -> "  ✗"; else -> "" }
                                val pick = { if (picked == null) picked = i }
                                if (picked != null && i == quiz.answer) Button(onClick = pick, Modifier.fillMaxWidth()) { Text(o + mark) }
                                else OutlinedButton(onClick = pick, Modifier.fillMaxWidth()) { Text(o + mark) }
                            }
                            picked?.let { Text(if (it == quiz.answer) stringResource(R.string.quiz_right) else stringResource(R.string.quiz_wrong, quiz.options[quiz.answer])) }
                        }
                    }
                }
            }
            Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    LogDb.get(ctx).set(LocalDate.now(), prayer, St.ON_TIME)
                    androidx.core.app.NotificationManagerCompat.from(ctx).cancel(Alarms.id(prayer))
                    PrayerWidget.update(ctx)
                    onPrayed()
                }, Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.i_prayed_wallahi), style = MaterialTheme.typography.titleMedium) }
                TextButton(onClick = {
                    p.snoozeUntil = System.currentTimeMillis() + p.snoozeMin * 60_000L
                    Alarms.schedule(ctx) // comes back when the snooze ends, even if they never switch apps
                    onLater() // the adhan plays on
                }, Modifier.fillMaxWidth().height(48.dp)) { Text(stringResource(R.string.remind_in, p.snoozeMin)) }
            }
        }
    } }
}
