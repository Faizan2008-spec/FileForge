package com.faizan.fileforge.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faizan.fileforge.core.DeviceMonitor
import com.faizan.fileforge.model.BatterySnapshot
import com.faizan.fileforge.ui.theme.AccentAmber
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.AccentEmerald
import com.faizan.fileforge.ui.theme.SlateBorder
import com.faizan.fileforge.ui.theme.SlateCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun DeviceScreen(onToast: (String) -> Unit) {
    val context = LocalContext.current
    var battery by remember { mutableStateOf(DeviceMonitor.collectBattery(context)) }
    var specs by remember { mutableStateOf(DeviceMonitor.collectSpecs(context)) }
    val powerHistory = remember { mutableStateListOf<Float>() }

    LaunchedEffect(Unit) {
        while (true) {
            val (b, s) = withContext(Dispatchers.IO) {
                DeviceMonitor.collectBattery(context) to DeviceMonitor.collectSpecs(context)
            }
            battery = b
            specs = s
            powerHistory.add(b.powerWatts)
            if (powerHistory.size > 40) powerHistory.removeAt(0)
            delay(2000L)
        }
    }

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Device & Battery", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    val json = DeviceMonitor.exportJson(specs, battery)
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("device_report", json))
                    onToast("Copied JSON report")
                }) { Icon(Icons.Outlined.ContentCopy, "Copy JSON") }
                IconButton(onClick = {
                    val json = DeviceMonitor.exportJson(specs, battery)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_TEXT, json)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share Device Report"))
                }) { Icon(Icons.Outlined.Share, "Share JSON") }
            }
        }

        // Live Battery Card
        item {
            Card(colors = CardDefaults.cardColors(containerColor = SlateCard), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${battery.level}%",
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (battery.status == "Charging") AccentEmerald else AccentCyan
                            )
                            Text("${battery.status} • ${battery.plugged} • ${battery.health}", style = MaterialTheme.typography.bodySmall)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                String.format(Locale.US, "%.2f W", battery.powerWatts),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentAmber
                            )
                            Text(
                                String.format(Locale.US, "%.0f mA  •  %d mV", battery.currentMa, battery.voltageMv),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                String.format(Locale.US, "%.1f °C  •  %s", battery.temperatureC, battery.technology),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    // Live power history graph
                    Text("Live Power Curve (W)", style = MaterialTheme.typography.labelMedium, color = AccentCyan)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                    ) {
                        drawLine(SlateBorder, Offset(0f, size.height), Offset(size.width, size.height), 2f)
                        drawLine(SlateBorder, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1f)
                        if (powerHistory.size >= 2) {
                            val maxW = (powerHistory.maxOrNull() ?: 5f).coerceAtLeast(5f)
                            val path = Path()
                            val stepX = size.width / (powerHistory.size - 1).coerceAtLeast(1)
                            powerHistory.forEachIndexed { idx, w ->
                                val x = idx * stepX
                                val y = size.height - ((w / maxW) * size.height * 0.9f)
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, color = AccentAmber, style = Stroke(width = 4f))
                        }
                    }

                    battery.chargeCounterMah?.let {
                        Text(
                            String.format(Locale.US, "Charge Counter: %.0f mAh", it),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // Spec sections
        items(specs) { sec ->
            Card(colors = CardDefaults.cardColors(containerColor = SlateCard), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(sec.title, style = MaterialTheme.typography.titleMedium, color = AccentCyan)
                    Spacer(Modifier.height(2.dp))
                    sec.items.forEach { (k, v) ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(k, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(108.dp))
                            Text(v, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
