package com.jckfr.salah

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.view.Surface
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Signed smallest difference a - b in degrees, in (-180, 180]. */
private fun angleDiff(a: Float, b: Float) = ((a - b + 540f) % 360f) - 180f

@Composable
fun QiblaScreen(p: Prefs) {
    val ctx = LocalContext.current
    val lat = p.lat ?: return
    val lng = p.lng ?: return
    val qibla = remember(lat, lng) { PrayerCalc.qibla(lat, lng).toFloat() }
    val km = remember(lat, lng) { FloatArray(1).also { Location.distanceBetween(lat, lng, 21.4225, 39.8262, it) }[0] / 1000 }
    var heading by remember { mutableStateOf<Float?>(null) }
    var needsCalibration by remember { mutableStateOf(false) }

    DisposableEffect(lat, lng) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val declination = GeomagneticField(lat.toFloat(), lng.toFloat(), 0f, System.currentTimeMillis()).declination
        val listener = object : SensorEventListener {
            val r = FloatArray(9); val screen = FloatArray(9); val o = FloatArray(3)
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(r, e.values)
                // Sensor axes follow the device's natural orientation; align them with how the screen is turned.
                val (x, y) = when (ContextCompat.getDisplayOrDefault(ctx).rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(r, x, y, screen)
                SensorManager.getOrientation(screen, o)
                val trueHeading = (Math.toDegrees(o[0].toDouble()).toFloat() + declination + 360f) % 360f
                // Low-pass filter so the dial doesn't jitter.
                heading = heading?.let { (it + 0.15f * angleDiff(trueHeading, it) + 360f) % 360f } ?: trueHeading
            }
            override fun onAccuracyChanged(s: Sensor, accuracy: Int) { needsCalibration = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW }
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }

    val h = heading
    val aligned = h != null && abs(angleDiff(qibla, h)) < 5f
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(aligned) { if (aligned) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }

    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    val gold = MaterialTheme.colorScheme.tertiary
    val measurer = rememberTextMeasurer()

    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.tab_qibla), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.align(Alignment.Start).padding(top = 8.dp))
        Text(
            when {
                h == null -> stringResource(R.string.no_compass, qibla.roundToInt())
                aligned -> stringResource(R.string.facing_qibla)
                else -> stringResource(if (angleDiff(qibla, h) > 0) R.string.turn_right else R.string.turn_left, abs(angleDiff(qibla, h)).roundToInt())
            },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium, color = if (aligned) primary else onSurface,
        )
        val desc = stringResource(R.string.compass_desc, qibla.roundToInt())
        Canvas(Modifier.size(300.dp).semantics { contentDescription = desc }) {
            val c = center; val rad = size.minDimension / 2
            drawCircle(if (aligned) primary else outline, rad - 4, style = Stroke(if (aligned) 8f else 4f))
            rotate(-(h ?: 0f)) {
                for (d in 0 until 360 step 15) {
                    val a = Math.toRadians(d.toDouble())
                    val inner = if (d % 90 == 0) rad - 40 else rad - 22
                    drawLine(outline, Offset(c.x + inner * sin(a).toFloat(), c.y - inner * cos(a).toFloat()),
                        Offset(c.x + (rad - 8) * sin(a).toFloat(), c.y - (rad - 8) * cos(a).toFloat()), 3f)
                }
                listOf("N" to 0, "E" to 90, "S" to 180, "W" to 270).forEach { (l, d) ->
                    val a = Math.toRadians(d.toDouble()); val r = rad - 62
                    val t = measurer.measure(l, TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = onSurface))
                    drawText(t, topLeft = Offset(c.x + r * sin(a).toFloat() - t.size.width / 2, c.y - r * cos(a).toFloat() - t.size.height / 2))
                }
                val q = Math.toRadians(qibla.toDouble())
                val tip = Offset(c.x + (rad - 30) * sin(q).toFloat(), c.y - (rad - 30) * cos(q).toFloat())
                drawLine(gold, c, tip, 10f)
                // A small Kaaba at the needle's tip: black cube with a gold band.
                rotate(qibla, tip) {
                    drawRect(Color(0xFF1B1B1B), Offset(tip.x - 18f, tip.y - 18f), Size(36f, 36f))
                    drawRect(gold, Offset(tip.x - 18f, tip.y - 9f), Size(36f, 6f))
                }
            }
            drawLine(primary, Offset(c.x, c.y - rad + 4), Offset(c.x, c.y - rad + 36), 8f) // top of phone
            drawCircle(onSurface, 8f, c)
        }
        Text(stringResource(R.string.qibla_info, qibla.roundToInt(), "%,d".format(ctx.appLocale(), km.roundToInt())), style = MaterialTheme.typography.bodyMedium)
        if (needsCalibration) Text(stringResource(R.string.calibrate), color = MaterialTheme.colorScheme.error)
        Text(stringResource(R.string.hold_flat), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
