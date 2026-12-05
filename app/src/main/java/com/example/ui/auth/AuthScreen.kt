package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.firebase.onGoogleSignInClicked
import com.example.domain.model.MedAsUserRole
import com.example.ui.components.StatusBadge
import com.example.ui.theme.LocalMedAsColors
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

private enum class ParentLoginMethod {
    EMAIL,
    PHONE,
    GOOGLE
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AuthScreen(
    isAutoSigningIn: Boolean,
    onAuthSuccess: () -> Unit,
    onRoleSelected: (MedAsUserRole) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extColors = LocalMedAsColors.current
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }
            .onFailure { android.util.Log.e("AuthScreen", "CredentialManager.create failed", it) }
            .getOrNull()
    }

    var selectedRole by remember { mutableStateOf(MedAsUserRole.STUDENT) }
    var parentMethod by remember { mutableStateOf(ParentLoginMethod.EMAIL) }
    var isParentRegisterMode by remember { mutableStateOf(true) }

    var adminEmail by remember { mutableStateOf("") }
    var adminPassword by remember { mutableStateOf("") }

    var parentFullName by remember { mutableStateOf("") }
    var parentEmail by remember { mutableStateOf("") }
    var parentPassword by remember { mutableStateOf("") }

    var parentPhone by remember { mutableStateOf("+91") }
    var phoneVerificationId by remember { mutableStateOf<String?>(null) }
    var otpCode by remember { mutableStateOf("") }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    fun completeParentAuth(nameToPersist: String) {
        scope.launch {
            val cleanName = nameToPersist.trim()
            val user = Firebase.auth.currentUser
            if (user != null && cleanName.isNotBlank() && user.displayName.isNullOrBlank()) {
                runCatching {
                    val req = UserProfileChangeRequest.Builder()
                        .setDisplayName(cleanName)
                        .build()
                    user.updateProfile(req).await()
                }
            }
            onRoleSelected(MedAsUserRole.PARENT)
            isLoading = false
            onAuthSuccess()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(extColors.heroCardContainer)
                            .padding(horizontal = 22.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            com.example.ui.components.MedSignLogoMark(
                                size = 56.dp,
                                containerColor = extColors.heroPillSurface,
                                borderColor = extColors.heroAccent.copy(alpha = 0.45f)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatusBadge(
                                    text = "MBBS ACADEMIC PLATFORM",
                                    containerColor = extColors.heroPillSurface,
                                    contentColor = extColors.heroAccent
                                )
                                Text(
                                    text = com.example.ui.components.MedSignBrand.OFFICIAL_NAME,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = extColors.heroOnPrimary
                                )
                                Text(
                                    text = "MBBS Theory, Examinations & Clinical Mastery",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extColors.heroMutedInk
                                )
                            }
                        }
                    }

                    HorizontalDivider(thickness = 2.dp, color = extColors.heroAccent.copy(alpha = 0.7f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Dedicated 3-Role Selector: Student, Admin, Parent
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedRole == MedAsUserRole.STUDENT,
                                onClick = {
                                    selectedRole = MedAsUserRole.STUDENT
                                    errorMessage = null
                                    infoMessage = null
                                },
                                label = { Text("Student") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.School,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_role_student")
                            )
                            FilterChip(
                                selected = selectedRole == MedAsUserRole.ADMIN,
                                onClick = {
                                    selectedRole = MedAsUserRole.ADMIN
                                    errorMessage = null
                                    infoMessage = null
                                },
                                label = { Text("Admin") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.AdminPanelSettings,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_role_admin")
                            )
                            FilterChip(
                                selected = selectedRole == MedAsUserRole.PARENT,
                                onClick = {
                                    selectedRole = MedAsUserRole.PARENT
                                    errorMessage = null
                                    infoMessage = null
                                },
                                label = { Text("Parent") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.FamilyRestroom,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_role_parent")
                            )
                        }

                        if (selectedRole == MedAsUserRole.STUDENT) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Student Sign-In",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Sign in with your Google account to access your MBBS syllabus, daily schedule, theory tests, approved AI notes, and post-test reviews.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AuthFeatureRow(
                                icon = Icons.Filled.CloudDone,
                                title = "Cloud Revision & Notes Sync",
                                body = "Sync your Revision Book, bookmarks, internal exam tags, and custom notes across devices."
                            )
                            AuthFeatureRow(
                                icon = Icons.Filled.Psychology,
                                title = "Flashcards & Exam History",
                                body = "Preserve SM-2 spaced-repetition intervals, study planner schedules, and mock test analytics."
                            )
                            AuthFeatureRow(
                                icon = Icons.AutoMirrored.Filled.MenuBook,
                                title = "Offline-First Study Ready",
                                body = "Your question banks and pre-built 3-level Smart Notes stay cached locally for uninterrupted study."
                            )

                            if (errorMessage != null) {
                                ErrorBanner(errorMessage.orEmpty())
                            }

                            Button(
                                onClick = {
                                    errorMessage = null
                                    isLoading = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            isLoading = false
                                            onRoleSelected(MedAsUserRole.STUDENT)
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = {
                                            isLoading = false
                                        }
                                    )
                                },
                                enabled = !isLoading && !isAutoSigningIn,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("google_sign_in_button")
                            ) {
                                if (isLoading || isAutoSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(if (isAutoSigningIn) "Checking Google Session..." else "Signing in...")
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Login,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Continue with Google as Student")
                                }
                            }
                        } else if (selectedRole == MedAsUserRole.ADMIN) {
                            // DEDICATED MED SIGN ADMINISTRATOR LOGIN FLOW
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "MED SIGN Administrator Login",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Sign in directly to the dedicated Admin Portal for schedule management, AI Notes Studio, exam evaluation & publication, and parent approvals.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AuthFeatureRow(
                                icon = Icons.Filled.AdminPanelSettings,
                                title = "Dedicated Admin Workspace",
                                body = "Opens directly into MED SIGN Admin without Student onboarding or Student profile menus. Verified via server-side Firestore RBAC."
                            )

                            if (errorMessage != null) {
                                ErrorBanner(errorMessage.orEmpty())
                            }

                            Button(
                                onClick = {
                                    errorMessage = null
                                    isLoading = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            isLoading = false
                                            onRoleSelected(MedAsUserRole.ADMIN)
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = {
                                            isLoading = false
                                        }
                                    )
                                },
                                enabled = !isLoading && !isAutoSigningIn,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("admin_google_sign_in_button")
                            ) {
                                if (isLoading || isAutoSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Signing in as Admin...")
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.AdminPanelSettings,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Sign in with Google as Admin")
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            OutlinedTextField(
                                value = adminEmail,
                                onValueChange = { adminEmail = it },
                                label = { Text("Admin Email") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_email_input")
                            )
                            OutlinedTextField(
                                value = adminPassword,
                                onValueChange = { adminPassword = it },
                                label = { Text("Password") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_password_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    val cleanEmail = adminEmail.trim()
                                    if (cleanEmail.isBlank() || adminPassword.length < 6) {
                                        errorMessage = "Enter your verified admin email and password (min 6 characters)."
                                        return@OutlinedButton
                                    }
                                    errorMessage = null
                                    isLoading = true
                                    scope.launch {
                                        try {
                                            Firebase.auth.signInWithEmailAndPassword(cleanEmail, adminPassword).await()
                                            isLoading = false
                                            onRoleSelected(MedAsUserRole.ADMIN)
                                            onAuthSuccess()
                                        } catch (e: Exception) {
                                            isLoading = false
                                            errorMessage = e.localizedMessage ?: "Admin sign-in failed."
                                        }
                                    }
                                },
                                enabled = !isLoading,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("admin_email_sign_in_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Email,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sign in with Admin Email")
                            }
                        } else {
                            // PARENT / GUARDIAN LOGIN & REGISTRATION FLOW
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Parent / Guardian Login",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Sign in or register with a verified Email, Phone OTP, or Google account. After sign-in, enter your Admin single-use invitation code to request student access.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AuthFeatureRow(
                                icon = Icons.Filled.VerifiedUser,
                                title = "Admin-Verified Guardian Access",
                                body = "Single-use 24-hour invitation codes and Administrator approval protect student privacy. Parent access is strictly read-only."
                            )

                            // Auth provider chips for Parent
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = parentMethod == ParentLoginMethod.EMAIL,
                                    onClick = {
                                        parentMethod = ParentLoginMethod.EMAIL
                                        errorMessage = null
                                        infoMessage = null
                                    },
                                    label = { Text("Email") },
                                    leadingIcon = { Icon(Icons.Filled.Email, null, Modifier.size(15.dp)) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = parentMethod == ParentLoginMethod.PHONE,
                                    onClick = {
                                        parentMethod = ParentLoginMethod.PHONE
                                        errorMessage = null
                                        infoMessage = null
                                    },
                                    label = { Text("Phone OTP") },
                                    leadingIcon = { Icon(Icons.Filled.Phone, null, Modifier.size(15.dp)) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = parentMethod == ParentLoginMethod.GOOGLE,
                                    onClick = {
                                        parentMethod = ParentLoginMethod.GOOGLE
                                        errorMessage = null
                                        infoMessage = null
                                    },
                                    label = { Text("Google") },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (infoMessage != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = infoMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            if (errorMessage != null) {
                                ErrorBanner(errorMessage.orEmpty())
                            }

                            when (parentMethod) {
                                ParentLoginMethod.EMAIL -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isParentRegisterMode) "New Parent Registration" else "Existing Parent Sign-In",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        TextButton(
                                            onClick = {
                                                isParentRegisterMode = !isParentRegisterMode
                                                errorMessage = null
                                            }
                                        ) {
                                            Text(if (isParentRegisterMode) "Already registered? Sign In" else "Need an account? Register")
                                        }
                                    }

                                    if (isParentRegisterMode) {
                                        OutlinedTextField(
                                            value = parentFullName,
                                            onValueChange = { parentFullName = it },
                                            label = { Text("Parent / Guardian Full Name") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    OutlinedTextField(
                                        value = parentEmail,
                                        onValueChange = { parentEmail = it },
                                        label = { Text("Verified Email Address") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = parentPassword,
                                        onValueChange = { parentPassword = it },
                                        label = { Text("Password (min 6 characters)") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Button(
                                        onClick = {
                                            val cleanEmail = parentEmail.trim()
                                            val cleanPass = parentPassword
                                            if (!cleanEmail.contains("@") || cleanPass.length < 6) {
                                                errorMessage = "Enter a valid email address and a password of at least 6 characters."
                                                return@Button
                                            }
                                            if (isParentRegisterMode && parentFullName.trim().length < 2) {
                                                errorMessage = "Please enter your full name to create a parent profile."
                                                return@Button
                                            }
                                            errorMessage = null
                                            infoMessage = null
                                            isLoading = true
                                            scope.launch {
                                                runCatching {
                                                    if (isParentRegisterMode) {
                                                        val res = Firebase.auth.createUserWithEmailAndPassword(cleanEmail, cleanPass).await()
                                                        val user = res.user
                                                        if (user != null) {
                                                            val req = UserProfileChangeRequest.Builder()
                                                                .setDisplayName(parentFullName.trim())
                                                                .build()
                                                            runCatching { user.updateProfile(req).await() }
                                                            runCatching { user.sendEmailVerification().await() }
                                                        }
                                                    } else {
                                                        Firebase.auth.signInWithEmailAndPassword(cleanEmail, cleanPass).await()
                                                    }
                                                }.onSuccess {
                                                    completeParentAuth(parentFullName)
                                                }.onFailure { err ->
                                                    isLoading = false
                                                    errorMessage = err.localizedMessage ?: "Email authentication failed."
                                                }
                                            }
                                        },
                                        enabled = !isLoading,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("parent_email_submit_button")
                                    ) {
                                        if (isLoading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Text(
                                            if (isParentRegisterMode) "Register Parent & Verify Email" else "Sign In as Parent"
                                        )
                                    }
                                }

                                ParentLoginMethod.PHONE -> {
                                    OutlinedTextField(
                                        value = parentFullName,
                                        onValueChange = { parentFullName = it },
                                        label = { Text("Parent / Guardian Full Name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = parentPhone,
                                        onValueChange = { parentPhone = it },
                                        label = { Text("Mobile Number with Country Code (e.g. +91...)") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    if (phoneVerificationId == null) {
                                        Button(
                                            onClick = {
                                                val activity = context.findActivity()
                                                val cleanPhone = parentPhone.trim().replace(" ", "")
                                                if (activity == null) {
                                                    errorMessage = "Phone verification requires an active screen context."
                                                    return@Button
                                                }
                                                if (!cleanPhone.startsWith("+") || cleanPhone.length < 10) {
                                                    errorMessage = "Enter a valid phone number including country code (e.g. +919876543210)."
                                                    return@Button
                                                }
                                                errorMessage = null
                                                infoMessage = null
                                                isLoading = true
                                                val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                                                    override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                                                        scope.launch {
                                                            runCatching {
                                                                Firebase.auth.signInWithCredential(credential).await()
                                                            }.onSuccess {
                                                                completeParentAuth(parentFullName)
                                                            }.onFailure { err ->
                                                                isLoading = false
                                                                errorMessage = err.localizedMessage ?: "Automatic OTP verification failed."
                                                            }
                                                        }
                                                    }

                                                    override fun onVerificationFailed(e: FirebaseException) {
                                                        isLoading = false
                                                        errorMessage = e.localizedMessage ?: "Could not send SMS OTP. Check Firebase Phone Auth settings."
                                                    }

                                                    override fun onCodeSent(
                                                        verificationId: String,
                                                        token: PhoneAuthProvider.ForceResendingToken
                                                    ) {
                                                        isLoading = false
                                                        phoneVerificationId = verificationId
                                                        infoMessage = "Verification OTP sent to $cleanPhone."
                                                    }
                                                }
                                                val options = PhoneAuthOptions.newBuilder(Firebase.auth)
                                                    .setPhoneNumber(cleanPhone)
                                                    .setTimeout(60L, TimeUnit.SECONDS)
                                                    .setActivity(activity)
                                                    .setCallbacks(callbacks)
                                                    .build()
                                                PhoneAuthProvider.verifyPhoneNumber(options)
                                            },
                                            enabled = !isLoading,
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                        ) {
                                            if (isLoading) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    strokeWidth = 2.dp
                                                )
                                                Spacer(Modifier.width(8.dp))
                                            }
                                            Text("Send Verification OTP")
                                        }
                                    } else {
                                        OutlinedTextField(
                                            value = otpCode,
                                            onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                                            label = { Text("6-Digit SMS OTP Code") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    phoneVerificationId = null
                                                    otpCode = ""
                                                    infoMessage = null
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Change Number")
                                            }
                                            Button(
                                                onClick = {
                                                    val vId = phoneVerificationId ?: return@Button
                                                    if (otpCode.length < 6) {
                                                        errorMessage = "Enter the 6-digit verification OTP."
                                                        return@Button
                                                    }
                                                    errorMessage = null
                                                    isLoading = true
                                                    scope.launch {
                                                        runCatching {
                                                            val cred = PhoneAuthProvider.getCredential(vId, otpCode)
                                                            Firebase.auth.signInWithCredential(cred).await()
                                                        }.onSuccess {
                                                            completeParentAuth(parentFullName)
                                                        }.onFailure { err ->
                                                            isLoading = false
                                                            errorMessage = err.localizedMessage ?: "Invalid OTP code."
                                                        }
                                                    }
                                                },
                                                enabled = !isLoading && otpCode.length == 6,
                                                modifier = Modifier.weight(1.3f)
                                            ) {
                                                Text("Verify & Sign In")
                                            }
                                        }
                                    }
                                }

                                ParentLoginMethod.GOOGLE -> {
                                    Text(
                                        text = "Google Sign-In provides an immediately verified email identity for secure parent-student linking.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = {
                                            errorMessage = null
                                            isLoading = true
                                            onGoogleSignInClicked(
                                                context = context,
                                                credentialManager = credentialManager,
                                                onAuthSuccess = {
                                                    isLoading = false
                                                    onRoleSelected(MedAsUserRole.PARENT)
                                                    onAuthSuccess()
                                                },
                                                onAuthError = { msg ->
                                                    isLoading = false
                                                    errorMessage = msg
                                                },
                                                scope = scope,
                                                onAuthCancelled = {
                                                    isLoading = false
                                                }
                                            )
                                        },
                                        enabled = !isLoading && !isAutoSigningIn,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("parent_google_sign_in_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Login,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Continue as Parent with Google")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    title: String,
    body: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.small
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .padding(8.dp)
                    .size(18.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
