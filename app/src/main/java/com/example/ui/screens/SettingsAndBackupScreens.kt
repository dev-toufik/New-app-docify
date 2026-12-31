package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.cloud.BackupProgress
import com.example.cloud.BackupSummaryStats
import com.example.cloud.CloudDocumentSummary
import com.example.cloud.GoogleSignInButton
import com.example.data.DocifySettings
import com.example.data.ScanRepository
import com.example.model.ExportFormat
import com.example.model.ExportResolution
import com.example.model.ScanDocument
import com.example.model.ScanFilter
import com.example.model.ThemePreference
import com.example.model.formatByteSize
import com.example.ui.theme.GlassCard
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Slider
import com.google.firebase.auth.FirebaseUser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: DocifySettings,
    currentUser: FirebaseUser?,
    deviceAuthAvailable: Boolean,
    onThemeChange: (ThemePreference) -> Unit,
    onAutoCaptureChange: (Boolean) -> Unit,
    onDefaultFilterChange: (ScanFilter) -> Unit,
    onAppLockChange: (Boolean) -> Unit,
    onOpenBackup: () -> Unit,
    onClearLocalData: () -> Unit,
    storageBreakdown: ScanRepository.StorageBreakdown = ScanRepository.StorageBreakdown(0, 0, 0, 0),
    onClearTempCache: () -> Unit = {},
    onDefaultScanQualityChange: (ExportResolution) -> Unit = {},
    onDefaultImageFormatChange: (ExportFormat) -> Unit = {},
    onDefaultPdfQualityChange: (Int) -> Unit = {},
    onSearchableOcrChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var confirmClearLocal by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_docify_logo),
                    contentDescription = "Docify logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(40.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Docify · Scan. Clean. Save.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Cloud Backup
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Account & Backup")
                GlassCard(
                    onClick = onOpenBackup,
                    shape = RoundedCornerShape(20.dp),
                    elevation = 6.dp,
                    modifier = Modifier.fillMaxWidth().testTag("open_cloud_backup_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (currentUser != null) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Optional Cloud Backup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (currentUser != null) currentUser.email ?: "Signed in with Google"
                                else "Stored locally — tap to configure",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }

        // Appearance
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Appearance")
                SettingsCard("Theme", Icons.Outlined.Palette) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { pref ->
                            FilterChip(
                                selected = settings.themePreference == pref,
                                onClick = { onThemeChange(pref) },
                                label = { Text(pref.label) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("theme_chip_${pref.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // Scanner Preferences
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Scanner")
                SettingsCard("Scan Defaults", Icons.Outlined.Tune) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Auto-capture when stable", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Snap automatically once page edges are steady",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = settings.autoCaptureEnabled, onCheckedChange = onAutoCaptureChange)
                    }
                    HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Default Filter", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScanFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = settings.defaultFilter == filter,
                                onClick = { onDefaultFilterChange(filter) },
                                label = { Text(filter.displayLabel) },
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Privacy & Security
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Privacy & Data")
                SettingsCard("Security", Icons.Outlined.Security) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("App Lock", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (deviceAuthAvailable) "Use biometrics or device PIN to open Docify"
                                else "Set a screen lock in Android Settings to enable",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.appLockEnabled,
                            enabled = deviceAuthAvailable || settings.appLockEnabled,
                            onCheckedChange = onAppLockChange,
                            modifier = Modifier.testTag("app_lock_switch")
                        )
                    }
                    HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(
                            "No ads · No mandatory login · ID cards stay local",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Default Scan Quality", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportResolution.entries.forEach { res ->
                            FilterChip(
                                selected = settings.defaultScanQuality == res,
                                onClick = { onDefaultScanQualityChange(res) },
                                label = { Text(res.label) },
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                    Text("Default Image Export Format", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ExportFormat.JPG, ExportFormat.PNG, ExportFormat.WEBP).forEach { fmt ->
                            FilterChip(
                                selected = settings.defaultImageFormat == fmt,
                                onClick = { onDefaultImageFormatChange(fmt) },
                                label = { Text(fmt.name) },
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                    Text("Default PDF Quality: ${settings.defaultPdfQuality}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = settings.defaultPdfQuality.toFloat(),
                        onValueChange = { onDefaultPdfQualityChange(it.toInt()) },
                        valueRange = 40f..95f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Searchable OCR layer in PDF", style = MaterialTheme.typography.titleSmall)
                            Text("Embed invisible text so exported PDFs can be searched", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.searchableOcrPdf, onCheckedChange = onSearchableOcrChange)
                    }
                }
            }
        }

        // Storage Manager
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Storage Manager")
                SettingsCard("Local Usage (${formatByteSize(storageBreakdown.totalBytes)})", Icons.Outlined.Storage) {
                    Text("Scans: ${formatByteSize(storageBreakdown.scansBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("Signatures: ${formatByteSize(storageBreakdown.signaturesBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("Exports & Temp Cache: ${formatByteSize(storageBreakdown.exportsBytes + storageBreakdown.tempCacheBytes)}", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = onClearTempCache,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Temporary Files & Cache")
                    }
                }
            }
        }

        // About & Legal
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("About Docify")
                SettingsCard("Docify v1.0 · Free Edition", Icons.Outlined.Info) {
                    Text(
                        "100% free document scanner and PDF toolkit. No subscriptions, paywalls, or ads.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showPrivacyDialog = true }) { Text("Privacy Policy") }
                        TextButton(onClick = { showLicensesDialog = true }) { Text("Licenses") }
                        TextButton(onClick = { showAboutDialog = true }) { Text("About") }
                    }
                }
            }
        }

        // Clear Local Data
        item {
            OutlinedButton(
                onClick = { confirmClearLocal = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("clear_local_data_button")
            ) {
                Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Clear All Local Documents", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmClearLocal) {
        AlertDialog(
            onDismissRequest = { confirmClearLocal = false },
            title = { Text("Clear Local Data?") },
            text = { Text("This deletes every scanned document, page, and folder stored on this phone. Cloud backups remain untouched.") },
            confirmButton = {
                TextButton(onClick = {
                    onClearLocalData()
                    confirmClearLocal = false
                }) { Text("Delete All", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClearLocal = false }) { Text("Cancel") } }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy") },
            text = {
                Text(
                    "All scans, OCR recognition, image edits, signatures, watermarks, audio edits, and PDF exports run strictly on your device. " +
                        "Documents never leave your phone unless you explicitly share them or opt into Google Sign-In cloud backup. " +
                        "Sensitive ID cards are excluded from automatic backup.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open-Source Licenses") },
            text = {
                Text(
                    "Docify uses:\n• Android Jetpack Compose & Material 3 (Apache 2.0)\n• CameraX & Room (Apache 2.0)\n" +
                        "• Coil Image Loader (Apache 2.0)\n• Google ML Kit Text Recognition (On-Device)\n" +
                        "• Firebase Auth & Firestore (Optional Backup)\n• Jetpack Credential Manager & Biometric",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = { TextButton(onClick = { showLicensesDialog = false }) { Text("Close") } }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("About Docify") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.size(120.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_docify_logo_full),
                            contentDescription = "Docify logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(8.dp)
                        )
                    }
                    Text(
                        "Docify — Scan. Clean. Save.\nVersion 1.0 (Free Edition)\n\n" +
                            "A fast, private, completely free Android document scanner and PDF toolkit built with Kotlin & Jetpack Compose.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    GlassCard(
        shape = RoundedCornerShape(20.dp),
        elevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudBackupScreen(
    currentUser: FirebaseUser?,
    isSigningIn: Boolean,
    authError: String?,
    settings: DocifySettings,
    localDocuments: List<ScanDocument>,
    cloudDocuments: List<CloudDocumentSummary>,
    backupProgress: BackupProgress,
    stats: BackupSummaryStats,
    isCloudLoading: Boolean,
    onSignedIn: () -> Unit,
    onSignOut: () -> Unit,
    onConsentChange: (Boolean) -> Unit,
    onAutoBackupChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onBackupSelected: (Set<Long>) -> Unit,
    onRetryFailed: () -> Unit,
    onRestoreSelected: (List<String>) -> Unit,
    onClearCloud: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val selectedLocalIds = remember(localDocuments.size) {
        mutableStateListOf<Long>().apply {
            addAll(localDocuments.filter { !it.isSensitive }.map { it.id })
        }
    }
    var confirmClearCloud by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Color.Transparent
                    ),
                    title = { Text("Cloud Backup", fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("backup_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (currentUser != null) {
                            IconButton(onClick = onRefresh) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh cloud list")
                            }
                        }
                    }
                )
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        },
        modifier = modifier
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (currentUser == null) {
                item {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        elevation = 7.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Optional Google Sign-In", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Docify works completely offline without signing in. Sign in with Google only if you want private cloud backup to your account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Compressed page backups are stored in your private Firestore database. Sensitive ID cards are never uploaded automatically.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!authError.isNullOrBlank()) {
                                Text(authError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                            GoogleSignInButton(isLoading = isSigningIn) { res ->
                                if (res.isSuccess) onSignedIn()
                            }
                        }
                    }
                }
            } else {
                item {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        elevation = 7.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(currentUser.displayName ?: "Google Account", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(currentUser.email ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = onSignOut) { Text("Sign Out") }
                            }
                            val lastStr = (stats.lastBackupAtMillis ?: settings.lastBackupAt)?.let {
                                SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()).format(Date(it))
                            } ?: "Never"
                            Text(
                                "Cloud: ${stats.totalDocuments} doc(s) · ${formatByteSize(stats.totalBytes)} · Last: $lastStr",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Checkbox(checked = settings.backupConsentGiven, onCheckedChange = onConsentChange)
                                Text("I consent to uploading selected scans to my private cloud backup", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Auto-backup new scans (excludes IDs)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = settings.autoBackupEnabled,
                                    enabled = settings.backupConsentGiven,
                                    onCheckedChange = onAutoBackupChange
                                )
                            }
                        }
                    }
                }

                if (backupProgress.isActive || backupProgress.lastMessage != null || backupProgress.failedTitles.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (backupProgress.isActive) {
                                    Text(backupProgress.currentStep, style = MaterialTheme.typography.titleSmall)
                                    LinearProgressIndicator(
                                        progress = {
                                            if (backupProgress.totalCount > 0) backupProgress.completedCount.toFloat() / backupProgress.totalCount
                                            else 0f
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Text(backupProgress.lastMessage.orEmpty(), style = MaterialTheme.typography.bodySmall)
                                }
                                if (backupProgress.failedTitles.isNotEmpty()) {
                                    TextButton(onClick = onRetryFailed) {
                                        Text("Retry ${backupProgress.failedTitles.size} failed item(s)")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SectionLabel("Select Local Documents")
                }
                items(localDocuments, key = { it.id }) { doc ->
                    val checked = doc.id in selectedLocalIds
                    GlassCard(
                        shape = RoundedCornerShape(16.dp),
                        elevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { if (it) selectedLocalIds.add(doc.id) else selectedLocalIds.remove(doc.id) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${doc.pageCount}p · ${if (doc.isSensitive) "Sensitive ID (opt-in)" else if (doc.isBackedUp) "Backed up" else "Local only"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (doc.isSensitive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = { onBackupSelected(selectedLocalIds.toSet()) },
                        enabled = settings.backupConsentGiven && !backupProgress.isActive && selectedLocalIds.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("backup_now_button")
                    ) {
                        Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Back Up Selected (${selectedLocalIds.size})")
                    }
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("Saved in Cloud (${cloudDocuments.size})")
                        if (isCloudLoading) Text("Loading...", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (cloudDocuments.isNotEmpty()) {
                    items(cloudDocuments, key = { it.cloudDocId }) { cDoc ->
                        GlassCard(
                            shape = RoundedCornerShape(16.dp),
                            elevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cDoc.title, style = MaterialTheme.typography.titleSmall)
                                    Text("${cDoc.pageCount}p · ${formatByteSize(cDoc.byteSize)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { onRestoreSelected(listOf(cDoc.cloudDocId)) }) {
                                    Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Restore")
                                }
                            }
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = { confirmClearCloud = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Clear Cloud Backup", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (confirmClearCloud) {
        AlertDialog(
            onDismissRequest = { confirmClearCloud = false },
            title = { Text("Clear Cloud Backup?") },
            text = { Text("Delete all backed-up documents and folders from your cloud account? Your local copies remain safe on this phone.") },
            confirmButton = {
                TextButton(onClick = {
                    onClearCloud()
                    confirmClearCloud = false
                }) { Text("Clear Cloud", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClearCloud = false }) { Text("Cancel") } }
        )
    }
}
