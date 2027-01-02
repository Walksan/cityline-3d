package com.cityline.game

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.cityline.game.audio.MusicEngine
import com.cityline.game.audio.SoundEngine
import com.cityline.game.engine.GameEngine
import com.cityline.game.i18n.AppLanguage
import com.cityline.game.model.DailyChallengeFactory
import com.cityline.game.model.GameEvent
import com.cityline.game.model.GamePhase
import com.cityline.game.model.GameSettings
import com.cityline.game.model.HudSnapshot
import com.cityline.game.model.PlayerProfile
import com.cityline.game.storage.GameStorage
import com.cityline.game.ui.AlphaPlatformSplashOverlay
import com.cityline.game.ui.City3DGLSurfaceView
import com.cityline.game.ui.CitylineUiLayer
import com.cityline.game.update.UpdateChecker
import com.cityline.game.update.UpdateUiState
import java.io.File
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {

    private lateinit var storage: GameStorage
    private lateinit var engine: GameEngine
    private lateinit var soundEngine: SoundEngine
    private lateinit var musicEngine: MusicEngine
    private var glView: City3DGLSurfaceView? = null
    private val updateExecutor = Executors.newSingleThreadExecutor()
    private val saveExecutor = Executors.newSingleThreadExecutor()
    private var pendingInstallApk: File? = null

    private var hudState by mutableStateOf(HudSnapshot())
    private var profileState by mutableStateOf(PlayerProfile())
    private var settingsState by mutableStateOf(GameSettings())
    private var languageState by mutableStateOf(AppLanguage.TR)
    private var showSplash by mutableStateOf(true)
    private var updateState by mutableStateOf(UpdateUiState())

    private fun currentEpochDay(): Long = System.currentTimeMillis() / 86_400_000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureImmersiveBars()

        storage = GameStorage(applicationContext)
        languageState = storage.language
        settingsState = storage.loadSettings()
        profileState = storage.loadProfile()

        val installedVer = UpdateChecker.getInstalledVersionName(applicationContext)
        updateState = UpdateUiState(installedVersion = installedVer)
        checkForUpdates(manual = false)

        soundEngine = SoundEngine().apply { enabled = settingsState.soundEnabled }
        musicEngine = MusicEngine(applicationContext).apply {
            applySettings(
                musicEnabled = settingsState.musicEnabled,
                musicVolume = settingsState.musicVolume,
                trackId = settingsState.selectedMusicTrackId
            )
            startIfEnabled()
        }
        engine = GameEngine().apply {
            loadProfile(profileState)
            loadGhostReplay(storage.loadGhostReplay())
            applySettings(settingsState)
            onProfileChanged = { updated ->
                runOnUiThread { profileState = updated }
                saveExecutor.execute { storage.saveProfile(updated) }
            }
            onGhostReplaySaved = { replay ->
                saveExecutor.execute { storage.saveGhostReplay(replay) }
            }
            onEvent = { event -> handleGameEvent(event) }
        }
        hudState = engine.buildHudSnapshot()

        setContent {
            val todayEpochDay = currentEpochDay()
            val todayChallenge = DailyChallengeFactory.forDay(todayEpochDay)
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        City3DGLSurfaceView(
                            context = ctx,
                            engine = engine,
                            onHudUpdated = { snap -> hudState = snap }
                        ).also { view -> glView = view }
                    }
                )

                CitylineUiLayer(
                    hud = hudState,
                    profile = profileState,
                    settings = settingsState,
                    language = languageState,
                    canClaimDailyGift = todayEpochDay > profileState.lastDailyGiftDay,
                    dailyChallenge = todayChallenge,
                    dailyChallengeCompleted = profileState.lastDailyChallengeDay >= todayChallenge.epochDay,
                    updateState = updateState,
                    onStartRun = { startCity, startUniverse ->
                        glView?.runOnEngine { engine.startNewRun(startCity, startUniverse) }
                    },
                    onStartDailyChallenge = {
                        glView?.runOnEngine { engine.startDailyChallenge(todayChallenge) }
                    },
                    onSelectUniversePreview = { universe ->
                        glView?.runOnEngine { engine.setPreviewUniverse(universe) }
                    },
                    onSavePlayerIdentity = { name, age ->
                        glView?.runOnEngine {
                            engine.updatePlayerIdentity(name, age)
                            storage.saveProfile(engine.profile)
                        }
                    },
                    onPause = {
                        glView?.runOnEngine { engine.pause() }
                    },
                    onResume = {
                        glView?.runOnEngine { engine.resume() }
                    },
                    onReturnToTitle = {
                        glView?.runOnEngine { engine.returnToTitle() }
                    },
                    onBorderTap = { idx ->
                        glView?.runOnEngine { engine.onBorderPuzzleTap(idx) }
                    },
                    onAcceptRevive = {
                        glView?.runOnEngine { engine.acceptRevive() }
                    },
                    onDeclineRevive = {
                        glView?.runOnEngine { engine.declineRevive() }
                    },
                    onPurchaseUpgrade = { upg ->
                        glView?.runOnEngine {
                            if (engine.purchaseUpgrade(upg)) {
                                soundEngine.play(GameEvent.POWERUP_COLLECTED)
                                if (settingsState.hapticsEnabled) vibrate(18L, 110)
                            }
                        }
                    },
                    onSelectOrBuyCraft = { craft ->
                        glView?.runOnEngine {
                            if (engine.selectOrPurchaseCraft(craft)) {
                                soundEngine.play(GameEvent.PUZZLE_TAP)
                                if (settingsState.hapticsEnabled) vibrate(14L, 90)
                            }
                        }
                    },
                    onPreviewPaint = { paint ->
                        glView?.runOnEngine { engine.setHangarPreviewPaint(paint) }
                    },
                    onSelectOrBuyPaint = { paint ->
                        glView?.runOnEngine {
                            if (engine.selectOrPurchasePaint(paint)) {
                                soundEngine.play(GameEvent.PUZZLE_TAP)
                                if (settingsState.hapticsEnabled) vibrate(14L, 90)
                            }
                        }
                    },
                    onPreviewGlow = { glow ->
                        glView?.runOnEngine { engine.setHangarPreviewGlow(glow) }
                    },
                    onSelectOrBuyGlow = { glow ->
                        glView?.runOnEngine {
                            if (engine.selectOrPurchaseThrusterGlow(glow)) {
                                soundEngine.play(GameEvent.PUZZLE_TAP)
                                if (settingsState.hapticsEnabled) vibrate(14L, 90)
                            }
                        }
                    },
                    onClaimDailyGift = {
                        val today = currentEpochDay()
                        glView?.runOnEngine {
                            if (engine.claimDailyGift(today)) {
                                soundEngine.play(GameEvent.POWERUP_COLLECTED)
                                if (settingsState.hapticsEnabled) vibrate(24L, 130)
                            }
                        }
                    },
                    onHangarVisibilityChanged = { active, craft ->
                        glView?.runOnEngine { engine.setHangarShowcase(active, craft) }
                    },
                    onPreviewCraft = { craft ->
                        glView?.runOnEngine { engine.setHangarPreviewCraft(craft) }
                    },
                    onSpinHangar = { deltaDeg ->
                        glView?.queueEvent { engine.spinHangarByDegrees(deltaDeg) }
                    },
                    onClaimAchievement = { id ->
                        glView?.runOnEngine { engine.claimAchievement(id) }
                    },
                    onSettingsChanged = { updated ->
                        settingsState = updated
                        storage.saveSettings(updated)
                        soundEngine.enabled = updated.soundEnabled
                        musicEngine.applySettings(
                            musicEnabled = updated.musicEnabled,
                            musicVolume = updated.musicVolume,
                            trackId = updated.selectedMusicTrackId
                        )
                        glView?.runOnEngine { engine.applySettings(updated) }
                    },
                    onLanguageSelected = { lang ->
                        languageState = lang
                        storage.language = lang
                    },
                    onStartUpdateDownload = { startUpdateDownload() },
                    onDismissUpdate = { updateState = updateState.copy(dismissed = true) },
                    onManualCheckUpdates = { checkForUpdates(manual = true) }
                )

                if (showSplash) {
                    AlphaPlatformSplashOverlay(
                        onFinished = { showSplash = false }
                    )
                }
            }
        }
    }

    private fun checkForUpdates(manual: Boolean) {
        val installedVer = updateState.installedVersion
        if (installedVer.isBlank()) return
        if (manual) {
            updateState = updateState.copy(checking = true, upToDateNotice = false, downloadFailed = false)
        }
        updateExecutor.execute {
            val found = runCatching { UpdateChecker.checkLatestRelease(installedVer) }.getOrNull()
            runOnUiThread {
                updateState = if (found != null) {
                    updateState.copy(
                        available = found,
                        checking = false,
                        dismissed = false,
                        upToDateNotice = false,
                        downloadFailed = false
                    )
                } else {
                    updateState.copy(
                        checking = false,
                        upToDateNotice = manual
                    )
                }
            }
        }
    }

    private fun startUpdateDownload() {
        val release = updateState.available ?: return
        if (updateState.downloading) return
        updateState = updateState.copy(
            downloading = true,
            downloadProgress = 0.02f,
            downloadFailed = false,
            needsInstallPermission = false
        )
        updateExecutor.execute {
            val downloaded = runCatching {
                UpdateChecker.downloadApk(
                    context = applicationContext,
                    apkUrl = release.apkUrl,
                    expectedBytes = release.apkSizeBytes,
                    onProgress = { prog ->
                        runOnUiThread {
                            updateState = updateState.copy(downloadProgress = prog)
                        }
                    }
                )
            }.getOrNull()

            runOnUiThread {
                if (downloaded == null) {
                    updateState = updateState.copy(downloading = false, downloadFailed = true)
                    return@runOnUiThread
                }
                updateState = updateState.copy(downloading = false, downloadProgress = 1f)
                // Flush all records & profile synchronously to both stores before installer stops the app!
                engine.flushActiveRunHighScore()
                storage.saveProfile(engine.profile)
                val launched = runCatching { UpdateChecker.launchApkInstall(this, downloaded) }.getOrDefault(false)
                if (!launched) {
                    pendingInstallApk = downloaded
                    updateState = updateState.copy(needsInstallPermission = true)
                }
            }
        }
    }

    private fun handleGameEvent(event: GameEvent) {
        soundEngine.play(event)
        if (settingsState.hapticsEnabled) {
            when (event) {
                GameEvent.JUMP, GameEvent.SLIDE, GameEvent.PUZZLE_TAP -> vibrate(12L, 65)
                GameEvent.CLOSE_CALL, GameEvent.POWERUP_COLLECTED, GameEvent.RANDOM_EVENT_START,
                GameEvent.RAMP_LAUNCH, GameEvent.SKY_RING_PASSED -> vibrate(18L, 110)
                GameEvent.ZONE_CHANGED -> vibrate(18L, 105)
                GameEvent.PUZZLE_SUCCESS, GameEvent.CITY_TRANSITION,
                GameEvent.MISSION_SET_COMPLETE, GameEvent.RANDOM_EVENT_CLEAR,
                GameEvent.BOSS_ESCAPED, GameEvent.ACHIEVEMENT_CLAIMED -> vibrate(28L, 155)
                GameEvent.BOSS_LOCK_FIRE -> vibrate(22L, 130)
                GameEvent.OBSTACLE_SMASH -> vibrate(26L, 165)
                GameEvent.CRASH_BOUNCE -> vibrate(34L, 185)
                GameEvent.DISASTER_EARTHQUAKE -> vibrate(85L, 215)
                GameEvent.BUILDING_COLLAPSE -> vibrate(55L, 195)
                GameEvent.DISASTER_FLOOD -> vibrate(40L, 140)
                GameEvent.WATER_SPLASH -> vibrate(20L, 120)
                GameEvent.BUILDING_CRACK -> vibrate(24L, 145)
                GameEvent.RUBBLE_VAULT -> vibrate(22L, 135)
                GameEvent.UNIVERSE_SHIFT -> vibrate(65L, 210)
                GameEvent.SHIELD_BREAK, GameEvent.PUZZLE_FAIL, GameEvent.CRASH_OFFER_REVIVE -> vibrate(48L, 210)
                GameEvent.GAME_OVER -> vibrate(75L, 240)
                else -> Unit
            }
        }
    }

    private fun vibrate(durationMs: Long, amplitude: Int) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            }
        }
    }

    private fun configureImmersiveBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.navigationBars())
    }

    override fun onResume() {
        super.onResume()
        soundEngine.onResume()
        musicEngine.onResume()
        glView?.onResume()
        val pending = pendingInstallApk
        if (pending != null && pending.exists() && packageManager.canRequestPackageInstalls()) {
            pendingInstallApk = null
            updateState = updateState.copy(needsInstallPermission = false)
            engine.flushActiveRunHighScore()
            storage.saveProfile(engine.profile)
            runCatching { UpdateChecker.launchApkInstall(this, pending) }
        }
    }

    override fun onPause() {
        super.onPause()
        soundEngine.onPause()
        musicEngine.onPause()
        engine.flushActiveRunHighScore()
        storage.saveProfile(engine.profile)
        if (engine.phase == GamePhase.PLAYING) {
            glView?.runOnEngine { engine.pause() }
        }
        glView?.onPause()
    }

    override fun onStop() {
        super.onStop()
        engine.flushActiveRunHighScore()
        storage.saveProfile(engine.profile)
    }

    override fun onDestroy() {
        super.onDestroy()
        storage.saveProfile(engine.profile)
        updateExecutor.shutdownNow()
        saveExecutor.shutdownNow()
        glView?.releaseGl()
        soundEngine.release()
        musicEngine.release()
    }
}
