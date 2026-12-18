package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettings
import com.example.data.local.SettingsRepository
import com.example.data.local.VaultManager
import com.example.data.model.Note
import com.example.ui.theme.LinkUpTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BlockNoteWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val initialConfig = BlockNoteWidgetPrefs.getConfig(applicationContext, appWidgetId)
        val settingsRepo = SettingsRepository(applicationContext, VaultManager(applicationContext))

        setContent {
            val appSettings by settingsRepo.settingsFlow.collectAsState(initial = AppSettings())
            val scope = rememberCoroutineScope()
            var notes by remember { mutableStateOf<List<Note>>(emptyList()) }

            LaunchedEffect(Unit) {
                notes = withContext(Dispatchers.IO) {
                    AppDatabase.getDatabase(applicationContext).noteDao()
                        .getAllNotesRawSync()
                        .filter { !it.isTrashed && !it.isArchived }
                        .sortedByDescending { it.timestamp }
                }
            }

            LinkUpTheme(themeMode = appSettings.themeMode, appSettings = appSettings) {
                BlockNoteWidgetConfigContent(
                    initialConfig = initialConfig,
                    availableNotes = notes,
                    onCancel = { finish() },
                    onApply = { mode, selectedIds, compactDensity ->
                        scope.launch {
                            BlockNoteWidgetPrefs.setWidgetConfig(
                                context = applicationContext,
                                appWidgetId = appWidgetId,
                                displayMode = mode,
                                selectedNoteIds = selectedIds,
                                compactDensity = compactDensity
                            )
                            BlockNoteWidgetUpdater.updateAllWidgetsSync(applicationContext)
                            val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                            setResult(RESULT_OK, resultValue)
                            finish()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun BlockNoteWidgetConfigContent(
    initialConfig: BlockNoteWidgetConfig,
    availableNotes: List<Note>,
    onCancel: () -> Unit,
    onApply: (BlockNoteWidgetDisplayMode, Set<Long>, Boolean) -> Unit
) {
    var selectedMode by remember { mutableStateOf(initialConfig.displayMode) }
    var compactDensity by remember { mutableStateOf(initialConfig.compactDensity) }
    val selectedIds = remember { mutableStateListOf<Long>().apply { addAll(initialConfig.selectedNoteIds) } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(min = 280.dp, max = 440.dp)
                .testTag("blocknote_widget_config_card"),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.EditNote,
                        contentDescription = null,
                        tint = Color(0xFF0D9488),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.blocknote_widget_config_title),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "Notes Display Mode",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BlockNoteWidgetDisplayMode.entries.forEach { mode ->
                        val label = when (mode) {
                            BlockNoteWidgetDisplayMode.RECENT -> "Recent"
                            BlockNoteWidgetDisplayMode.PINNED -> "Pinned"
                            BlockNoteWidgetDisplayMode.SELECTED -> "Selected"
                        }
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(label, fontSize = 12.sp) },
                            modifier = Modifier.testTag("blocknote_widget_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                if (selectedMode == BlockNoteWidgetDisplayMode.SELECTED) {
                    Text(
                        text = "Select notes to show (${selectedIds.size} selected)",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .testTag("blocknote_widget_note_picker"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(availableNotes, key = { it.id }) { note ->
                            val checked = note.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (checked) selectedIds.remove(note.id) else selectedIds.add(note.id)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { next ->
                                        if (next) {
                                            if (note.id !in selectedIds) selectedIds.add(note.id)
                                        } else {
                                            selectedIds.remove(note.id)
                                        }
                                    }
                                )
                                Text(
                                    text = note.title.ifBlank { "Untitled Note" },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.tasks_widget_compact_density),
                        fontSize = 13.5.sp
                    )
                    Switch(
                        checked = compactDensity,
                        onCheckedChange = { compactDensity = it },
                        modifier = Modifier.testTag("blocknote_widget_compact_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onApply(selectedMode, selectedIds.toSet(), compactDensity) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                        modifier = Modifier.testTag("blocknote_widget_save_button")
                    ) {
                        Text(stringResource(R.string.action_apply))
                    }
                }
            }
        }
    }
}
