package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    onOpenDemo: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Silent auto sign-in on startup (strictly one credential option: GetGoogleIdOption)
    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = { /* Stay on interactive AuthScreen */ },
            scope = scope
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        // Dramatic top hero gym photo with obsidian gradient fade
        Image(
            painter = painterResource(R.drawable.img_gym_hero_1796376039772),
            contentDescription = stringResource(R.string.cd_hero_banner),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.56f)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to ObsidianBlack.copy(alpha = 0.25f),
                        0.32f to ObsidianBlack.copy(alpha = 0.65f),
                        0.54f to ObsidianBlack,
                        1.0f to ObsidianBlack
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.Center),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top emblem badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.img_app_icon_fg_1796376037555),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Column {
                    Text(
                        text = "IRONPULSE",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = SpaceGroteskFamily,
                            letterSpacing = 2.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = PureWhite
                    )
                    Text(
                        text = "GYM MANAGEMENT SAAS",
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseOrangeBright
                    )
                }
            }

            Spacer(Modifier.height(140.dp))

            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                StatusPill(
                    label = "Multi-Tenant • Firebase Backed",
                    fgColor = PulseOrangeBright,
                    bgColor = PulseOrangeMuted
                )

                Text(
                    text = "Command Every\nRep & Rupee.",
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 40.sp, lineHeight = 44.sp),
                    color = PureWhite
                )

                Text(
                    text = stringResource(R.string.auth_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = AshText
                )

                // Role highlights strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RoleMiniChip("Super Admin", Icons.Rounded.AdminPanelSettings, Modifier.weight(1f))
                    RoleMiniChip("Gym Owner", Icons.Rounded.FitnessCenter, Modifier.weight(1f))
                    RoleMiniChip("Member", Icons.Rounded.QrCode2, Modifier.weight(1f))
                }

                if (errorMessage != null) {
                    ErrorBanner(message = errorMessage!!)
                }

                // Mandatory interactive Google Sign-In button (GetSignInWithGoogleOption)
                Button(
                    onClick = {
                        errorMessage = null
                        isLoading = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isLoading = false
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
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("google_sign_in_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PulseOrange,
                        contentColor = ObsidianBlack
                    )
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = ObsidianBlack,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("Signing in...", style = MaterialTheme.typography.titleMedium)
                    } else {
                        Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.sign_in_google),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenDemo,
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("explore_demo_button"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.2.dp, PulseOrange.copy(alpha = 0.7f))
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = PulseOrange, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Explore Interactive Demo",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PureWhite
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, SteelBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = PulseOrange,
                            modifier = Modifier.size(18.dp).padding(top = 2.dp)
                        )
                        Text(
                            text = stringResource(R.string.auth_security_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoleMiniChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = GraphiteCard,
        border = BorderStroke(1.dp, SteelBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = PulseOrange, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = PureWhite, maxLines = 1)
        }
    }
}

@Composable
fun CreateGymScreen(
    userDisplayName: String,
    userEmail: String,
    isBusy: Boolean,
    showBackToAdmin: Boolean = false,
    onBackToAdmin: () -> Unit = {},
    onSubmit: (name: String, address: String, phone: String, logoUrl: String?) -> Unit,
    onSignOut: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var logoUrl by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = ObsidianBlack,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showBackToAdmin) {
                        TextButton(onClick = onBackToAdmin) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Admin", tint = PulseOrange)
                            Spacer(Modifier.width(4.dp))
                            Text("Admin Console", color = PulseOrange)
                        }
                    } else {
                        StatusPill("Gym Owner", PulseOrangeBright, PulseOrangeMuted)
                    }
                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("onboarding_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = AshText, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sign out", color = AshText)
                    }
                }

                Text(
                    stringResource(R.string.register_gym_title),
                    style = MaterialTheme.typography.displayMedium,
                    color = PureWhite
                )
                Text(
                    "Welcome, $userDisplayName ($userEmail). Create your gym profile to request activation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AshText
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StatusAmberBg,
                    border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.HourglassTop, contentDescription = null, tint = StatusAmber)
                        Text(
                            stringResource(R.string.register_gym_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite
                        )
                    }
                }

                IronCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        PhotoPickerField(
                            label = "Gym Logo",
                            photoUrl = logoUrl,
                            onPhotoUrlChange = { logoUrl = it },
                            prefix = "gym_logo"
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it; formError = null },
                            label = { Text("Gym Name *") },
                            placeholder = { Text("e.g. Apex Iron Fitness") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("gym_name_input")
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it; formError = null },
                            label = { Text("Business Phone *") },
                            placeholder = { Text("+1 555 019 2834") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("gym_phone_input")
                        )
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it; formError = null },
                            label = { Text("Full Address *") },
                            placeholder = { Text("124 Industrial Blvd, Downtown") },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("gym_address_input")
                        )

                        if (formError != null) {
                            ErrorBanner(formError!!)
                        }

                        Button(
                            onClick = {
                                when {
                                    name.trim().length < 2 -> formError = "Enter a gym name (at least 2 characters)."
                                    phone.trim().length < 5 -> formError = "Enter a valid business phone number."
                                    address.trim().length < 2 -> formError = "Enter your gym's address."
                                    else -> onSubmit(name.trim(), address.trim(), phone.trim(), logoUrl.trim().ifBlank { null })
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("submit_register_gym_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(Modifier.size(20.dp), ObsidianBlack, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.AddBusiness, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Submit Gym for Approval", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GymStatusGateScreen(
    gym: Gym,
    isBusy: Boolean,
    showBackToAdmin: Boolean = false,
    onBackToAdmin: () -> Unit = {},
    onUpdateProfile: (name: String, address: String, phone: String, logoUrl: String?) -> Unit,
    onSignOut: () -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    var name by remember(gym) { mutableStateOf(gym.name) }
    var address by remember(gym) { mutableStateOf(gym.address) }
    var phone by remember(gym) { mutableStateOf(gym.phone) }
    var logoUrl by remember(gym) { mutableStateOf(gym.logoUrl.orEmpty()) }

    val status = gym.parsedStatus
    val (icon, color, bg, heading, body) = when (status) {
        GymStatus.PENDING -> GateStyle(
            Icons.Rounded.HourglassTop, StatusAmber, StatusAmberBg,
            "Pending Super Admin Approval",
            "Your gym profile has been saved in Firestore and is queued for review. This screen unlocks automatically as soon as the Super Admin approves your gym."
        )
        GymStatus.REJECTED -> GateStyle(
            Icons.Rounded.Cancel, StatusCrimson, StatusCrimsonBg,
            "Application Rejected",
            "Your gym registration was rejected by the Super Admin. Review the note below or update your contact details and contact platform support."
        )
        GymStatus.SUSPENDED -> GateStyle(
            Icons.Rounded.PauseCircle, StatusCrimson, StatusCrimsonBg,
            "Gym Account Suspended",
            "Your gym access is currently suspended. All subcollection writes are blocked by Firestore Security Rules until reactivated by a Super Admin."
        )
        GymStatus.APPROVED -> GateStyle(
            Icons.Rounded.CheckCircle, StatusEmerald, StatusEmeraldBg, "Approved", ""
        )
    }

    Scaffold(
        containerColor = ObsidianBlack,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(bg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(44.dp))
                }

                GymStatusPill(status)

                Text(
                    heading,
                    style = MaterialTheme.typography.headlineLarge,
                    color = PureWhite,
                    textAlign = TextAlign.Center
                )
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AshText,
                    textAlign = TextAlign.Center
                )

                if (!gym.statusNote.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = bg,
                        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("ADMIN NOTE", style = MaterialTheme.typography.labelSmall, color = color)
                            Spacer(Modifier.height(4.dp))
                            Text(gym.statusNote, style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                        }
                    }
                }

                IronCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AvatarBadge(gym.name, gym.logoUrl, size = 52.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(gym.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                            Text(gym.phone, style = MaterialTheme.typography.bodySmall, color = PulseOrangeBright)
                            Text(gym.address, style = MaterialTheme.typography.bodySmall, color = AshText)
                        }
                        IconButton(onClick = { editing = !editing }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit gym profile", tint = PulseOrange)
                        }
                    }
                    if (editing) {
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(name, { name = it }, label = { Text("Gym Name") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(phone, { phone = it }, label = { Text("Phone") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(address, { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                onUpdateProfile(name.trim(), address.trim(), phone.trim(), logoUrl.ifBlank { null })
                                editing = false
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Save Profile Changes")
                        }
                    }
                }

                if (showBackToAdmin) {
                    Button(
                        onClick = onBackToAdmin,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Return to Super Admin Console to Approve")
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("gate_sign_out_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SteelBorder)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = AshText)
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out", color = PureWhite)
                }
            }
        }
    }
}

private data class GateStyle(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val color: Color,
    val bg: Color,
    val heading: String,
    val body: String
)
