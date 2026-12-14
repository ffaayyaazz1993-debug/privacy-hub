package com.privacyhub.app.ui.detox

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Package names that must never be picked as a Dumb Phone slot. */
private val DUMB_EXCLUDED_PKGS = setOf(
    "com.android.systemui",
    "android",
)

/**
 * Dumb Phone interface (Detox → INTRA → + FAB → Dumb Phone).
 *
 * Minimal by design: a wide clock panel at top-center, then a left vertical
 * column with Phone and Messages followed by the three quick-launch slots
 * ("Add App 1..3" until an app is assigned). Phone/Messages are real intents;
 * a filled slot launches the chosen app; the small ✕ clears the slot.
 */
@Composable
fun DumbPhoneScreen(onBack: () -> Unit) {
    val repo = repository()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val slots by repo.observeDumbSlots.collectAsStateWithLifecycle(emptyList())
    var pickingSlot by remember { mutableStateOf(0) }

    // One 10 s ticker is enough for a minute-resolution clock and costs one
    // recomposition per tick, not per frame.
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(10_000L)
        }
    }
    val timeText = remember(nowMs) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(nowMs))
    }
    val dateText = remember(nowMs) {
        SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date(nowMs))
    }

    val slotMap = remember(slots) { slots.associateBy { it.slotIndex } }

    if (pickingSlot != 0) {
        DumbAppPickerDialog(
            onPick = { pkg, label ->
                // Capture the slot index NOW: the coroutine body would read
                // pickingSlot after it is zeroed below and write slot 0.
                val slot = pickingSlot
                scope.launch {
                    withContext(Dispatchers.IO) { repo.setDumbSlot(slot, pkg, label) }
                }
                pickingSlot = 0
            },
            onDismiss = { pickingSlot = 0 }
        )
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Small back affordance to the Lock Now selector.
        Text(
            "← Back",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.Start).clickable { onBack() }
                .padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Top-center clock panel: wide, rounded, offset down from the top edge.
        Card(
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    timeText,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    dateText,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(Modifier.height(36.dp))

        // Left vertical column: Phone → Messages → the three slots.
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DumbTextItem("Phone", bold = true) {
                launchOrToast(context, Intent(Intent.ACTION_DIAL))
            }
            Spacer(Modifier.height(10.dp))
            DumbTextItem("Messages", bold = true) {
                // CATEGORY_APP_MESSAGING is the canonical "open the messaging
                // app" intent; a bare smsto: URI does not resolve when no
                // default SMS package is set (verified on the Nokia C12 Pro).
                launchOrToast(context, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING))
            }

            Spacer(Modifier.height(28.dp))

            for (i in 1..3) {
                val slot = slotMap[i]
                if (slot == null) {
                    DumbTextItem("Add App $i", bold = false) { pickingSlot = i }
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DumbTextItem(slot.label, bold = true, onClick = {
                            launchOrToast(
                                context,
                                context.packageManager.getLaunchIntentForPackage(slot.packageName)
                            )
                        })
                        Spacer(Modifier.weight(1f))
                        Text(
                            "✕",
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable {
                                scope.launch {
                                    withContext(Dispatchers.IO) { repo.clearDumbSlot(i) }
                                }
                            }.padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}

/** One bold/plain text row of the dumb interface with a generous touch target. */
@Composable
private fun DumbTextItem(text: String, bold: Boolean, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 22.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clickable { onClick() }.padding(vertical = 12.dp, horizontal = 4.dp)
    )
}

private fun launchOrToast(context: Context, intent: Intent?) {
    if (intent == null) {
        Toast.makeText(context, "App can no longer be opened.", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(context, "App can no longer be opened.", Toast.LENGTH_SHORT).show()
    }
}

private fun dumbLaunchableApps(context: Context): List<Triple<String, String, Drawable>> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .mapNotNull { ri ->
            val pkg = ri.activityInfo.packageName
            if (pkg == context.packageName || pkg in DUMB_EXCLUDED_PKGS ||
                pkg.contains("launcher") || pkg.contains("systemui")
            ) null
            else Triple(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm))
        }
        .sortedBy { it.second.lowercase() }
}

/**
 * Picker for the "Add App N" slots. Mirrors the Detox app picker pattern:
 * PackageManager query remembered once, icons decoded at 48dp.
 */
@Composable
private fun DumbAppPickerDialog(
    onPick: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val apps = remember(query) {
        dumbLaunchableApps(context)
            .filter { query.isBlank() || it.second.contains(query, true) || it.first.contains(query, true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose an app") },
        text = {
            Column {
                LazyColumn(Modifier.fillMaxWidth()) {
                    items(apps, key = { it.first }) { (pkg, label, icon) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(pkg, label) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                bitmap = remember(pkg) { icon.toBitmap(48, 48).asImageBitmap() },
                                contentDescription = null,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                Text(
                                    pkg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}