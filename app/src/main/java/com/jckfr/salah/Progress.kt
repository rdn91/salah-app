package com.jckfr.salah

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

@Composable
private fun Panel(title: String, content: @Composable () -> Unit) = Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
fun ProgressScreen(version: Int) {
    val ctx = LocalContext.current
    val db = LogDb.get(ctx)
    val log = remember(version) { db.all() }
    val reasons = remember(version) { db.reasons() }
    val today = LocalDate.now()
    val (cur, best) = remember(log) { Stats.streaks(log, today) }
    val days = remember(today) { (27 downTo 0).map { today.minusDays(it.toLong()) } }
    // Excused and unlogged prayers don't count for or against the on-time rate.
    val window = days.flatMap { (log[it] ?: IntArray(5)).asList() }
    val counted = window.count { it == St.ON_TIME || it == St.LATE || it == St.MISSED }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.tab_progress), Modifier.padding(horizontal = 4.dp, vertical = 8.dp), style = MaterialTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat(stringResource(R.string.current_streak), pluralStringResource(R.plurals.days, cur, cur), MaterialTheme.colorScheme.primary)
            Stat(stringResource(R.string.best_streak), pluralStringResource(R.plurals.days, best, best))
            Stat(stringResource(R.string.on_time_4w), if (counted == 0) "–" else "${window.count { it == St.ON_TIME } * 100 / counted}%")
        }

        Panel(stringResource(R.string.last_4_weeks)) {
            PrayerGrid(log, days)
            Legend()
        }

        if (counted > 0) Panel(stringResource(R.string.on_time_by_prayer)) {
            for (i in 0..4) {
                val slots = days.map { log[it]?.get(i) ?: St.NONE }
                val n = slots.count { it == St.ON_TIME || it == St.LATE || it == St.MISSED }
                Bar(prayerName(i), slots.count { it == St.ON_TIME }, n, MaterialTheme.colorScheme.primary)
            }
        }

        Panel(stringResource(R.string.calendar)) { MonthRings(log, today) }

        if (reasons.sum() > 0) Panel(stringResource(R.string.what_makes_late)) {
            val labels = stringArrayResource(R.array.late_reasons)
            labels.indices.sortedByDescending { reasons[it] }.filter { reasons[it] > 0 }.forEach {
                Bar(labels[it], reasons[it], reasons.sum(), MaterialTheme.colorScheme.tertiary)
            }
        }
        if (log.isEmpty()) Text(stringResource(R.string.progress_empty), Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RowScope.Stat(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface) =
    Card(Modifier.weight(1f), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 2)
            Text(value, style = MaterialTheme.typography.headlineSmall.merge(Tabular), color = color, maxLines = 1)
        }
    }

/** Four weeks at a glance: a row per prayer, a column per day, each cell in its logged status color. */
@Composable
private fun PrayerGrid(log: Map<LocalDate, IntArray>, days: List<LocalDate>) {
    val ctx = LocalContext.current
    val names = stringArrayResource(R.array.prayers)
    val colors = (0..4).map { if (it == St.NONE) MaterialTheme.colorScheme.outlineVariant else statusColor(it) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row {
        Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            names.forEach { Box(Modifier.height(16.dp), contentAlignment = Alignment.CenterStart) { Text(it, style = MaterialTheme.typography.labelMedium, color = muted) } }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.fillMaxWidth().height(96.dp)) {
                val gap = 3.dp.toPx(); val vGap = 4.dp.toPx(); val h = 16.dp.toPx()
                val w = (size.width - gap * (days.size - 1)) / days.size
                days.forEachIndexed { d, date ->
                    val s = log[date] ?: IntArray(5)
                    val x = (if (rtl) days.size - 1 - d else d) * (w + gap)
                    for (i in 0..4) drawRoundRect(colors[s[i]], Offset(x, i * (h + vGap)), Size(w, h), CornerRadius(2.dp.toPx()))
                }
            }
            Row {
                Text(days.first().format(DateTimeFormatter.ofPattern("d MMM", ctx.appLocale())), style = MaterialTheme.typography.labelSmall, color = muted)
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.today), style = MaterialTheme.typography.labelSmall, color = muted)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() = FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf(St.ON_TIME, St.LATE, St.MISSED, St.EXCUSED, St.NONE).forEach { s ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(if (s == St.NONE) MaterialTheme.colorScheme.outlineVariant else statusColor(s), CircleShape))
            Text(statusLabel(s), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A month of days, each drawn as its own five-prayer ring. */
@Composable
private fun MonthRings(log: Map<LocalDate, IntArray>, today: LocalDate) {
    val ctx = LocalContext.current
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.prev_month)) }
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", ctx.appLocale())), Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleSmall)
            IconButton(onClick = { month = month.plusMonths(1) }, enabled = month < YearMonth.now()) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_month))
            }
        }
        Row {
            for (d in DayOfWeek.entries) Text(d.getDisplayName(TextStyle.NARROW, ctx.appLocale()), Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall, color = muted, textAlign = TextAlign.Center)
        }
        val lead = month.atDay(1).dayOfWeek.value - 1
        for (w in 0 until (lead + month.lengthOfMonth() + 6) / 7) Row {
            for (c in 0..6) {
                val dayNum = w * 7 + c - lead + 1
                Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                    if (dayNum in 1..month.lengthOfMonth()) {
                        val d = month.atDay(dayNum)
                        if (!d.isAfter(today)) FiveRing(log[d] ?: IntArray(5), Modifier.fillMaxSize().padding(4.dp), stroke = 2.5.dp)
                        Text("$dayNum", style = MaterialTheme.typography.labelSmall.merge(Tabular),
                            fontWeight = if (d == today) FontWeight.Medium else null,
                            color = when { d == today -> MaterialTheme.colorScheme.primary; d.isAfter(today) -> MaterialTheme.colorScheme.outline; else -> MaterialTheme.colorScheme.onSurface })
                    }
                }
            }
        }
    }
}

@Composable
private fun Bar(label: String, n: Int, total: Int, color: Color) {
    val pct = if (total == 0) 0 else n * 100 / total
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text("$pct%", style = MaterialTheme.typography.bodyMedium.merge(Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(pct / 100f).background(color))
        }
    }
}
