package com.example.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AbuseReport
import com.example.data.model.BlockedUser
import com.example.localization.InternationalSupport
import com.example.viewmodel.BivaMainViewModel
import kotlinx.coroutines.launch

@Composable
fun LinkPhoneOtpDialog(
    viewModel: BivaMainViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedCountry by remember { mutableStateOf(InternationalSupport.countries.first()) }
    var countryDropdownOpen by remember { mutableStateOf(false) }
    var rawPhone by remember { mutableStateOf("") }
    var otpSent by remember { mutableStateOf(false) }
    var targetE164 by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link Verified Phone Number") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Verify an international number (such as Bangladesh +880 or Saudi Arabia +966) via SMS OTP to attach it to this same Biva Connect account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { countryDropdownOpen = true },
                        enabled = !otpSent,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${selectedCountry.flag} ${selectedCountry.name} (${selectedCountry.dialCode})",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Start
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Select country")
                    }
                    DropdownMenu(
                        expanded = countryDropdownOpen,
                        onDismissRequest = { countryDropdownOpen = false }
                    ) {
                        InternationalSupport.countries.forEach { country ->
                            DropdownMenuItem(
                                text = { Text("${country.flag} ${country.name} (${country.dialCode})") },
                                onClick = {
                                    selectedCountry = country
                                    countryDropdownOpen = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = rawPhone,
                    onValueChange = { rawPhone = it },
                    enabled = !otpSent,
                    label = { Text("Phone (${selectedCountry.dialCode})") },
                    leadingIcon = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("link_phone_input")
                )

                if (otpSent) {
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { if (it.length <= 6) otpCode = it.filter(Char::isDigit) },
                        label = { Text("6-digit OTP sent to $targetE164") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_phone_otp_input")
                    )
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isLoading,
                onClick = {
                    errorMsg = null
                    if (!otpSent) {
                        val e164 = InternationalSupport.normalizeToE164(selectedCountry, rawPhone)
                        if (e164 == null) {
                            errorMsg = "Enter a valid ${selectedCountry.name} number."
                        } else {
                            targetE164 = e164
                            isLoading = true
                            scope.launch {
                                viewModel.authRepository.sendPhoneOtp(e164, linkToCurrentAccount = true)
                                    .onSuccess {
                                        isLoading = false
                                        otpSent = true
                                    }
                                    .onFailure { err ->
                                        isLoading = false
                                        errorMsg = err.localizedMessage ?: "Failed to send SMS OTP"
                                    }
                            }
                        }
                    } else {
                        if (otpCode.length < 6) {
                            errorMsg = "Enter the 6-digit OTP code."
                            return@Button
                        }
                        isLoading = true
                        scope.launch {
                            viewModel.authRepository.verifyPhoneOtp(
                                e164Phone = targetE164,
                                otpCode = otpCode,
                                linkToCurrentAccount = true
                            ).onSuccess {
                                isLoading = false
                                viewModel.emitMessage("Linked $targetE164 to your account")
                                onDismiss()
                            }.onFailure { err ->
                                isLoading = false
                                errorMsg = err.localizedMessage ?: "Failed to link phone number"
                            }
                        }
                    }
                }
            ) {
                if (isLoading) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (!otpSent) "Send OTP" else "Verify & Link")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun BlockedUsersDialog(
    blockedUsers: List<BlockedUser>,
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Blocked Users (${blockedUsers.size})") },
        text = {
            if (blockedUsers.isEmpty()) {
                Text(
                    "No blocked users. You can block accounts from any profile or chat menu.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(blockedUsers, key = { it.blockedUid }) { item ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName.ifBlank { "Biva User" },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "@${item.bivaId}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { onUnblock(item.blockedUid) }) {
                                    Text("Unblock")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun AdminModerationDialog(
    viewModel: BivaMainViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var reports by remember { mutableStateOf<List<AbuseReport>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.profileRepository.fetchAllReportsForAdmin()
            .onSuccess {
                reports = it
                loading = false
            }
            .onFailure {
                errorMsg = it.localizedMessage ?: "Failed to load reports"
                loading = false
            }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Admin Moderation Queue") },
        text = {
            when {
                loading -> CircularProgressIndicator()
                errorMsg != null -> Text(errorMsg!!, color = MaterialTheme.colorScheme.error)
                reports.isEmpty() -> Text("No moderation reports currently queued.")
                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(reports, key = { it.id }) { report ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${report.reason} • ${report.status.uppercase()}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Target: ${report.targetUserId.take(16)} | Details: ${report.details.ifBlank { "No details" }}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                viewModel.profileRepository.updateReportStatus(report.id, "reviewed")
                                                reports = reports.map {
                                                    if (it.id == report.id) it.copy(status = "reviewed") else it
                                                }
                                            }
                                        }
                                    ) { Text("Mark Reviewed") }
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                viewModel.profileRepository.updateReportStatus(report.id, "actioned")
                                                reports = reports.map {
                                                    if (it.id == report.id) it.copy(status = "actioned") else it
                                                }
                                            }
                                        }
                                    ) { Text("Actioned") }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun DeleteAccountConfirmDialog(
    isDeleting: Boolean,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        title = { Text("Delete Biva Connect Account?") },
        text = {
            Text(
                "This permanently deletes your Biva Connect profile and private security settings from Appwrite. This action cannot be undone.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                enabled = !isDeleting,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                onClick = onConfirmDelete
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Delete Forever")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isDeleting, onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
