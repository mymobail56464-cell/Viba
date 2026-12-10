package com.example.ui.auth

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.appwrite.AuthRepository
import com.example.data.model.AppLanguage
import com.example.localization.BivaLocalization
import com.example.localization.InternationalSupport
import com.example.ui.components.BivaMarkIcon
import com.example.ui.theme.BivaDeepBlue
import com.example.ui.theme.BivaViolet
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    authRepository: AuthRepository,
    language: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = BivaLocalization.forLanguage(language)

    var selectedTab by remember { mutableIntStateOf(0) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var isEmailLoading by remember { mutableStateOf(false) }
    var isPhoneLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    // Email Password / OTP state
    var useEmailOtp by remember { mutableStateOf(false) }
    var isCreateAccount by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var emailOtpSent by remember { mutableStateOf(false) }
    var emailOtpCode by remember { mutableStateOf("") }

    // Phone OTP state
    var selectedCountry by remember { mutableStateOf(InternationalSupport.countries.first()) }
    var countryDropdownOpen by remember { mutableStateOf(false) }
    var rawPhoneInput by remember { mutableStateOf("") }
    var phoneOtpSent by remember { mutableStateOf(false) }
    var otpCode by remember { mutableStateOf("") }
    var verifiedE164 by remember { mutableStateOf("") }

    var showRecoveryDialog by remember { mutableStateOf(false) }

    LaunchedEffect(authRepository) {
        authRepository.oauthErrors.collect { msg ->
            isGoogleLoading = false
            errorMessage = msg
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            val selected = lang == language
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onLanguageSelected(lang) }
                            ) {
                                Text(
                                    text = lang.nativeName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Card(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_auth_hero),
                        contentDescription = "Biva Connect hero art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.20f),
                                        BivaDeepBlue.copy(alpha = 0.88f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(20.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BivaMarkIcon(size = 42.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = strings.appName,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = strings.createdByFounder,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = strings.tagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0; errorMessage = null; infoMessage = null },
                            text = { Text("Email") }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1; errorMessage = null; infoMessage = null },
                            text = { Text("Google") }
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2; errorMessage = null; infoMessage = null },
                            text = { Text("Phone OTP") }
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    when (selectedTab) {
                        0 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !useEmailOtp,
                                    onClick = { useEmailOtp = false; errorMessage = null; infoMessage = null },
                                    label = { Text("Password") }
                                )
                                FilterChip(
                                    selected = useEmailOtp,
                                    onClick = { useEmailOtp = true; errorMessage = null; infoMessage = null },
                                    label = { Text("Email OTP") }
                                )
                            }
                            Spacer(Modifier.height(12.dp))

                            if (!useEmailOtp) {
                                if (isCreateAccount) {
                                    OutlinedTextField(
                                        value = nameInput,
                                        onValueChange = { nameInput = it },
                                        label = { Text("Full Name") },
                                        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(10.dp))
                                }
                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = { emailInput = it },
                                    label = { Text("Email address") },
                                    leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("email_input")
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = { Text("Password (8+ characters)") },
                                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("password_input")
                                )
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = {
                                        errorMessage = null
                                        isEmailLoading = true
                                        scope.launch {
                                            val res = if (isCreateAccount) {
                                                authRepository.registerWithEmailPassword(nameInput, emailInput, passwordInput)
                                            } else {
                                                authRepository.signInWithEmailPassword(emailInput, passwordInput)
                                            }
                                            res.onSuccess {
                                                isEmailLoading = false
                                                onAuthSuccess()
                                            }.onFailure { err ->
                                                isEmailLoading = false
                                                errorMessage = err.localizedMessage ?: "Authentication failed"
                                            }
                                        }
                                    },
                                    enabled = !isEmailLoading,
                                    colors = ButtonDefaults.buttonColors(containerColor = BivaViolet),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("email_password_submit_button")
                                ) {
                                    if (isEmailLoading) {
                                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                                    } else {
                                        Text(if (isCreateAccount) "Create Account" else "Sign In")
                                    }
                                }
                                TextButton(
                                    onClick = { isCreateAccount = !isCreateAccount; errorMessage = null },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text(if (isCreateAccount) "Already have an account? Sign In" else "New user? Create Account")
                                }
                            } else {
                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = { emailInput = it },
                                    enabled = !emailOtpSent,
                                    label = { Text("Email address") },
                                    leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("email_otp_input")
                                )
                                Spacer(Modifier.height(12.dp))
                                if (!emailOtpSent) {
                                    Button(
                                        onClick = {
                                            errorMessage = null
                                            infoMessage = null
                                            isEmailLoading = true
                                            scope.launch {
                                                authRepository.sendEmailOtp(emailInput)
                                                    .onSuccess {
                                                        isEmailLoading = false
                                                        emailOtpSent = true
                                                        infoMessage = "Verification code sent to ${emailInput.trim()}"
                                                    }
                                                    .onFailure { err ->
                                                        isEmailLoading = false
                                                        errorMessage = err.localizedMessage ?: "Unable to send email OTP"
                                                    }
                                            }
                                        },
                                        enabled = !isEmailLoading,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("send_email_otp_button")
                                    ) {
                                        if (isEmailLoading) {
                                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                                        } else {
                                            Text(strings.sendOtp)
                                        }
                                    }
                                } else {
                                    OutlinedTextField(
                                        value = emailOtpCode,
                                        onValueChange = { if (it.length <= 6) emailOtpCode = it.filter(Char::isDigit) },
                                        label = { Text(strings.enterOtpHint) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("verify_email_otp_code")
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = {
                                            if (emailOtpCode.length < 6) {
                                                errorMessage = "Enter the 6-digit code sent to your email."
                                                return@Button
                                            }
                                            errorMessage = null
                                            isEmailLoading = true
                                            scope.launch {
                                                authRepository.verifyEmailOtp(emailOtpCode)
                                                    .onSuccess {
                                                        isEmailLoading = false
                                                        onAuthSuccess()
                                                    }
                                                    .onFailure { err ->
                                                        isEmailLoading = false
                                                        errorMessage = err.localizedMessage ?: "Invalid verification code"
                                                    }
                                            }
                                        },
                                        enabled = !isEmailLoading,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("verify_email_otp_button")
                                    ) {
                                        if (isEmailLoading) {
                                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                                        } else {
                                            Text(strings.verifyOtp)
                                        }
                                    }
                                    TextButton(
                                        onClick = { emailOtpSent = false; emailOtpCode = ""; infoMessage = null },
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text("Change email")
                                    }
                                }
                            }
                        }

                        1 -> {
                            Text(
                                text = "Sign in securely with your Google account via Appwrite OAuth2.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    errorMessage = null
                                    isGoogleLoading = true
                                    authRepository.launchGoogleOAuth2(context)
                                        .onFailure { err ->
                                            isGoogleLoading = false
                                            errorMessage = err.localizedMessage ?: "Unable to open browser for Google OAuth2"
                                        }
                                },
                                enabled = !isGoogleLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = BivaViolet),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("google_sign_in_button")
                            ) {
                                if (isGoogleLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        text = strings.signInGoogle,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        else -> {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { countryDropdownOpen = true },
                                    enabled = !phoneOtpSent,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("country_picker_button")
                                ) {
                                    Text(
                                        text = "${selectedCountry.flag} ${selectedCountry.name} (${selectedCountry.dialCode})",
                                        modifier = Modifier.weight(1f),
                                        textAlign = TextAlign.Start
                                    )
                                    Icon(Icons.Filled.ArrowDropDown, contentDescription = strings.selectCountry)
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

                            Spacer(Modifier.height(12.dp))

                            OutlinedTextField(
                                value = rawPhoneInput,
                                onValueChange = { rawPhoneInput = it },
                                enabled = !phoneOtpSent,
                                label = { Text("${strings.enterPhoneHint} (${selectedCountry.dialCode})") },
                                leadingIcon = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("phone_number_input")
                            )

                            Spacer(Modifier.height(12.dp))

                            if (!phoneOtpSent) {
                                Button(
                                    onClick = {
                                        errorMessage = null
                                        val e164 = InternationalSupport.normalizeToE164(selectedCountry, rawPhoneInput)
                                        if (e164 == null) {
                                            errorMessage = "Enter a valid ${selectedCountry.name} phone number."
                                        } else {
                                            verifiedE164 = e164
                                            isPhoneLoading = true
                                            scope.launch {
                                                authRepository.sendPhoneOtp(e164, linkToCurrentAccount = false)
                                                    .onSuccess {
                                                        isPhoneLoading = false
                                                        phoneOtpSent = true
                                                        infoMessage = "OTP code sent to $e164"
                                                    }
                                                    .onFailure { err ->
                                                        isPhoneLoading = false
                                                        errorMessage = err.localizedMessage
                                                            ?: "Phone SMS requires an SMS provider configured in Appwrite Auth."
                                                    }
                                            }
                                        }
                                    },
                                    enabled = !isPhoneLoading,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("send_otp_button")
                                ) {
                                    if (isPhoneLoading) {
                                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                                    } else {
                                        Text(strings.sendOtp)
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = otpCode,
                                    onValueChange = { if (it.length <= 6) otpCode = it.filter(Char::isDigit) },
                                    label = { Text(strings.enterOtpHint) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("otp_code_input")
                                )
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        if (otpCode.length < 6) {
                                            errorMessage = "Enter the 6-digit OTP code."
                                            return@Button
                                        }
                                        isPhoneLoading = true
                                        errorMessage = null
                                        scope.launch {
                                            authRepository.verifyPhoneOtp(
                                                e164Phone = verifiedE164,
                                                otpCode = otpCode,
                                                linkToCurrentAccount = false
                                            ).onSuccess {
                                                isPhoneLoading = false
                                                onAuthSuccess()
                                            }.onFailure { err ->
                                                isPhoneLoading = false
                                                errorMessage = err.localizedMessage ?: "OTP verification failed"
                                            }
                                        }
                                    },
                                    enabled = !isPhoneLoading,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("verify_otp_button")
                                ) {
                                    if (isPhoneLoading) {
                                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                                    } else {
                                        Text(strings.verifyOtp)
                                    }
                                }
                                TextButton(
                                    onClick = { phoneOtpSent = false; otpCode = ""; infoMessage = null },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text("Change number")
                                }
                            }
                        }
                    }

                    if (infoMessage != null) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = infoMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (errorMessage != null) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
                        ) {
                            Text(
                                text = errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showRecoveryDialog = true },
                            modifier = Modifier.testTag("account_recovery_button")
                        ) {
                            Icon(Icons.Filled.LockReset, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.recoverAccount)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Zero-Ads",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRecoveryDialog) {
        AlertDialog(
            onDismissRequest = { showRecoveryDialog = false },
            title = { Text(strings.recoverAccount) },
            text = {
                Text(
                    "To recover your Biva Connect account without creating a duplicate:\n\n" +
                        "1. Sign in with your verified Email & Password, Email OTP, or Google.\n" +
                        "2. Or verify your linked international phone number via Phone OTP.\n\n" +
                        "Your Biva ID, followers, messages, and settings stay synced on Appwrite.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRecoveryDialog = false
                        selectedTab = 0
                    }
                ) {
                    Text("Use Email / Google")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRecoveryDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}
