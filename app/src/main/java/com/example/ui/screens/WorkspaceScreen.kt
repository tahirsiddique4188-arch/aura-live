package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.model.AssistantNote
import com.example.model.AssistantSkill
import com.example.model.AssistantTask
import com.example.model.AssistantTimer
import com.example.model.MemoryItem
import com.example.ui.AssistantUiState
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMint
import com.example.ui.theme.NeonViolet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class NeuralSection(val label: String) {
    MEMORY("Memory"),
    TASKS("Tasks"),
    SKILLS("Skills"),
    NOTES("Notes"),
    TIMERS("Timers"),
}

@Composable
fun WorkspaceScreen(
    uiState: AssistantUiState,
    onAddMemory: (String, String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onAddTask: (String, String) -> Unit,
    onToggleTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onAddSkill: (String, String) -> Unit,
    onToggleSkill: (String) -> Unit,
    onDeleteSkill: (String) -> Unit,
    onAddNote: (String, String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onAddTimer: (String, Int) -> Unit,
    onToggleTimer: (String) -> Unit,
    onRemoveTimer: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeSection by remember { mutableStateOf(NeuralSection.MEMORY) }
    var showAddDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Neural Hub",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "Long-term memory, custom skills & live tasks",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (activeSection == NeuralSection.TIMERS) {
                OutlinedButton(
                    onClick = { onAddTimer("Focus Session", 300) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("5m", style = MaterialTheme.typography.labelMedium)
                }
            } else {
                FilledTonalButton(
                    onClick = { showAddDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("add_neural_item_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Section Switcher Pills
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
        ) {
            items(NeuralSection.entries) { section ->
                val selected = activeSection == section
                val count = when (section) {
                    NeuralSection.MEMORY -> uiState.memories.size
                    NeuralSection.TASKS -> uiState.tasks.count { !it.isDone }
                    NeuralSection.SKILLS -> uiState.skills.count { it.isEnabled }
                    NeuralSection.NOTES -> uiState.notes.size
                    NeuralSection.TIMERS -> uiState.timers.count { it.isRunning }
                }
                Surface(
                    onClick = { activeSection = section },
                    shape = RoundedCornerShape(50),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    ),
                ) {
                    Text(
                        text = if (count > 0) "${section.label} ($count)" else section.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            when (activeSection) {
                NeuralSection.MEMORY -> {
                    item {
                        NeuralMemoryGraphCard(memoryCount = uiState.memories.size)
                    }
                    if (uiState.memories.isEmpty()) {
                        item {
                            EmptyNeuralCard(
                                title = "No memories stored yet",
                                subtitle = "Tell Aura in Live mode \"Remember my name is...\" or tap Add above. Aura uses these memories automatically in every conversation.",
                            )
                        }
                    } else {
                        items(uiState.memories, key = { it.id }) { mem ->
                            MemoryCard(item = mem, onDelete = { onDeleteMemory(mem.id) })
                        }
                    }
                }

                NeuralSection.TASKS -> {
                    if (uiState.tasks.isEmpty()) {
                        item {
                            EmptyNeuralCard(
                                title = "No tasks yet",
                                subtitle = "Say \"Add a task to upload video tomorrow\" in Live mode or add one manually.",
                            )
                        }
                    } else {
                        items(uiState.tasks, key = { it.id }) { task ->
                            TaskCard(
                                task = task,
                                onToggle = { onToggleTask(task.id) },
                                onDelete = { onDeleteTask(task.id) },
                            )
                        }
                    }
                }

                NeuralSection.SKILLS -> {
                    items(uiState.skills, key = { it.id }) { skill ->
                        SkillCard(
                            skill = skill,
                            onToggle = { onToggleSkill(skill.id) },
                            onDelete = { onDeleteSkill(skill.id) },
                        )
                    }
                }

                NeuralSection.NOTES -> {
                    if (uiState.notes.isEmpty()) {
                        item {
                            EmptyNeuralCard(
                                title = "No saved notes",
                                subtitle = "Ask Aura to write a script or save a note by voice, or tap Add above.",
                            )
                        }
                    } else {
                        items(uiState.notes, key = { it.id }) { note ->
                            NoteCard(note = note, onDelete = { onDeleteNote(note.id) })
                        }
                    }
                }

                NeuralSection.TIMERS -> {
                    if (uiState.timers.isEmpty()) {
                        item {
                            EmptyNeuralCard(
                                title = "No active timers",
                                subtitle = "Tap 5m above or say \"Start a 10 minute timer\" in Live mode.",
                            )
                        }
                    } else {
                        items(uiState.timers, key = { it.id }) { timer ->
                            TimerCard(
                                timer = timer,
                                onToggle = { onToggleTimer(timer.id) },
                                onRemove = { onRemoveTimer(timer.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddNeuralItemDialog(
            section = activeSection,
            onDismiss = { showAddDialog = false },
            onSave = { field1, field2 ->
                when (activeSection) {
                    NeuralSection.MEMORY -> onAddMemory(field1, field2)
                    NeuralSection.TASKS -> onAddTask(field1, field2)
                    NeuralSection.SKILLS -> onAddSkill(field1, field2)
                    NeuralSection.NOTES -> onAddNote(field1, field2)
                    NeuralSection.TIMERS -> Unit
                }
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun NeuralMemoryGraphCard(memoryCount: Int) {
    val infiniteTransition = rememberInfiniteTransition(label = "neural_mem_graph")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "mem_phase",
    )

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            Brush.horizontalGradient(listOf(NeonCyan.copy(alpha = 0.5f), NeonMagenta.copy(alpha = 0.5f))),
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val nodeCount = (memoryCount.coerceIn(5, 12))
                val pts = List(nodeCount) { i ->
                    val angle = (i.toFloat() / nodeCount) * (2f * PI).toFloat() + phase * 0.25f
                    val rx = size.width * (if (i % 2 == 0) 0.36f else 0.22f)
                    val ry = size.height * (if (i % 2 == 0) 0.36f else 0.24f)
                    Offset(center.x + cos(angle) * rx, center.y + sin(angle) * ry)
                }
                for (i in pts.indices) {
                    drawLine(
                        color = NeonCyan.copy(alpha = 0.35f),
                        start = center,
                        end = pts[i],
                        strokeWidth = 2f,
                    )
                    drawLine(
                        color = NeonViolet.copy(alpha = 0.30f),
                        start = pts[i],
                        end = pts[(i + 1) % pts.size],
                        strokeWidth = 1.5f,
                    )
                }
                pts.forEachIndexed { idx, p ->
                    drawCircle(
                        color = if (idx % 2 == 0) NeonCyan else NeonMagenta,
                        radius = 6f,
                        center = p,
                    )
                }
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color.White, NeonCyan, NeonViolet)),
                    radius = 14f,
                    center = center,
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp),
            ) {
                Text(
                    text = "NEURAL MEMORY NETWORK",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "$memoryCount synaptic memories active",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EmptyNeuralCard(title: String, subtitle: String) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MemoryCard(item: MemoryItem, onDelete: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = item.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = item.fact, style = MaterialTheme.typography.bodyMedium)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory")
            }
        }
    }
}

@Composable
private fun TaskCard(
    task: AssistantTask,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        onClick = onToggle,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            1.dp,
            if (task.isDone) NeonMint.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (task.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = "Toggle task",
                tint = if (task.isDone) NeonMint else MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None,
                )
                if (task.dueHint.isNotBlank()) {
                    Text(
                        text = task.dueHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete task")
            }
        }
    }
}

@Composable
private fun SkillCard(
    skill: AssistantSkill,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            1.dp,
            if (skill.isEnabled) MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = skill.name,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = skill.isEnabled, onCheckedChange = { onToggle() })
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete skill")
                }
            }
            Text(
                text = skill.instruction,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TimerCard(
    timer: AssistantTimer,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
) {
    val progress = if (timer.totalSeconds > 0) {
        timer.remainingSeconds.toFloat() / timer.totalSeconds.toFloat()
    } else {
        0f
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            1.dp,
            if (timer.isRunning) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(54.dp)) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(54.dp),
                    strokeWidth = 4.5.dp,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                )
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(text = timer.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = if (timer.remainingSeconds == 0) "Completed" else formatClock(timer.remainingSeconds),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (timer.remainingSeconds == 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                )
            }

            IconButton(onClick = onToggle, enabled = timer.remainingSeconds > 0) {
                Icon(
                    imageVector = if (timer.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (timer.isRunning) "Pause timer" else "Resume timer",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete timer")
            }
        }
    }
}

@Composable
private fun NoteCard(
    note: AssistantNote,
    onDelete: () -> Unit,
) {
    val timeText = remember(note.createdAtMillis) {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(note.createdAtMillis))
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(84.dp)
                    .background(Brush.verticalGradient(listOf(NeonCyan, NeonViolet, NeonMagenta)))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = note.title, style = MaterialTheme.typography.titleMedium)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = note.source,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note")
                    }
                }
                if (note.body.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = note.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = timeText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AddNeuralItemDialog(
    section: NeuralSection,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var field1 by remember { mutableStateOf("") }
    var field2 by remember { mutableStateOf("") }

    val (dialogTitle, label1, label2) = when (section) {
        NeuralSection.MEMORY -> Triple("Add Neural Memory", "Fact to remember", "Category (Personal, Work, Goal)")
        NeuralSection.TASKS -> Triple("Add Task", "Task title", "Due time (optional)")
        NeuralSection.SKILLS -> Triple("Add Custom Skill", "Skill name", "Instructions for Aura")
        NeuralSection.NOTES -> Triple("Add Note", "Title", "Details")
        NeuralSection.TIMERS -> Triple("", "", "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = field1,
                    onValueChange = { field1 = it },
                    label = { Text(label1) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = field2,
                    onValueChange = { field2 = it },
                    label = { Text(label2) },
                    minLines = if (section == NeuralSection.SKILLS || section == NeuralSection.NOTES) 3 else 1,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(field1, field2) },
                enabled = field1.isNotBlank(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

private fun formatClock(totalSeconds: Int): String {
    val hours = totalSeconds / 3600
    val mins = (totalSeconds % 3600) / 60
    val secs = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
    }
}
