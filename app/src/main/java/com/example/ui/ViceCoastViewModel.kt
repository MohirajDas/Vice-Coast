package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.ViceCoastRepository
import com.example.data.model.CameraMode
import com.example.data.model.GraphicsPreset
import com.example.data.model.GraphicsSettings
import com.example.data.model.MissionDefinition
import com.example.data.model.MissionRecord
import com.example.data.model.MultiplayerSession
import com.example.data.model.PlayerProfile
import com.example.data.model.RemotePlayerState
import com.example.data.model.TimeOfDay
import com.example.data.model.UiState
import com.example.data.model.VehicleType
import com.example.engine.physics.HudTelemetry
import com.example.engine.physics.PhysicsWorld
import com.example.engine.world.CityWorld
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ViceCoastViewModel(
    private val repository: ViceCoastRepository,
    val currentUserId: String,
    private val defaultDisplayName: String
) : ViewModel() {

    val physicsWorld = PhysicsWorld()

    private val _hudTelemetry = MutableStateFlow(physicsWorld.snapshotTelemetry())
    val hudTelemetry: StateFlow<HudTelemetry> = _hudTelemetry.asStateFlow()

    private val _graphicsSettings = MutableStateFlow(GraphicsSettings())
    val graphicsSettings: StateFlow<GraphicsSettings> = _graphicsSettings.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _activeSession = MutableStateFlow<MultiplayerSession?>(null)
    val activeSession: StateFlow<MultiplayerSession?> = _activeSession.asStateFlow()

    private val _remotePlayers = MutableStateFlow<List<RemotePlayerState>>(emptyList())
    val remotePlayers: StateFlow<List<RemotePlayerState>> = _remotePlayers.asStateFlow()

    private val _cloudSyncStatus = MutableStateFlow("Synced")
    val cloudSyncStatus: StateFlow<String> = _cloudSyncStatus.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isPhoneOpen = MutableStateFlow(false)
    val isPhoneOpen: StateFlow<Boolean> = _isPhoneOpen.asStateFlow()

    private val _cameraMode = MutableStateFlow(CameraMode.CHASE)
    val cameraMode: StateFlow<CameraMode> = _cameraMode.asStateFlow()

    private val _gamertag = MutableStateFlow(
        defaultDisplayName.trim().ifBlank { "ViceRunner" }.take(24)
    )
    val gamertag: StateFlow<String> = _gamertag.asStateFlow()

    private var profileRestoredOnce = false
    private var peakWantedSeen: Long = 0L
    private var missionsDoneCount: Long = 0L

    private var sessionObserverJob: Job? = null
    private var playersObserverJob: Job? = null
    private var presenceSyncJob: Job? = null

    val profileState: StateFlow<UiState<PlayerProfile?>> = repository.observeProfile(currentUserId)
        .map<PlayerProfile?, UiState<PlayerProfile?>> { profile ->
            if (profile != null && !profileRestoredOnce) {
                profileRestoredOnce = true
                restoreFromCloudProfile(profile)
            }
            UiState.Success(profile)
        }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            Log.w(TAG, "Profile observation error", root)
            emit(UiState.Error(root.message ?: "Failed to load player profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val missionRecordsState: StateFlow<UiState<List<MissionRecord>>> =
        repository.observeMissions(currentUserId)
            .map<List<MissionRecord>, UiState<List<MissionRecord>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "Mission observation error", root)
                emit(UiState.Error(root.message ?: "Failed to load mission records"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val activeSessionsState: StateFlow<UiState<List<MultiplayerSession>>> =
        repository.observeActiveSessions()
            .map<List<MultiplayerSession>, UiState<List<MultiplayerSession>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "Sessions observation error", root)
                emit(UiState.Error(root.message ?: "Failed to load multiplayer sessions"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    init {
        viewModelScope.launch {
            repository.ensureProfileInitialized(defaultDisplayName)
        }

        physicsWorld.onRewardEarned = { _, _, _ ->
            syncProfileNow()
        }
        physicsWorld.onMissionCompleted = { mission, elapsedMs ->
            missionsDoneCount += 1L
            viewModelScope.launch {
                repository.recordMissionCompletion(mission.code, mission.title, elapsedMs, mission.rewardCash)
                syncProfileNow()
            }
        }
        physicsWorld.onAutoPresetAdjusted = { newSettings ->
            _graphicsSettings.value = newSettings
        }

        // Fast 30Hz HUD telemetry snapshot loop
        viewModelScope.launch {
            while (isActive) {
                val snap = physicsWorld.snapshotTelemetry()
                _hudTelemetry.value = snap
                if (snap.wantedLevel.toLong() > peakWantedSeen) {
                    peakWantedSeen = snap.wantedLevel.toLong()
                }
                delay(33L)
            }
        }

        // Periodic 12-second cloud save heartbeat
        viewModelScope.launch {
            while (isActive) {
                delay(12_000L)
                if (profileRestoredOnce) {
                    syncProfileNow()
                }
            }
        }
    }

    private fun restoreFromCloudProfile(profile: PlayerProfile) {
        val preset = GraphicsPreset.fromRaw(profile.graphicsPreset)
        val settings = GraphicsSettings(
            preset = preset,
            resolutionScale = profile.resolutionScale.toFloat().coerceIn(0.5f, 1.0f),
            shadowQuality = profile.shadowQuality.toInt().coerceIn(0, 2),
            drawDistance = profile.drawDistance.toFloat().coerceIn(80f, 320f),
            trafficDensity = preset.trafficCount,
            autoOptimizeFps = true,
            showPerformanceHud = true
        )
        _graphicsSettings.value = settings
        _gamertag.value = profile.gamertag
        peakWantedSeen = profile.wantedPeak
        missionsDoneCount = profile.missionsCompleted
        physicsWorld.applyProfileRestore(
            x = profile.posX.toFloat(),
            z = profile.posZ.toFloat(),
            vehicle = VehicleType.fromRaw(profile.selectedVehicle),
            colorHex = profile.vehicleColorHex,
            cashAmount = profile.cash,
            repAmount = profile.reputation,
            distanceKm = profile.distanceDrivenKm,
            settings = settings
        )
    }

    fun togglePhoneMenu() {
        _isPhoneOpen.value = !_isPhoneOpen.value
    }

    fun closePhoneMenu() {
        _isPhoneOpen.value = false
    }

    fun toggleVehicle() {
        physicsWorld.toggleVehicleMode()
    }

    fun cycleCamera() {
        _cameraMode.value = physicsWorld.cycleCameraMode()
    }

    fun selectVehicle(type: VehicleType) {
        physicsWorld.vehicleType = type
        physicsWorld.showBanner("Delivered ${type.displayName}")
        syncProfileNow()
    }

    fun selectVehicleColor(hex: String) {
        physicsWorld.vehicleColorHex = hex
        syncProfileNow()
    }

    fun applyGraphicsPreset(preset: GraphicsPreset) {
        val updated = _graphicsSettings.value.copy(
            preset = preset,
            resolutionScale = preset.resolutionScale,
            shadowQuality = preset.shadowQuality,
            drawDistance = preset.drawDistance,
            trafficDensity = preset.trafficCount
        )
        _graphicsSettings.value = updated
        physicsWorld.graphicsSettings = updated
        syncProfileNow()
    }

    fun updateGraphicsSettings(transform: (GraphicsSettings) -> GraphicsSettings) {
        val updated = transform(_graphicsSettings.value)
        _graphicsSettings.value = updated
        physicsWorld.graphicsSettings = updated
    }

    fun setTimeOfDay(tod: TimeOfDay) {
        updateGraphicsSettings { it.copy(timeOfDay = tod) }
    }

    fun startMission(mission: MissionDefinition) {
        physicsWorld.startMission(mission)
        _isPhoneOpen.value = false
    }

    fun cancelMission() {
        physicsWorld.cancelMission()
    }

    fun bribePolice() {
        if (physicsWorld.wantedLevel > 0 && physicsWorld.cash >= 500L) {
            physicsWorld.cash -= 500L
            physicsWorld.clearWanted()
            physicsWorld.showBanner("VCPD Bribed (-$500) — Heat Cleared")
            syncProfileNow()
        }
    }

    fun updateGamertag(newTag: String) {
        val clean = newTag.trim().replace(Regex("[^a-zA-Z0-9_\\- ]"), "").take(24)
        if (clean.length >= 2) {
            _gamertag.value = clean
            syncProfileNow()
        }
    }

    fun syncProfileNow() {
        viewModelScope.launch {
            _cloudSyncStatus.value = "Syncing..."
            val snap = physicsWorld.snapshotTelemetry()
            val res = repository.syncPlayerProgress(
                gamertag = _gamertag.value,
                cash = snap.cash,
                reputation = snap.reputation,
                wantedPeak = maxOf(peakWantedSeen, snap.wantedLevel.toLong()),
                selectedVehicle = physicsWorld.vehicleType,
                vehicleColorHex = physicsWorld.vehicleColorHex,
                graphics = _graphicsSettings.value,
                lastDistrict = CityWorld.getDistrict(snap.posX, snap.posZ),
                posX = snap.posX.toDouble(),
                posZ = snap.posZ.toDouble(),
                missionsCompleted = missionsDoneCount,
                distanceDrivenKm = snap.distanceDrivenKm
            )
            _cloudSyncStatus.value = if (res.isSuccess) "Synced" else "Offline / Retry"
        }
    }

    fun createMultiplayerSession(title: String, district: String) {
        viewModelScope.launch {
            _statusBanner.value = "Creating session..."
            val result = repository.createSession(
                title = title,
                district = district,
                hostGamertag = _gamertag.value
            )
            result.onSuccess { session ->
                attachToSession(session)
                _statusBanner.value = "Lobby ${session.sessionCode} live!"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Failed to create session"
            }
        }
    }

    fun joinSessionById(sessionId: String) {
        viewModelScope.launch {
            _statusBanner.value = "Joining session..."
            val result = repository.joinSessionById(sessionId)
            result.onSuccess { session ->
                attachToSession(session)
                _statusBanner.value = "Joined ${session.title}"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Could not join session"
            }
        }
    }

    fun joinSessionByCode(code: String) {
        viewModelScope.launch {
            _statusBanner.value = "Finding room $code..."
            val result = repository.joinSessionByCode(code)
            result.onSuccess { session ->
                attachToSession(session)
                _statusBanner.value = "Joined ${session.title}"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Room not found"
            }
        }
    }

    fun leaveCurrentSession() {
        val sid = _activeSessionId.value ?: return
        viewModelScope.launch {
            detachSessionObservers()
            repository.leaveSession(sid)
            _statusBanner.value = "Left multiplayer lobby"
        }
    }

    suspend fun cleanupBeforeSignOut() {
        val sid = _activeSessionId.value
        detachSessionObservers()
        if (sid != null) {
            repository.leaveSession(sid)
        }
        val snap = physicsWorld.snapshotTelemetry()
        repository.syncPlayerProgress(
            gamertag = _gamertag.value,
            cash = snap.cash,
            reputation = snap.reputation,
            wantedPeak = maxOf(peakWantedSeen, snap.wantedLevel.toLong()),
            selectedVehicle = physicsWorld.vehicleType,
            vehicleColorHex = physicsWorld.vehicleColorHex,
            graphics = _graphicsSettings.value,
            lastDistrict = CityWorld.getDistrict(snap.posX, snap.posZ),
            posX = snap.posX.toDouble(),
            posZ = snap.posZ.toDouble(),
            missionsCompleted = missionsDoneCount,
            distanceDrivenKm = snap.distanceDrivenKm
        )
    }

    private fun attachToSession(session: MultiplayerSession) {
        detachSessionObservers()
        _activeSessionId.value = session.id
        _activeSession.value = session

        sessionObserverJob = viewModelScope.launch {
            repository.observeSessionDocument(session.id)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Session doc error", fsErr ?: error)
                }
                .collect { updated ->
                    _activeSession.value = updated
                    if (updated == null || updated.status == "CLOSED") {
                        detachSessionObservers()
                        _statusBanner.value = "Session ended"
                    }
                }
        }

        playersObserverJob = viewModelScope.launch {
            repository.observeSessionPlayers(session.id, currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Players stream error", fsErr ?: error)
                }
                .collect { list ->
                    val others = list.filter { it.userId != currentUserId }
                    _remotePlayers.value = others
                    physicsWorld.remotePlayers = others
                }
        }

        presenceSyncJob = viewModelScope.launch {
            while (isActive) {
                val activeSid = _activeSessionId.value ?: break
                val members = _activeSession.value?.memberUids ?: listOf(currentUserId)
                val snap = physicsWorld.snapshotTelemetry()
                repository.syncPlayerPresence(
                    sessionId = activeSid,
                    memberUids = members,
                    gamertag = _gamertag.value,
                    vehicleType = physicsWorld.vehicleType,
                    vehicleColorHex = physicsWorld.vehicleColorHex,
                    posX = snap.posX,
                    posY = snap.posY,
                    posZ = snap.posZ,
                    headingRad = snap.headingRad,
                    speedMps = snap.speedKmh / 3.6f,
                    wantedLevel = snap.wantedLevel,
                    inVehicle = snap.inVehicle
                )
                delay(450L)
            }
        }
    }

    private fun detachSessionObservers() {
        presenceSyncJob?.cancel()
        playersObserverJob?.cancel()
        sessionObserverJob?.cancel()
        presenceSyncJob = null
        playersObserverJob = null
        sessionObserverJob = null
        _activeSessionId.value = null
        _activeSession.value = null
        _remotePlayers.value = emptyList()
        physicsWorld.remotePlayers = emptyList()
    }

    fun dismissStatusBanner() {
        _statusBanner.value = null
    }

    override fun onCleared() {
        super.onCleared()
        detachSessionObservers()
    }

    private companion object {
        const val TAG = "ViceCoastVM"
    }
}
