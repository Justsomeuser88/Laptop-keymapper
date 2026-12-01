package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.GameGenre
import com.example.data.model.KeymapProfile
import com.example.ui.components.GenrePill
import com.example.ui.components.HardwarePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusLedChip
import com.example.ui.theme.GraphiteBorder
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.GraphiteVoid
import com.example.ui.theme.GraphiteWell
import com.example.ui.theme.HardwareCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OnPrecisionAmber
import com.example.ui.theme.PrecisionAmber
import com.example.ui.theme.PrecisionAmberContainer
import com.example.ui.theme.ScopeCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.KeymapperUiState

@Composable
fun ProfilesScreen(
    state: KeymapperUiState,
    onActivateProfile: (Long) -> Unit,
    onEditProfileLayout: (Long) -> Unit,
    onCreateProfile: (String, GameGenre, String) -> Unit,
    onCloneProfile: (Long) -> Unit,
    onDeleteProfile: (Long) -> Unit,
    onExportActiveProfile: () -> Unit,
    onImportProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedGenreFilter by remember { mutableStateOf<GameGenre?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val filteredProfiles = remember(state.profiles, selectedGenreFilter) {
        if (selectedGenreFilter == null) state.profiles
        else state.profiles.filter { it.genre == selectedGenreFilter }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(GraphiteVoid),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            HardwarePanel {
                SectionHeader(
                    title = "Local Game Profile Vault",
                    subtitle = "Stored privately on your phone in Room SQLite • Zero-permission JSON backup",
                    trailing = {
                        StatusLedChip(label = "${state.profiles.size} LOCAL", active = true, activeColor = PrecisionAmber)
                    }
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier
                            .weight(1.1f)
                            .height(48.dp)
                            .testTag("create_profile_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrecisionAmber,
                            contentColor = OnPrecisionAmber
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Profile", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onExportActiveProfile,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("export_json_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder)
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = "Export active profile as JSON", tint = ScopeCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export", color = ScopeCyan)
                    }
                    OutlinedButton(
                        onClick = onImportProfile,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("import_json_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Import profile JSON", tint = SignalEmerald, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import", color = SignalEmerald)
                    }
                }
            }
        }

        // Genre Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedGenreFilter == null,
                        onClick = { selectedGenreFilter = null },
                        label = { Text("All Genres") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrecisionAmberContainer,
                            selectedLabelColor = PrecisionAmber
                        ),
                        modifier = Modifier.testTag("filter_genre_all")
                    )
                }
                items(GameGenre.entries) { genre ->
                    FilterChip(
                        selected = selectedGenreFilter == genre,
                        onClick = { selectedGenreFilter = genre },
                        label = { Text(genre.shortTag) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrecisionAmberContainer,
                            selectedLabelColor = PrecisionAmber
                        ),
                        modifier = Modifier.testTag("filter_genre_${genre.name.lowercase()}")
                    )
                }
            }
        }

        if (filteredProfiles.isEmpty()) {
            item {
                HardwarePanel {
                    Text(
                        text = "No profiles in this genre yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tap 'New Profile' to create a pre-tuned layout for any game.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(filteredProfiles, key = { it.id }) { profile ->
                ProfileVaultCard(
                    profile = profile,
                    keyCount = state.bindingCounts[profile.id] ?: 0,
                    isActive = profile.id == state.activeProfile?.id,
                    onActivate = { onActivateProfile(profile.id) },
                    onEditLayout = { onEditProfileLayout(profile.id) },
                    onClone = { onCloneProfile(profile.id) },
                    onDelete = { onDeleteProfile(profile.id) }
                )
            }
        }
    }

    if (showCreateDialog) {
        CreateProfileDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, genre, pkg ->
                onCreateProfile(name, genre, pkg)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun ProfileVaultCard(
    profile: KeymapProfile,
    keyCount: Int,
    isActive: Boolean,
    onActivate: () -> Unit,
    onEditLayout: () -> Unit,
    onClone: () -> Unit,
    onDelete: () -> Unit
) {
    HardwarePanel(
        borderColor = if (isActive) PrecisionAmber else GraphiteBorder,
        containerColor = if (isActive) GraphiteElevated else GraphiteSurface
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                GenrePill(profile.genre)
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            if (isActive) {
                StatusLedChip(label = "ACTIVE", active = true, activeColor = SignalEmerald)
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(GraphiteWell)
                .border(1.dp, GraphiteBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$keyCount MAPPED KEYS",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = PrecisionAmber
            )
            Text(
                text = "OPACITY ${(profile.hudOpacity * 100).toInt()}% • ${if (profile.showKeyLabels) "VISIBLE" else "GHOST"}",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        if (profile.targetPackageName.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Auto-Switch App: ${profile.targetPackageName}",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = ScopeCyan
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isActive) {
                Button(
                    onClick = onActivate,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("activate_profile_${profile.id}"),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionAmber,
                        contentColor = OnPrecisionAmber
                    )
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Activate", fontWeight = FontWeight.Bold)
                }
            }
            OutlinedButton(
                onClick = onEditLayout,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("edit_profile_layout_${profile.id}"),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, ScopeCyan.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = ScopeCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Edit Keys", color = ScopeCyan)
            }
            IconButton(
                onClick = onClone,
                modifier = Modifier.testTag("clone_profile_${profile.id}")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Clone profile", tint = TextSecondary)
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_profile_${profile.id}")
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Delete profile", tint = HardwareCrimson)
            }
        }
    }
}

@Composable
private fun CreateProfileDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, GameGenre, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf(GameGenre.FPS) }
    var pkg by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = {
            Text(
                text = "Create Game Profile",
                style = MaterialTheme.typography.headlineSmall,
                color = PrecisionAmber
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name (e.g. Call of Duty Mobile)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Genre Starter Template", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(GameGenre.entries) { g ->
                        FilterChip(
                            selected = genre == g,
                            onClick = { genre = g },
                            label = { Text(g.shortTag) }
                        )
                    }
                }
                OutlinedTextField(
                    value = pkg,
                    onValueChange = { pkg = it },
                    label = { Text("Target Package (optional auto-switch)") },
                    placeholder = { Text("com.tencent.ig") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, genre, pkg) },
                colors = ButtonDefaults.buttonColors(containerColor = PrecisionAmber, contentColor = OnPrecisionAmber)
            ) {
                Text("Create", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}
