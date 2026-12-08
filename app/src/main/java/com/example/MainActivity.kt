package com.example

import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.ViceCoastRepository
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOut
import com.example.engine.gl.ViceCoastRenderer
import com.example.ui.ViceCoastViewModel
import com.example.ui.components.HudOverlay
import com.example.ui.components.PhoneMenuSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.ViceCoastTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ViceCoastTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            ViceCoastGameScreen(
                currentUserId = user.uid,
                defaultDisplayName = user.displayName ?: "ViceRunner"
            )
        }
    }
}

@Composable
private fun ViceCoastGameScreen(
    currentUserId: String,
    defaultDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ViceCoastViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ViceCoastViewModel(
                    repository = ViceCoastRepository(db),
                    currentUserId = currentUserId,
                    defaultDisplayName = defaultDisplayName
                )
            }
        }
    )

    val telemetry by viewModel.hudTelemetry.collectAsStateWithLifecycle()
    val graphicsSettings by viewModel.graphicsSettings.collectAsStateWithLifecycle()
    val cameraMode by viewModel.cameraMode.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val remotePlayers by viewModel.remotePlayers.collectAsStateWithLifecycle()
    val activeSessionsState by viewModel.activeSessionsState.collectAsStateWithLifecycle()
    val missionRecordsState by viewModel.missionRecordsState.collectAsStateWithLifecycle()
    val cloudSyncStatus by viewModel.cloudSyncStatus.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val isPhoneOpen by viewModel.isPhoneOpen.collectAsStateWithLifecycle()
    val gamertag by viewModel.gamertag.collectAsStateWithLifecycle()

    // Register crash haptic feedback
    LaunchedEffect(viewModel) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        viewModel.physicsWorld.onCollisionHaptic = { intensity ->
            try {
                if (vibrator != null && vibrator.hasVibrator()) {
                    val ms = (25 + intensity * 45).toLong().coerceIn(20L, 75L)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val amp = (60 + intensity * 160).toInt().coerceIn(40, 230)
                        vibrator.vibrate(VibrationEffect.createOneShot(ms, amp))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(ms)
                    }
                }
            } catch (_: SecurityException) {
            }
        }
    }

    val glSurfaceView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            preserveEGLContextOnPause = true
            setRenderer(ViceCoastRenderer(viewModel.physicsWorld))
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, glSurfaceView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceView.onResume()
                Lifecycle.Event.ON_PAUSE -> {
                    glSurfaceView.onPause()
                    viewModel.syncProfileNow()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { glSurfaceView },
            modifier = Modifier.fillMaxSize()
        )

        HudOverlay(
            telemetry = telemetry,
            graphicsSettings = graphicsSettings,
            cameraMode = cameraMode,
            activeSession = activeSession,
            remotePlayers = remotePlayers,
            policeUnits = viewModel.physicsWorld.policeUnits,
            cloudSyncStatus = cloudSyncStatus,
            inputs = viewModel.physicsWorld.inputs,
            onOpenPhone = { viewModel.togglePhoneMenu() },
            onCycleCamera = { viewModel.cycleCamera() },
            onToggleVehicle = { viewModel.toggleVehicle() },
            onBribePolice = { viewModel.bribePolice() },
            onCancelMission = { viewModel.cancelMission() }
        )

        AnimatedVisibility(
            visible = isPhoneOpen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            PhoneMenuSheet(
                gamertag = gamertag,
                selectedVehicle = telemetry.vehicleType,
                selectedColorHex = telemetry.vehicleColorHex,
                graphicsSettings = graphicsSettings,
                missionRecordsState = missionRecordsState,
                activeSessionsState = activeSessionsState,
                activeSession = activeSession,
                remotePlayers = remotePlayers,
                cloudSyncStatus = cloudSyncStatus,
                statusBanner = statusBanner,
                onClose = {
                    viewModel.dismissStatusBanner()
                    viewModel.closePhoneMenu()
                },
                onStartMission = { viewModel.startMission(it) },
                onSelectVehicle = { viewModel.selectVehicle(it) },
                onSelectColor = { viewModel.selectVehicleColor(it) },
                onApplyPreset = { viewModel.applyGraphicsPreset(it) },
                onUpdateGraphics = { viewModel.updateGraphicsSettings(it) },
                onSetTimeOfDay = { viewModel.setTimeOfDay(it) },
                onCreateSession = { title, district -> viewModel.createMultiplayerSession(title, district) },
                onJoinSessionById = { viewModel.joinSessionById(it) },
                onJoinSessionByCode = { viewModel.joinSessionByCode(it) },
                onLeaveSession = { viewModel.leaveCurrentSession() },
                onSyncNow = { viewModel.syncProfileNow() },
                onUpdateGamertag = { viewModel.updateGamertag(it) },
                onSignOut = {
                    signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        beforeSignOut = { viewModel.cleanupBeforeSignOut() }
                    )
                }
            )
        }
    }
}
