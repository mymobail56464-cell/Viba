package com.example.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.appwrite.FounderSpec
import com.example.data.model.AppLanguage
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.localization.BivaLocalization
import com.example.ui.components.ProfileDisplayNameRow
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BivaCyan
import com.example.ui.theme.BivaViolet
import com.example.viewmodel.BivaMainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: BivaMainViewModel,
    language: AppLanguage,
    themeMode: ThemeMode,
    lowDataMode: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = BivaLocalization.forLanguage(language)

    val myProfileState by viewModel.myProfile.collectAsStateWithLifecycle()
    val myProfile = (myProfileState as? UiState.Success)?.data
    val privateInfo by viewModel.myPrivateInfo.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsers.collectAsStateWithLifecycle()
    val networkHealth by viewModel.networkHealth.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()

    var showLinkPhoneDialog by remember { mutableStateOf(false) }
    var showBlockedDialog by remember { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showAdminDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }

    var hasNotifPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (!granted) {
            viewModel.emitMessage("Enable notification permission in Android settings for call alerts.")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Account Overview Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatar(
                            displayName = myProfile?.displayName ?: "Biva User",
                            avatarUrl = myProfile?.avatarUrl.orEmpty(),
                            size = 54.dp,
                            showFounderRing = myProfile?.founder == true
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            if (myProfile != null) {
                                ProfileDisplayNameRow(profile = myProfile)
                            } else {
                                Text("Loading account...", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "@${myProfile?.bivaId.orEmpty()} • UID: ${viewModel.currentUserId.take(10)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Email: ${privateInfo?.email?.ifBlank { "Not linked" } ?: "Not linked"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 2. Language & Appearance
            item {
                SettingsSectionCard(title = "${strings.languageLabel} & ${strings.themeLabel}") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = BivaViolet)
                        Spacer(Modifier.width(10.dp))
                        Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = lang == language,
                                onClick = { viewModel.setLanguage(lang) },
                                label = { Text(lang.nativeName) }
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Palette, contentDescription = null, tint = BivaViolet)
                        Spacer(Modifier.width(10.dp))
                        Text(strings.themeLabel, style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = mode == themeMode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = {
                                    Text(
                                        when (mode) {
                                            ThemeMode.SYSTEM -> "System"
                                            ThemeMode.LIGHT -> "Light"
                                            ThemeMode.DARK -> "Dark"
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // 3. Linked Phone Numbers & Gmail Recovery
            item {
                val phones = privateInfo?.linkedPhones.orEmpty()
                val primaryPhone = privateInfo?.primaryPhone.orEmpty()
                SettingsSectionCard(title = strings.linkedPhonesLabel) {
                    Text(
                        text = "Link multiple international numbers (e.g., Bangladesh +880 & Saudi Arabia +966) to this single Biva Connect account and switch anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))

                    if (phones.isEmpty()) {
                        Text(
                            text = "No verified phone numbers linked yet.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        phones.forEach { phone ->
                            val isActive = phone == primaryPhone
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.PhoneAndroid, contentDescription = null, tint = BivaViolet)
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(phone, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = if (isActive) "Active primary number" else "OTP-verified linked number",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActive) BivaCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!isActive) {
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    viewModel.authRepository.switchActivePrimaryPhone(phone)
                                                        .onSuccess { viewModel.emitMessage("Switched active number to $phone") }
                                                        .onFailure { viewModel.emitMessage(it.localizedMessage ?: "Failed") }
                                                }
                                            }
                                        ) { Text("Set Active") }
                                    }
                                    if (phones.size > 1) {
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    viewModel.authRepository.removeLinkedPhone(phone)
                                                        .onSuccess { viewModel.emitMessage("Removed $phone") }
                                                        .onFailure { viewModel.emitMessage(it.localizedMessage ?: "Failed") }
                                                }
                                            }
                                        ) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { showLinkPhoneDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_new_phone_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Link New Phone Number (OTP)")
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Email, contentDescription = null, tint = BivaViolet)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.linkedGmailLabel, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = privateInfo?.email?.ifBlank { "No Gmail linked — link to prevent duplicate accounts" }
                                    ?: "No Gmail linked",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (privateInfo?.email.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                viewModel.authRepository.launchGoogleOAuth2(context)
                                    .onFailure { viewModel.emitMessage(it.localizedMessage ?: "Failed to launch Google OAuth2") }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Link Verified Gmail")
                        }
                    }
                }
            }

            // 4. Low Data, Privacy & Notifications
            item {
                SettingsSectionCard(title = "${strings.lowDataMode} & ${strings.privacyLabel}") {
                    SettingsSwitchRow(
                        icon = Icons.Filled.DataSaverOn,
                        title = strings.lowDataMode,
                        subtitle = "${strings.lowDataModeDesc} (Current network: ${networkHealth.recommendedQuality.wireValue.uppercase()})",
                        checked = lowDataMode,
                        onCheckedChange = { viewModel.setLowDataMode(it) },
                        testTag = "low_data_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.PrivacyTip,
                        title = "Read Receipts",
                        subtitle = "Show blue checkmarks when you read chat messages",
                        checked = privateInfo?.readReceiptsEnabled ?: true,
                        onCheckedChange = { viewModel.setReadReceipts(it) },
                        testTag = "read_receipts_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.Notifications,
                        title = strings.notificationsLabel,
                        subtitle = "Receive call, message, and social alerts",
                        checked = privateInfo?.pushEnabled ?: true,
                        onCheckedChange = { viewModel.setPushEnabled(it) },
                        testTag = "push_switch"
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Grant Android Notification Permission")
                        }
                    }
                }
            }

            // 5. Security, Blocked Users, Recovery, Admin
            item {
                SettingsSectionCard(title = strings.securityLabel) {
                    SettingsActionRow(
                        icon = Icons.Filled.Block,
                        title = strings.blockedUsersLabel,
                        subtitle = "${blockedUsers.size} blocked account(s)",
                        onClick = { showBlockedDialog = true }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.LockReset,
                        title = strings.recoverAccount,
                        subtitle = "Recover via linked Gmail or verified phone number",
                        onClick = { showRecoveryDialog = true }
                    )
                    if (isAdmin) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                        SettingsActionRow(
                            icon = Icons.Filled.AdminPanelSettings,
                            title = "Admin Moderation Panel",
                            subtitle = "Review abuse reports from Appwrite",
                            onClick = { showAdminDialog = true }
                        )
                    }
                }
            }

            // 6. Developer & About + Logout / Delete Account
            item {
                SettingsSectionCard(title = strings.aboutLabel) {
                    SettingsActionRow(
                        icon = Icons.Filled.Security,
                        title = strings.contactDeveloperLabel,
                        subtitle = "${FounderSpec.FOUNDER_NAME} (@${FounderSpec.FOUNDER_HANDLE}) • ${FounderSpec.FOUNDER_EMAIL}",
                        onClick = {
                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:${FounderSpec.FOUNDER_EMAIL}")
                                putExtra(Intent.EXTRA_SUBJECT, "Biva Connect Feedback")
                            }
                            runCatching { context.startActivity(intent) }
                                .onFailure { viewModel.emitMessage("Email: ${FounderSpec.FOUNDER_EMAIL}") }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Info,
                        title = strings.aboutLabel,
                        subtitle = "${FounderSpec.FOUNDER_ATTRIBUTION} • Zero-Ads & Encrypted Calling",
                        onClick = { showAboutDialog = true }
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            viewModel.authRepository.signOut(scope)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("logout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.logoutLabel)
                    }

                    Button(
                        onClick = { showDeleteDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_account_button")
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.deleteAccountLabel)
                    }
                }
            }
        }
    }

    if (showLinkPhoneDialog) {
        LinkPhoneOtpDialog(viewModel = viewModel, onDismiss = { showLinkPhoneDialog = false })
    }
    if (showBlockedDialog) {
        BlockedUsersDialog(
            blockedUsers = blockedUsers,
            onUnblock = { viewModel.unblockUser(it) },
            onDismiss = { showBlockedDialog = false }
        )
    }
    if (showAdminDialog) {
        AdminModerationDialog(viewModel = viewModel, onDismiss = { showAdminDialog = false })
    }
    if (showRecoveryDialog) {
        AlertDialog(
            onDismissRequest = { showRecoveryDialog = false },
            title = { Text(strings.recoverAccount) },
            text = {
                Text(
                    "Your Biva Connect profile, Biva ID (@${myProfile?.bivaId.orEmpty()}), followers, and chat history stay unified across all linked methods:\n\n" +
                        "• Verified Gmail: ${privateInfo?.email?.ifBlank { "Not linked yet" } ?: "Not linked yet"}\n" +
                        "• Linked Phones: ${privateInfo?.linkedPhones?.joinToString(", ").orEmpty().ifBlank { "None" }}\n\n" +
                        "Always link both your Gmail and international phone numbers here so you can recover your account from any country.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showRecoveryDialog = false }) { Text("Done") }
            }
        )
    }
    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("Biva Connect") },
            text = {
                Text(
                    "Biva Connect (v1.0)\n" +
                        "${FounderSpec.FOUNDER_ATTRIBUTION} (@${FounderSpec.FOUNDER_HANDLE})\n\n" +
                        "Built with end-to-end WebRTC voice & video calling, intelligent Low Data Mode, verified international phone & Gmail account linking, and zero intrusive ads.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Close") }
            }
        )
    }
    if (showDeleteDialog) {
        DeleteAccountConfirmDialog(
            isDeleting = isDeleting,
            onConfirmDelete = {
                isDeleting = true
                scope.launch {
                    viewModel.authRepository.deleteAccount()
                        .onSuccess {
                            isDeleting = false
                            showDeleteDialog = false
                        }
                        .onFailure { err ->
                            isDeleting = false
                            showDeleteDialog = false
                            viewModel.emitMessage(
                                err.localizedMessage ?: "Recent login required before deleting account. Re-authenticate and retry."
                            )
                        }
                }
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = BivaViolet)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = BivaViolet)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
