package com.privacyhub.app.ui.detox

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.privacyhub.app.data.db.DetoxProfileEntity

/**
 * The Focus <-> Detox link, rendered on the focus profile screen between the
 * dial and the timer action buttons.
 *
 * Order of operations the user follows: toggle Detox on, pick a profile from the
 * detox section, then read the chosen profile name next to the toggle. The
 * selection is stored on the focus profile itself, so it survives leaving the
 * screen and returns on the next visit.
 *
 * A linked detox lives and dies with the timer's state: starting the timer
 * activates it, pausing suspends it, resuming restores it, and stopping the
 * timer releases it.
 */
@Composable
fun TimerDetoxLink(
    enabled: Boolean,
    profiles: List<DetoxProfileEntity>,
    selectedId: Long?,
    liveProfileName: String?,
    onEnabledChange: (Boolean) -> Unit,
    onSelectProfile: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    // While a focus session is live the dial owns the detox: this row degrades
    // to a read-only status line. The user configures the link before starting.
    locked: Boolean = false,
    // Minutes the linked profile defends for, shown so the user knows how long
    // the block runs before the timer even starts.
    durationMinutes: Int? = null,
) {
    val selected = profiles.firstOrNull { it.id == selectedId }
    // While a timer is running the live profile is authoritative, so the row
    // names what is actually protecting this session rather than the saved
    // preference (which can lag behind a resolution the domain layer made).
    val displayName = liveProfileName ?: selected?.name

    Column(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Toggle pill: the same green the active detox uses elsewhere.
            // Locked it is a status light, not a control — the dial owns it.
            val on = Color(0xFF2E7D32)
            val off = MaterialTheme.colorScheme.surfaceVariant
            Box(
                modifier = Modifier
                    .size(width = 52.dp, height = 30.dp)
                    .background(if (enabled) on else off, CircleShape)
                    .clickable(enabled = !locked) { onEnabledChange(!enabled) }
                    .padding(3.dp),
                contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(
                    Modifier.size(24.dp).background(Color.White, CircleShape)
                )
            }
            Spacer(Modifier.width(10.dp))

            // Profile name beside the toggle — the user's confirmation that the
            // right detox profile is attached.
            Text(
                text = displayName ?: if (enabled) "Choose profile" else "Digital Detox",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            // Locked: read the duration instead of offering to re-pick a profile.
            if (locked && durationMinutes != null) {
                Text(
                    text = durationLabel(durationMinutes),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (enabled && profiles.isNotEmpty()) {
                var open by remember { mutableStateOf(false) }
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { open = true }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Profile", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            Icons.Rounded.ExpandMore, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        if (profiles.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No profiles yet", style = MaterialTheme.typography.labelMedium) },
                                onClick = { open = false },
                            )
                        }
                        profiles.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.name, style = MaterialTheme.typography.labelMedium) },
                                onClick = { open = false; onSelectProfile(p.id) },
                            )
                        }
                    }
                }
            }
        }

        if (enabled) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    profiles.isEmpty() ->
                        "Create a profile in the Detox section to pick one."
                    locked ->
                        "Running with this timer — pause suspends the block."
                    liveProfileName != null ->
                        "Blocking with \"$liveProfileName\" while this timer runs."
                    selected != null ->
                        "Pausing this timer suspends the block; resuming restores it."
                    else -> "Pick a profile to link."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "45 min", "1 hr", "1 hr 15 min" — reads better than bare minutes once long. */
private fun durationLabel(minutes: Int): String = when {
    minutes <= 0 -> "No end"
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} hr"
    else -> "${minutes / 60} hr ${minutes % 60} min"
}
