package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.model.AppTab
import com.example.model.LiveSessionStatus
import com.example.ui.AssistantViewModel
import com.example.ui.components.ConsciousnessModeOverlay
import com.example.ui.screens.BrainChatScreen
import com.example.ui.screens.LiveVoiceScreen
import com.example.ui.screens.VoiceStudioScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.AuraLiveTheme
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val viewModel: AssistantViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            AuraLiveTheme(darkTheme = uiState.isDarkTheme) {
                AuraLiveRoot(
                    viewModel = viewModel,
                    uiState = uiState,
                )
            }
        }
    }
}

@Composable
private fun AuraLiveRoot(
    viewModel: AssistantViewModel,
    uiState: com.example.ui.AssistantUiState,
) {
    if (uiState.isConsciousnessFullscreen) {
        BackHandler { viewModel.exitConsciousnessMode() }
        val statusText = when (uiState.liveStatus) {
            LiveSessionStatus.IDLE -> "Tap the Neural Core to initialize"
            LiveSessionStatus.CONNECTING -> uiState.liveConnectionHint ?: "Linking Neural Core…"
            LiveSessionStatus.LISTENING -> "Neural Core Online — Speak Naturally"
            LiveSessionStatus.MUTED -> "Microphone Paused — Tap to Resume"
            LiveSessionStatus.ERROR -> uiState.liveErrorMessage ?: "Connection interrupted"
        }
        ConsciousnessModeOverlay(
            status = uiState.liveStatus,
            statusText = statusText,
            activeModelName = uiState.activeLiveModelName,
            personaTitle = uiState.selectedPersona.title,
            voiceName = uiState.selectedVoice.displayName,
            transcripts = uiState.transcripts,
            onOrbClick = {
                when (uiState.liveStatus) {
                    LiveSessionStatus.IDLE, LiveSessionStatus.ERROR -> viewModel.startLiveSession()
                    LiveSessionStatus.LISTENING, LiveSessionStatus.MUTED -> viewModel.toggleMuteLiveSession()
                    LiveSessionStatus.CONNECTING -> viewModel.stopLiveSession()
                }
            },
            onToggleMute = viewModel::toggleMuteLiveSession,
            onReconnect = viewModel::reconnectLiveSession,
            onStopLive = viewModel::stopLiveSession,
            onExit = viewModel::exitConsciousnessMode,
        )
        return
    }

    if (uiState.activeTab != AppTab.LIVE) {
        BackHandler {
            viewModel.selectTab(AppTab.LIVE)
        }
    }

    val workspaceCount = uiState.tasks.count { !it.isDone } + uiState.timers.count { it.isRunning }
    val isLiveActive = uiState.liveStatus == LiveSessionStatus.LISTENING

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                CyberTopHeader(
                    isLiveActive = isLiveActive,
                    isDarkTheme = uiState.isDarkTheme,
                    onToggleTheme = viewModel::toggleTheme,
                )
            },
            bottomBar = {
                if (!useRail) {
                    FloatingCyberDock(
                        activeTab = uiState.activeTab,
                        isLiveActive = isLiveActive,
                        workspaceCount = workspaceCount,
                        onSelectTab = viewModel::selectTab,
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = uiState.activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    TabIcon(
                                        tab = tab,
                                        selected = selected,
                                        isLiveActive = isLiveActive,
                                        workspaceCount = workspaceCount,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp),
                    ) {
                        when (uiState.activeTab) {
                            AppTab.LIVE -> LiveVoiceScreen(
                                uiState = uiState,
                                onStartLive = viewModel::startLiveSession,
                                onReconnectLive = viewModel::reconnectLiveSession,
                                onToggleMute = viewModel::toggleMuteLiveSession,
                                onStopLive = viewModel::stopLiveSession,
                                onSelectInterfaceMode = viewModel::selectInterfaceMode,
                                onDraftChange = viewModel::updateLiveDraft,
                                onSendLiveText = { viewModel.sendLiveTextOrImage(null) },
                                onSendLivePhoto = { uri -> viewModel.sendLiveTextOrImage(uri) },
                                onSendLiveCameraBitmap = viewModel::sendLiveBitmap,
                                onClearTranscripts = viewModel::clearTranscripts,
                                onOpenVoiceTab = { viewModel.selectTab(AppTab.VOICE) },
                                onOpenBrainTab = { viewModel.selectTab(AppTab.BRAIN) },
                            )

                            AppTab.BRAIN -> BrainChatScreen(
                                uiState = uiState,
                                onDraftChange = viewModel::updateBrainDraft,
                                onPickImage = viewModel::setBrainPendingImage,
                                onSendMessage = viewModel::sendBrainMessage,
                                onSpeakMessage = viewModel::speakBrainMessage,
                                onClearChat = viewModel::clearBrainChat,
                            )

                            AppTab.WORKSPACE -> WorkspaceScreen(
                                uiState = uiState,
                                onAddMemory = viewModel::addManualMemory,
                                onDeleteMemory = viewModel::deleteMemory,
                                onAddTask = viewModel::addManualTask,
                                onToggleTask = viewModel::toggleTaskDone,
                                onDeleteTask = viewModel::deleteTask,
                                onAddSkill = viewModel::addCustomSkill,
                                onToggleSkill = viewModel::toggleSkill,
                                onDeleteSkill = viewModel::deleteSkill,
                                onAddNote = viewModel::addManualNote,
                                onDeleteNote = viewModel::deleteNote,
                                onAddTimer = viewModel::addManualTimer,
                                onToggleTimer = viewModel::toggleTimer,
                                onRemoveTimer = viewModel::removeTimer,
                            )

                            AppTab.VOICE -> VoiceStudioScreen(
                                uiState = uiState,
                                onSelectVoice = viewModel::selectVoice,
                                onPreviewVoice = viewModel::previewGeminiVoice,
                                onSelectPersona = viewModel::selectPersona,
                                onToggleTheme = viewModel::toggleTheme,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CyberTopHeader(
    isLiveActive: Boolean,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
) {
    val brandBrush = Brush.horizontalGradient(
        colors = listOf(NeonCyan, NeonViolet, NeonMagenta),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(NeonCyan, NeonViolet, NeonMagenta),
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name).uppercase(),
                    style = MaterialTheme.typography.titleLarge.merge(
                        TextStyle(
                            brush = if (isDarkTheme) brandBrush else null,
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    ),
                    color = if (isDarkTheme) Color.Unspecified else MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (isLiveActive) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.primary
                            )
                    )
                    Text(
                        text = if (isLiveActive) "JARVIS LINK ACTIVE" else "AUTONOMOUS ANDROID AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp,
                    )
                }
            }
        }

        Surface(
            onClick = onToggleTheme,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        ) {
            Box(
                modifier = Modifier.size(38.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "Toggle theme",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun FloatingCyberDock(
    activeTab: AppTab,
    isLiveActive: Boolean,
    workspaceCount: Int,
    onSelectTab: (AppTab) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    )
                ),
            ),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val interactionSource = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                if (selected) {
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.20f),
                                        )
                                    )
                                } else {
                                    Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, Color.Transparent)
                                    )
                                }
                            )
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onSelectTab(tab) },
                            )
                            .padding(vertical = 8.dp)
                            .testTag("nav_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            TabIcon(
                                tab = tab,
                                selected = selected,
                                isLiveActive = isLiveActive,
                                workspaceCount = workspaceCount,
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(
    tab: AppTab,
    selected: Boolean,
    isLiveActive: Boolean,
    workspaceCount: Int,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val icon = when (tab) {
        AppTab.LIVE -> if (selected) Icons.Rounded.GraphicEq else Icons.Outlined.GraphicEq
        AppTab.BRAIN -> if (selected) Icons.Rounded.Psychology else Icons.Outlined.Psychology
        AppTab.WORKSPACE -> if (selected) Icons.Rounded.Hub else Icons.Outlined.Hub
        AppTab.VOICE -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
    }

    when {
        tab == AppTab.LIVE && isLiveActive -> {
            BadgedBox(
                badge = { Badge(containerColor = MaterialTheme.colorScheme.tertiary) }
            ) {
                Icon(imageVector = icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
        tab == AppTab.WORKSPACE && workspaceCount > 0 -> {
            BadgedBox(
                badge = {
                    Badge(containerColor = MaterialTheme.colorScheme.secondary, contentColor = Color.White) {
                        Text(workspaceCount.toString())
                    }
                }
            ) {
                Icon(imageVector = icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
        else -> Icon(imageVector = icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(22.dp))
    }
}
