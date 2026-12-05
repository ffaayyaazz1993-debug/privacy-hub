package com.privacyhub.app.ui.detox

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.launch

/**
 * Toll Gate activity — shown when a blocked app is opened during an active
 * detox session. Offers three toll types (Breath, Recall, Map) each granting
 * a time-boxed pass. Uses Compose inside a ComponentActivity so the poll
 * service can launch it via Intent.
 *
 * launchMode is singleTask (see AndroidManifest) so a second blocked app
 * re-uses this instance through [onNewIntent] rather than stacking a gate over
 * a gate. [dismissIfShowing] lets the poller drop a visible gate as soon as
 * the foreground app is no longer blocked one, so the gate never covers
 * FocusMap itself or any allowed app.
 */
class TollGateActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d("TollGateActivity", "onCreate started")
        render()
        Log.d("TollGateActivity", "onCreate finished")
    }

    override fun onNewIntent(newIntent: Intent) {
        super.onNewIntent(newIntent)
        Log.d("TollGateActivity", "onNewIntent -> ${newIntent.getStringExtra("packageName")}")
        setIntent(newIntent)
        render()
    }

    override fun onResume() {
        super.onResume()
        instance = this
        Log.d("TollGateActivity", "onResume")
    }

    override fun onPause() {
        super.onPause()
        Log.d("TollGateActivity", "onPause")
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun render() {
        val pkg = intent.getStringExtra("packageName") ?: ""
        val label = intent.getStringExtra("label") ?: pkg
        Log.d("TollGateActivity", "render pkg=$pkg label=$label")
        setContent { TollGateScreen(packageName = pkg, appLabel = label, onDone = { finish() }) }
    }

    companion object {
        /** The gate currently on screen, if any. */
        @Volatile
        private var instance: TollGateActivity? = null

        /**
         * Finish a visible Toll Gate. The poller calls this when the foreground
         * package is not a blocked one (FocusMap, launcher, allowed apps), so a
         * stale gate never hides the app the user is actually in.
         */
        fun dismissIfShowing() {
            val gate = instance ?: return
            instance = null
            gate.runOnUiThread { if (!gate.isFinishing && !gate.isDestroyed) gate.finish() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TollGateScreen(
    packageName: String,
    appLabel: String,
    onDone: () -> Unit
) {
    val repo = repository()
    val scope = rememberCoroutineScope()
    var selectedToll by remember { mutableStateOf<TollType?>(null) }
    var loading by remember { mutableStateOf(false) }
    val passMinutes = 10 // default

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // App header
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(appLabel, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, maxLines = 1)
                Text("is blocked during your focus session",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(24.dp))

        // Toll options
        Text("Choose a toll to pass", style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(16.dp))

        TollOptionCard(
            type = TollType.BREATH,
            icon = Icons.Filled.Psychology,
            title = "Breath toll",
            subtitle = "30-second breathing ring",
            selected = selectedToll == TollType.BREATH,
            onClick = { selectedToll = TollType.BREATH }
        )
        Spacer(Modifier.height(12.dp))
        TollOptionCard(
            type = TollType.RECALL,
            icon = Icons.Filled.Favorite,
            title = "Recall toll",
            subtitle = "Answer a due flashcard from your deck",
            selected = selectedToll == TollType.RECALL,
            onClick = { selectedToll = TollType.RECALL }
        )
        Spacer(Modifier.height(12.dp))
        TollOptionCard(
            type = TollType.MAP,
            icon = Icons.Filled.SelfImprovement,
            title = "Map toll",
            subtitle = "Recall one node from your active project",
            selected = selectedToll == TollType.MAP,
            onClick = { selectedToll = TollType.MAP }
        )
        Spacer(Modifier.height(24.dp))

        // Action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(onClick = onDone,
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold)
            }
            Button(onClick = {
                selectedToll?.let { t ->
                    loading = true
                    scope.launch {
                        repo.grantTollPass(packageName, passMinutes, t.name)
                        repo.logTollEvent(packageName, 0, t.name, passMinutes) // profileId 0 = manual
                        loading = false
                        onDone()
                    }
                }
            }, enabled = selectedToll != null && !loading,
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary)) {
                if (loading) CircularProgressIndicator()
                else Text("Grant $passMinutes-min pass", style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

enum class TollType { BREATH, RECALL, MAP }

@Composable
fun TollOptionCard(
    type: TollType,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 4.dp else 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(48.dp)
                .background(if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall,
                    maxLines = 1)
            }
            if (selected) {
                Icon(Icons.Filled.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp))
            }
        }
    }
}
