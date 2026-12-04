package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.*
import com.example.ui.components.ErrorBanner
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.IronPulseViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent {
            IronPulseTheme {
                IronPulseRoot()
            }
        }
    }
}

@Composable
private fun IronPulseRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    var showDemo by remember { mutableStateOf(false) }

    if (user == null) {
        if (showDemo) {
            // Strictly local in-memory demo preview (ZERO Firestore calls or ViewModels created)
            DemoModeScreen(onExitToSignIn = { showDemo = false })
        } else {
            // Unauthenticated: render interactive Google Sign-In screen ONLY.
            // Zero Firestore queries or feature ViewModels are created before authentication.
            AuthScreen(
                onAuthSuccess = { /* AuthStateListener drives composition reactively */ },
                onOpenDemo = { showDemo = true }
            )
        }
    } else {
        // Authenticated: key composition AND ViewModel strictly by user.uid so account switches
        // tear down old Firestore listeners cleanly with zero state leaks.
        val uid = user.uid
        key(uid) {
            AuthenticatedApp(
                uid = uid,
                email = user.email.orEmpty(),
                displayName = user.displayName.orEmpty(),
                photoUrl = user.photoUrl?.toString()
            )
        }
    }
}

@Composable
private fun AuthenticatedApp(
    uid: String,
    email: String,
    displayName: String,
    photoUrl: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: IronPulseViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                // MANDATORY: Always connect to the provisioned named database ID (NEVER parameterless default!)
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                IronPulseViewModel(
                    gymRepo = GymRepository(db),
                    opsRepo = GymOpsRepository(db),
                    currentUserId = uid,
                    userEmail = email,
                    userDisplayName = displayName,
                    userPhotoUrl = photoUrl
                )
            }
        }
    )

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val bootstrapError by viewModel.bootstrapError.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val adminViewOwnGym by viewModel.adminViewOwnGym.collectAsStateWithLifecycle()
    val ownedGymState by viewModel.ownedGymState.collectAsStateWithLifecycle()
    val allGymsState by viewModel.allGymsState.collectAsStateWithLifecycle()
    val allUsersState by viewModel.allUsersState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        viewModel.clearSnackbar()
    }

    val performSignOut: () -> Unit = {
        signOutUser(credentialManager = credentialManager, scope = scope)
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        when (val pState = profileState) {
            is UiState.Loading -> {
                FullScreenLoader("Loading IronPulse account...")
            }
            is UiState.Error -> {
                FullScreenError(
                    message = pState.message,
                    onRetry = { viewModel.bootstrapProfile() },
                    onSignOut = performSignOut
                )
            }
            is UiState.Success -> {
                val profile = pState.data
                if (profile == null) {
                    if (bootstrapError != null) {
                        FullScreenError(
                            message = bootstrapError!!,
                            onRetry = { viewModel.bootstrapProfile() },
                            onSignOut = performSignOut
                        )
                    } else {
                        FullScreenLoader("Setting up your profile...")
                    }
                } else {
                    when (profile.parsedRole) {
                        UserRole.SUPER_ADMIN -> {
                            val ownedGym = (ownedGymState as? UiState.Success)?.data
                            if (!adminViewOwnGym) {
                                SuperAdminScreen(
                                    viewModel = viewModel,
                                    gymsState = allGymsState,
                                    usersState = allUsersState,
                                    ownedGym = ownedGym,
                                    isBusy = isBusy,
                                    onOpenOwnGym = { viewModel.setAdminViewOwnGym(true) },
                                    onSignOut = performSignOut
                                )
                            } else {
                                OwnerFlowRouter(
                                    ownedGymState = ownedGymState,
                                    viewModel = viewModel,
                                    displayName = profile.displayName,
                                    email = profile.email,
                                    isBusy = isBusy,
                                    isSuperAdminAlso = true,
                                    onBackToAdmin = { viewModel.setAdminViewOwnGym(false) },
                                    onSignOut = performSignOut
                                )
                            }
                        }

                        UserRole.OWNER -> {
                            OwnerFlowRouter(
                                ownedGymState = ownedGymState,
                                viewModel = viewModel,
                                displayName = profile.displayName,
                                email = profile.email,
                                isBusy = isBusy,
                                isSuperAdminAlso = false,
                                onBackToAdmin = {},
                                onSignOut = performSignOut
                            )
                        }

                        UserRole.MEMBER -> {
                            MemberPortalScreen(
                                viewModel = viewModel,
                                onSignOut = performSignOut
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 72.dp, start = 16.dp, end = 16.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = SlateElevated,
                contentColor = PureWhite,
                actionColor = PulseOrange
            )
        }
    }
}

@Composable
private fun OwnerFlowRouter(
    ownedGymState: UiState<Gym?>,
    viewModel: IronPulseViewModel,
    displayName: String,
    email: String,
    isBusy: Boolean,
    isSuperAdminAlso: Boolean,
    onBackToAdmin: () -> Unit,
    onSignOut: () -> Unit
) {
    when (ownedGymState) {
        is UiState.Loading -> FullScreenLoader("Loading gym workspace...")
        is UiState.Error -> FullScreenError(
            message = ownedGymState.message,
            onRetry = { viewModel.bootstrapProfile() },
            onSignOut = onSignOut
        )
        is UiState.Success -> {
            val gym = ownedGymState.data
            if (gym == null) {
                CreateGymScreen(
                    userDisplayName = displayName,
                    userEmail = email,
                    isBusy = isBusy,
                    showBackToAdmin = isSuperAdminAlso,
                    onBackToAdmin = onBackToAdmin,
                    onSubmit = { name, address, phone, logo ->
                        viewModel.createGym(name, address, phone, logo)
                    },
                    onSignOut = onSignOut
                )
            } else if (gym.parsedStatus != GymStatus.APPROVED) {
                GymStatusGateScreen(
                    gym = gym,
                    isBusy = isBusy,
                    showBackToAdmin = isSuperAdminAlso,
                    onBackToAdmin = onBackToAdmin,
                    onUpdateProfile = { name, address, phone, logo ->
                        viewModel.updateGymProfile(gym.id, name, address, phone, logo)
                    },
                    onSignOut = onSignOut
                )
            } else {
                OwnerShell(
                    gym = gym,
                    viewModel = viewModel,
                    isSuperAdminAlso = isSuperAdminAlso,
                    onSwitchToAdmin = onBackToAdmin,
                    onSignOut = onSignOut
                )
            }
        }
    }
}

@Composable
private fun FullScreenLoader(label: String) {
    Box(
        modifier = Modifier.fillMaxSize().background(ObsidianBlack),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(color = PulseOrange)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = AshText)
        }
    }
}

@Composable
private fun FullScreenError(
    message: String,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().background(ObsidianBlack).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ErrorBanner(message = message, onRetry = onRetry)
            OutlinedButton(onClick = onSignOut) {
                Text("Sign Out", color = PureWhite)
            }
        }
    }
}
