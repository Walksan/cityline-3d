package com.cityline.game.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cityline.game.i18n.AppLanguage
import com.cityline.game.i18n.GameStrings
import com.cityline.game.i18n.LocalizedText
import com.cityline.game.model.AchievementId
import com.cityline.game.model.ActivePowerUpStatus
import com.cityline.game.model.ActiveRandomEvent
import com.cityline.game.model.CalloutKind
import com.cityline.game.model.CameraMode
import com.cityline.game.model.CityId
import com.cityline.game.model.CraftPaintPreset
import com.cityline.game.model.DailyChallengeSpec
import com.cityline.game.model.DistrictZone
import com.cityline.game.model.GamePhase
import com.cityline.game.model.GameSettings
import com.cityline.game.model.GraphicsQuality
import com.cityline.game.model.HoverCraftModel
import com.cityline.game.model.HudSnapshot
import com.cityline.game.model.PlayerProfile
import com.cityline.game.model.PowerUpType
import com.cityline.game.model.RandomEventType
import com.cityline.game.model.ThrusterGlowPreset
import com.cityline.game.model.UniverseId
import com.cityline.game.model.UpgradeId
import com.cityline.game.puzzle.ActiveBorderPuzzle
import com.cityline.game.puzzle.ActiveTransitGate
import com.cityline.game.puzzle.BorderPuzzleType
import com.cityline.game.puzzle.TransitGateKind
import com.cityline.game.update.UpdateUiState
import kotlin.math.roundToInt

private val PaperCream = Color(0xFFFAF6EE)
private val PaperSurface = Color(0xFFF0E9DC)
private val InkNavy = Color(0xFF182638)
private val InkMuted = Color(0xFF5D6D7E)
private val SignalAmber = Color(0xFFFFB703)
private val SignalAmberDark = Color(0xFFD49200)
private val CoralAction = Color(0xFFE6513B)
private val EmeraldOk = Color(0xFF1F9D68)
private val EmeraldOkDark = Color(0xFF14724A)
private val SkyShield = Color(0xFF0096C7)
private val PortalViolet = Color(0xFF7C3AED)
private val TransitBadgeBg = Color(0xE8162333)

private enum class HomeSheet { NONE, HANGAR, MISSIONS, TROPHIES, SETTINGS }

@Composable
fun CitylineUiLayer(
    hud: HudSnapshot,
    profile: PlayerProfile,
    settings: GameSettings,
    language: AppLanguage,
    canClaimDailyGift: Boolean,
    dailyChallenge: DailyChallengeSpec,
    dailyChallengeCompleted: Boolean,
    updateState: UpdateUiState,
    onStartRun: (CityId?, UniverseId) -> Unit,
    onStartDailyChallenge: () -> Unit,
    onSelectUniversePreview: (UniverseId) -> Unit,
    onSavePlayerIdentity: (String, Int) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onReturnToTitle: () -> Unit,
    onBorderTap: (Int) -> Unit,
    onAcceptRevive: () -> Unit,
    onDeclineRevive: () -> Unit,
    onPurchaseUpgrade: (UpgradeId) -> Unit,
    onSelectOrBuyCraft: (HoverCraftModel) -> Unit,
    onPreviewPaint: (CraftPaintPreset) -> Unit,
    onSelectOrBuyPaint: (CraftPaintPreset) -> Unit,
    onPreviewGlow: (ThrusterGlowPreset) -> Unit,
    onSelectOrBuyGlow: (ThrusterGlowPreset) -> Unit,
    onClaimDailyGift: () -> Unit,
    onHangarVisibilityChanged: (Boolean, HoverCraftModel) -> Unit,
    onPreviewCraft: (HoverCraftModel) -> Unit,
    onSpinHangar: (Float) -> Unit,
    onClaimAchievement: (AchievementId) -> Unit,
    onSettingsChanged: (GameSettings) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onStartUpdateDownload: () -> Unit,
    onDismissUpdate: () -> Unit,
    onManualCheckUpdates: () -> Unit
) {
    val copy = GameStrings.of(language)
    var openSheet by remember { mutableStateOf(HomeSheet.NONE) }
    var chosenStartCity by remember { mutableStateOf<CityId?>(null) }
    var chosenUniverse by remember { mutableStateOf(UniverseId.EARTH) }
    var editingProfile by remember { mutableStateOf(false) }

    // Keep native C++20 3D Hangar Turntable Camera synced cleanly with Hangar modal state
    val hangarLive = hud.phase == GamePhase.TITLE && openSheet == HomeSheet.HANGAR && profile.onboardingCompleted && !editingProfile
    LaunchedEffect(hangarLive) {
        onHangarVisibilityChanged(hangarLive, profile.selectedCraft)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Active 3D gameplay HUD + projected HD 3D gantry signs
        if (hud.phase == GamePhase.PLAYING || hud.phase == GamePhase.BORDER_PUZZLE) {
            InGameHud(
                hud = hud,
                settings = settings,
                copy = copy,
                onPause = onPause
            )
        }

        // Title screen over live 3D hover-craft gliding down the avenue (Earth or Block Universe!)
        AnimatedVisibility(
            visible = hud.phase == GamePhase.TITLE && openSheet != HomeSheet.HANGAR,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            TitleScreenOverlay(
                profile = profile,
                copy = copy,
                language = language,
                canClaimDailyGift = canClaimDailyGift,
                dailyChallenge = dailyChallenge,
                dailyChallengeCompleted = dailyChallengeCompleted,
                selectedUniverse = chosenUniverse,
                onSelectUniverse = { uni ->
                    chosenUniverse = uni
                    onSelectUniversePreview(uni)
                },
                selectedStartCity = chosenStartCity,
                onSelectStartCity = { city ->
                    chosenStartCity = if (chosenStartCity == city) null else city
                },
                onStartRun = {
                    openSheet = HomeSheet.NONE
                    onStartRun(chosenStartCity, chosenUniverse)
                },
                onStartDailyChallenge = {
                    openSheet = HomeSheet.NONE
                    onStartDailyChallenge()
                },
                onOpenHangar = { openSheet = HomeSheet.HANGAR },
                onOpenMissions = { openSheet = HomeSheet.MISSIONS },
                onOpenTrophies = { openSheet = HomeSheet.TROPHIES },
                onOpenSettings = { openSheet = HomeSheet.SETTINGS },
                onClaimDailyGift = onClaimDailyGift,
                onLanguageSelected = onLanguageSelected
            )
        }

        // City Border Checkpoint Puzzle
        AnimatedVisibility(
            visible = hud.phase == GamePhase.BORDER_PUZZLE && hud.activeBorderPuzzle != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            hud.activeBorderPuzzle?.let { puzzle ->
                BorderPuzzleModal(puzzle = puzzle, copy = copy, onTapIndex = onBorderTap)
            }
        }

        // Revive Offer (fades in smoothly after the 0.9s slow-motion 3D physics crash cam!)
        AnimatedVisibility(
            visible = hud.phase == GamePhase.REVIVE_OFFER && hud.crashUiReady,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            ReviveModal(hud = hud, copy = copy, onAccept = onAcceptRevive, onDecline = onDeclineRevive)
        }

        // Pause Modal (with full quick Settings access!)
        AnimatedVisibility(
            visible = hud.phase == GamePhase.PAUSED,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            PauseModal(
                copy = copy,
                settings = settings,
                language = language,
                onResume = onResume,
                onRetry = { onStartRun(chosenStartCity, chosenUniverse) },
                onHome = onReturnToTitle,
                onSettingsChanged = onSettingsChanged,
                onLanguageSelected = onLanguageSelected
            )
        }

        // Game Over Boarding-Pass Debrief (fades in after 3D physics crash cam)
        AnimatedVisibility(
            visible = hud.phase == GamePhase.GAME_OVER && hud.crashUiReady,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            GameOverModal(
                hud = hud,
                copy = copy,
                onRetry = { onStartRun(chosenStartCity, chosenUniverse) },
                onOpenHangar = {
                    onReturnToTitle()
                    openSheet = HomeSheet.HANGAR
                },
                onHome = onReturnToTitle
            )
        }

        // Home Modals: 3D Hangar / Missions / Trophies / Settings
        if (hud.phase == GamePhase.TITLE) {
            when (openSheet) {
                HomeSheet.HANGAR -> HangarModal(
                    profile = profile,
                    copy = copy,
                    onPurchaseUpgrade = onPurchaseUpgrade,
                    onSelectOrBuyCraft = onSelectOrBuyCraft,
                    onPreviewCraft = onPreviewCraft,
                    onPreviewPaint = onPreviewPaint,
                    onSelectOrBuyPaint = onSelectOrBuyPaint,
                    onPreviewGlow = onPreviewGlow,
                    onSelectOrBuyGlow = onSelectOrBuyGlow,
                    onSpinHangar = onSpinHangar,
                    onClose = { openSheet = HomeSheet.NONE }
                )
                HomeSheet.MISSIONS -> MissionsModal(
                    profile = profile,
                    language = language,
                    copy = copy,
                    onClose = { openSheet = HomeSheet.NONE }
                )
                HomeSheet.TROPHIES -> TrophiesModal(
                    profile = profile,
                    copy = copy,
                    onClaimAchievement = onClaimAchievement,
                    onClose = { openSheet = HomeSheet.NONE }
                )
                HomeSheet.SETTINGS -> SettingsModal(
                    profile = profile,
                    copy = copy,
                    settings = settings,
                    language = language,
                    updateState = updateState,
                    onSettingsChanged = onSettingsChanged,
                    onLanguageSelected = onLanguageSelected,
                    onManualCheckUpdates = onManualCheckUpdates,
                    onEditProfile = {
                        openSheet = HomeSheet.NONE
                        editingProfile = true
                    },
                    onClose = { openSheet = HomeSheet.NONE }
                )
                HomeSheet.NONE -> Unit
            }

            // First-launch Pilot Onboarding (Age 1-60 + Name/Nickname) or Profile Edit
            if (!profile.onboardingCompleted || editingProfile) {
                PilotOnboardingModal(
                    initialName = profile.playerName,
                    initialAge = if (profile.playerAge in 1..60) profile.playerAge else 18,
                    canDismiss = profile.onboardingCompleted && editingProfile,
                    copy = copy,
                    language = language,
                    onLanguageSelected = onLanguageSelected,
                    onComplete = { name, age ->
                        onSavePlayerIdentity(name, age)
                        editingProfile = false
                    },
                    onCancel = { editingProfile = false }
                )
            } else {
                val release = updateState.available
                if (release != null && !updateState.dismissed) {
                    UpdateAvailableModal(
                        copy = copy,
                        updateState = updateState,
                        onUpdateNow = onStartUpdateDownload,
                        onLater = onDismissUpdate
                    )
                }
            }
        }
    }
}

@Composable
private fun TitleScreenOverlay(
    profile: PlayerProfile,
    copy: LocalizedText,
    language: AppLanguage,
    canClaimDailyGift: Boolean,
    dailyChallenge: DailyChallengeSpec,
    dailyChallengeCompleted: Boolean,
    selectedUniverse: UniverseId,
    onSelectUniverse: (UniverseId) -> Unit,
    selectedStartCity: CityId?,
    onSelectStartCity: (CityId) -> Unit,
    onStartRun: () -> Unit,
    onStartDailyChallenge: () -> Unit,
    onOpenHangar: () -> Unit,
    onOpenMissions: () -> Unit,
    onOpenTrophies: () -> Unit,
    onOpenSettings: () -> Unit,
    onClaimDailyGift: () -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit
) {
    val claimableCount = profile.claimableAchievementCount()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color(0x68121D2D),
                    0.44f to Color(0x12121D2D),
                    1f to Color(0x9E121D2D)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        // Top status bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                CoinPill(amount = profile.walletCoins)
                FuelPill(amount = profile.fuelCells, unit = copy.fuelUnit)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(CoralAction)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text("×${profile.baseMultiplier}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                LanguagePills(selected = language, onSelect = onLanguageSelected)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PaperCream)
                        .clickable(onClick = onOpenSettings)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(copy.settings, color = InkNavy, fontWeight = FontWeight.Black, fontSize = 10.sp)
                }
            }
        }

        // Hero Transit Badge + Interactive City Selector Strip
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 68.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .shadow(10.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(InkNavy)
                    .border(2.5.dp, SignalAmber, RoundedCornerShape(16.dp))
                    .padding(horizontal = 24.dp, vertical = 11.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "CITYLINE",
                        style = TextStyle(fontWeight = FontWeight.Black, fontSize = 34.sp, letterSpacing = 4.sp, color = Color.White)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SignalAmber)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("3D", color = InkNavy, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(PaperCream.copy(alpha = 0.94f))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(copy.subtitle, color = InkNavy, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, letterSpacing = 1.4.sp)
            }
            Spacer(Modifier.height(10.dp))

            // Multiverse Switcher Pill: Earth World Tour vs 16x16 Block Universe (live 3D preview!)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(TransitBadgeBg)
                    .border(1.5.dp, if (selectedUniverse == UniverseId.BLOCK_WORLD) PortalViolet else SignalAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                UniverseId.entries.forEach { uni ->
                    val active = selectedUniverse == uni
                    val pillBg = when {
                        !active -> Color.Transparent
                        uni == UniverseId.BLOCK_WORLD -> PortalViolet
                        else -> SignalAmber
                    }
                    val pillFg = when {
                        !active -> Color.White.copy(alpha = 0.78f)
                        uni == UniverseId.BLOCK_WORLD -> Color.White
                        else -> InkNavy
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(pillBg)
                            .clickable { onSelectUniverse(uni) }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = copy.universeNames[uni].orEmpty(),
                            color = pillFg,
                            fontWeight = FontWeight.Black,
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(7.dp))

            if (selectedUniverse == UniverseId.EARTH) {
                // Tappable city starting route pills (all 7 cities, horizontally scrollable on narrow screens)
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(12.dp))
                        .background(TransitBadgeBg)
                        .padding(horizontal = 5.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    CityId.entries.forEach { city ->
                        val picked = selectedStartCity == city
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (picked) SignalAmber else Color.Transparent)
                                .clickable { onSelectStartCity(city) }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = city.code,
                                color = if (picked) InkNavy else Color.White.copy(alpha = 0.8f),
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PortalViolet.copy(alpha = 0.88f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = copy.blockRealmTagline,
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 9.sp,
                        letterSpacing = 1.0.sp
                    )
                }
            }

            // Daily Bonus Claim Button when available!
            if (canClaimDailyGift) {
                Spacer(Modifier.height(12.dp))
                TactileButton(
                    label = copy.dailyGift,
                    bgColor = EmeraldOk,
                    lipColor = EmeraldOkDark,
                    textColor = Color.White,
                    fontSize = 12,
                    onClick = onClaimDailyGift,
                    modifier = Modifier.height(40.dp).width(196.dp)
                )
            }
        }

        // Bottom Arcade Control Deck
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (profile.playerName.isNotBlank() || profile.highScore > 0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TransitBadgeBg)
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (profile.playerName.isNotBlank()) {
                        SmallStatChip(
                            label = if (profile.playerAge > 0) "${profile.playerAge} ${copy.onboardingAgeUnit}" else copy.pilotProfileLabel,
                            value = profile.playerName
                        )
                    }
                    if (profile.highScore > 0) {
                        SmallStatChip(copy.best, profile.highScore.toString())
                        SmallStatChip(copy.distance, "${profile.bestDistanceMeters} m")
                    }
                }
            }

            // Deterministic Daily Route Challenge Banner
            val challengeTargetName = if (dailyChallenge.universe == UniverseId.BLOCK_WORLD) {
                copy.universeNames[UniverseId.BLOCK_WORLD].orEmpty()
            } else {
                copy.cityNames[dailyChallenge.startCity].orEmpty()
            }
            val challengeEventName = copy.eventNames[dailyChallenge.featuredEvent].orEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(InkNavy)
                    .border(
                        width = 1.5.dp,
                        color = if (dailyChallengeCompleted) EmeraldOk else SignalAmber,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable(onClick = onStartDailyChallenge)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = copy.dailyRouteTitle,
                        color = if (dailyChallengeCompleted) EmeraldOk else SignalAmber,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        letterSpacing = 1.0.sp
                    )
                    Text(
                        text = "$challengeTargetName  ·  $challengeEventName  ·  ${dailyChallenge.targetDistanceMeters} m",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (dailyChallengeCompleted) EmeraldOk else SignalAmber)
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (dailyChallengeCompleted) copy.dailyRouteDone else "+${dailyChallenge.rewardCoins}",
                        color = if (dailyChallengeCompleted) Color.White else InkNavy,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TactileButton(
                    label = copy.shop,
                    bgColor = PaperCream,
                    lipColor = Color(0xFFC9BEA8),
                    textColor = InkNavy,
                    fontSize = 12,
                    onClick = onOpenHangar,
                    modifier = Modifier.weight(1f).height(48.dp)
                )
                TactileButton(
                    label = "${copy.missions} (${profile.missions.count { it.completed }}/3)",
                    bgColor = PaperCream,
                    lipColor = Color(0xFFC9BEA8),
                    textColor = InkNavy,
                    fontSize = 11,
                    onClick = onOpenMissions,
                    modifier = Modifier.weight(1.15f).height(48.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    TactileButton(
                        label = copy.trophies,
                        bgColor = PaperCream,
                        lipColor = Color(0xFFC9BEA8),
                        textColor = InkNavy,
                        fontSize = 12,
                        onClick = onOpenTrophies,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    )
                    if (claimableCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 4.dp, y = (-5).dp)
                                .clip(CircleShape)
                                .background(CoralAction)
                                .border(1.5.dp, PaperCream, CircleShape)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("+$claimableCount", color = Color.White, fontWeight = FontWeight.Black, fontSize = 9.sp)
                        }
                    }
                }
            }

            TactileButton(
                label = copy.play,
                bgColor = SignalAmber,
                lipColor = SignalAmberDark,
                textColor = InkNavy,
                fontSize = 18,
                onClick = onStartRun,
                modifier = Modifier.fillMaxWidth().height(58.dp)
            )
        }
    }
}

@Composable
private fun InGameHud(
    hud: HudSnapshot,
    settings: GameSettings,
    copy: LocalizedText,
    onPause: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val pxW = constraints.maxWidth.toFloat()
        val pxH = constraints.maxHeight.toFloat()

        // Razor-sharp HD projected 3D Highway Gate Signboards locked onto the OpenGL gantry!
        if (hud.phase == GamePhase.PLAYING && hud.projectedGateSigns.isNotEmpty()) {
            hud.projectedGateSigns.forEach { sign ->
                if (sign.normX in 0.04f..0.96f && sign.normY in 0.14f..0.82f) {
                    val boxSizeDp = (46f * sign.scale).coerceIn(26f, 64f).dp
                    val halfPx = (46f * sign.scale * 0.5f * (pxW / 390f))
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (sign.normX * pxW - halfPx).roundToInt(),
                                    (sign.normY * pxH - halfPx).roundToInt()
                                )
                            }
                            .size(boxSizeDp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(InkNavy.copy(alpha = 0.92f))
                            .border(2.dp, SignalAmber, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (sign.symbol != null) {
                            TransitSymbolIcon(
                                symbol = sign.symbol,
                                color = Color.White,
                                modifier = Modifier.size(boxSizeDp * 0.62f),
                                strokeWidthPx = 4f
                            )
                        } else {
                            Text(
                                text = sign.label,
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = (16f * sign.scale).coerceIn(11f, 24f).sp
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Top bar: Score, Multiplier, Coins, Shield, Pause
            Row(
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(TransitBadgeBg)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = hud.score.toString().padStart(5, '0'),
                            style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Black, fontFeatureSettings = "tnum", color = Color.White)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (hud.effectiveMultiplier > hud.missionSetLevel) SkyShield else SignalAmber)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("×${hud.effectiveMultiplier}", color = InkNavy, fontWeight = FontWeight.Black, fontSize = 11.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        CoinPill(amount = hud.runCoins)
                        FuelPill(amount = hud.fuelCells, unit = copy.fuelUnit)
                    }
                    if (hud.ghostActive) {
                        val ahead = hud.ghostDeltaMeters >= 0
                        val sign = if (ahead) "+" else ""
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (ahead) Color(0xD90E7490) else Color(0xD91A263A))
                                .border(1.dp, if (ahead) Color(0xFF38BDF8) else SignalAmber, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "${copy.ghostRivalLabel}  $sign${hud.ghostDeltaMeters}m",
                                color = if (ahead) Color(0xFFE0F7FF) else SignalAmber,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp
                            )
                        }
                    }
                    if (hud.dailyChallengeActive && hud.dailyChallengeTargetMeters > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (hud.dailyChallengeCompleted) EmeraldOk else TransitBadgeBg)
                                .border(1.dp, if (hud.dailyChallengeCompleted) Color.White else SignalAmber, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (hud.dailyChallengeCompleted) {
                                    "${copy.dailyRouteTitle}: ${copy.dailyRouteDone}"
                                } else {
                                    "${copy.dailyRouteTitle}  ${hud.distanceMeters}/${hud.dailyChallengeTargetMeters}m"
                                },
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (hud.shieldCount > 0) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(SkyShield)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PowerUpBadgeIcon(PowerUpType.SHIELD, Modifier.size(16.dp))
                            Text(hud.shieldCount.toString(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PaperCream)
                            .border(2.dp, InkNavy.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                            .clickable(onClick = onPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.width(4.dp).height(14.dp).clip(RoundedCornerShape(2.dp)).background(InkNavy))
                            Box(Modifier.width(4.dp).height(14.dp).clip(RoundedCornerShape(2.dp)).background(InkNavy))
                        }
                    }
                }
            }

            // Dynamic City Route Strip (Earth) or Active Dimension Pill (Block Universe) + District Zone Badge
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (hud.currentUniverse == UniverseId.BLOCK_WORLD) Color(0xE83B1966) else TransitBadgeBg)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (hud.currentUniverse == UniverseId.BLOCK_WORLD) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(7.dp).background(Color(0xFF22E58A)))
                        Text(
                            text = copy.universeNames[UniverseId.BLOCK_WORLD].orEmpty(),
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 10.sp,
                            letterSpacing = 1.0.sp
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(copy.cityNames[hud.currentCity].orEmpty(), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp)
                        Box(Modifier.width(60.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))) {
                            Box(Modifier.fillMaxWidth(hud.cityLegProgress).height(5.dp).clip(CircleShape).background(SignalAmber))
                        }
                        Text(copy.cityNames[hud.nextCity].orEmpty(), color = SignalAmber, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    }
                }
                val zoneDotCol = when (hud.currentZone) {
                    DistrictZone.BRIDGE -> SkyShield
                    DistrictZone.TUNNEL -> Color(0xFF94A3B8)
                    DistrictZone.HARBOR -> CoralAction
                    DistrictZone.PARK -> EmeraldOk
                    DistrictZone.BAZAAR -> SignalAmber
                    DistrictZone.DOWNTOWN -> Color.White
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(zoneDotCol))
                    Text(
                        text = copy.zoneNames[hud.currentZone].orEmpty(),
                        color = Color.White.copy(alpha = 0.84f),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 8.sp,
                        letterSpacing = 1.1.sp
                    )
                }
            }

            // Active Random Street Event Banner (Storm / Cargo Drone / Rush Convoy / Blackout / Tailwind / Roadwork)
            val activeEvent = hud.activeRandomEvent
            if (activeEvent != null && hud.phase == GamePhase.PLAYING) {
                RandomEventBanner(
                    event = activeEvent,
                    copy = copy,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 106.dp)
                )
            }

            // Overhead Highway Split Gate Clue Board
            val transitGate = hud.activeTransitGate
            if (transitGate != null && hud.phase == GamePhase.PLAYING) {
                TransitGateClueSign(
                    gate = transitGate,
                    copy = copy,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (activeEvent != null) 158.dp else 108.dp)
                )
            }

            // Active Power-Up Timers on Left Edge
            if (hud.activePowerUps.isNotEmpty() && hud.phase == GamePhase.PLAYING) {
                Column(
                    modifier = Modifier.align(Alignment.CenterStart).padding(bottom = 76.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    hud.activePowerUps.forEach { PowerUpTimerPill(it, copy) }
                }
            }

            // Callout Banner
            val cKind = hud.calloutKind
            if (cKind != null && hud.phase == GamePhase.PLAYING) {
                val text = when (cKind) {
                    CalloutKind.POWERUP_PICKED -> {
                        val pu = runCatching { PowerUpType.valueOf(hud.calloutValue) }.getOrNull()
                        pu?.let { copy.powerUpShort[it] }.orEmpty()
                    }
                    CalloutKind.EVENT_STARTED -> {
                        val ev = runCatching { RandomEventType.valueOf(hud.calloutValue) }.getOrNull()
                        ev?.let { "${copy.eventNames[it]} · ${copy.eventBadges[it]}" }.orEmpty()
                    }
                    CalloutKind.ZONE_ENTERED -> {
                        val z = runCatching { DistrictZone.valueOf(hud.calloutValue) }.getOrNull()
                        val zName = z?.let { copy.zoneNames[it] } ?: hud.calloutValue
                        "${copy.callouts[cKind]} · $zName"
                    }
                    CalloutKind.CITY_ARRIVED -> {
                        val city = CityId.entries.firstOrNull { it.code == hud.calloutValue }
                        val cityName = city?.let { copy.cityNames[it] } ?: hud.calloutValue
                        "${copy.callouts[cKind]} · $cityName"
                    }
                    CalloutKind.UNIVERSE_SHIFT -> {
                        val uni = runCatching { UniverseId.valueOf(hud.calloutValue) }.getOrNull()
                        val uName = uni?.let { copy.universeNames[it] } ?: hud.calloutValue
                        "${copy.callouts[cKind]} · $uName"
                    }
                    else -> {
                        val base = copy.callouts[cKind].orEmpty()
                        if (hud.calloutValue.isNotEmpty()) "$base  ${hud.calloutValue}" else base
                    }
                }
                if (text.isNotEmpty()) {
                    val calloutBg = when (cKind) {
                        CalloutKind.RAMP_LAUNCH -> SkyShield
                        CalloutKind.UNIVERSE_SHIFT -> PortalViolet
                        CalloutKind.BOSS_ESCAPED, CalloutKind.ZONE_ENTERED, CalloutKind.RUBBLE_VAULT -> EmeraldOk
                        CalloutKind.EVENT_STARTED -> when (hud.calloutValue) {
                            RandomEventType.DRONE_PURSUIT.name, RandomEventType.EARTHQUAKE.name -> CoralAction
                            RandomEventType.FLASH_FLOOD.name -> Color(0xFF0284C7)
                            else -> SignalAmber
                        }
                        else -> SignalAmber
                    }
                    val calloutFg = when (cKind) {
                        CalloutKind.RAMP_LAUNCH, CalloutKind.UNIVERSE_SHIFT,
                        CalloutKind.BOSS_ESCAPED, CalloutKind.ZONE_ENTERED, CalloutKind.RUBBLE_VAULT -> Color.White
                        CalloutKind.EVENT_STARTED -> when (hud.calloutValue) {
                            RandomEventType.DRONE_PURSUIT.name,
                            RandomEventType.EARTHQUAKE.name,
                            RandomEventType.FLASH_FLOOD.name -> Color.White
                            else -> InkNavy
                        }
                        else -> InkNavy
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = if (transitGate != null || activeEvent != null) 210.dp else 116.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(calloutBg)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(text, color = calloutFg, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 0.8.sp)
                    }
                }
            }

            // Live Speedometer & FPS Telemetry Pill (toggled in Settings!)
            if (settings.showTelemetry && hud.phase == GamePhase.PLAYING) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TransitBadgeBg.copy(alpha = 0.8f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${hud.speedKmh} km/h",
                        style = TextStyle(color = SignalAmber, fontWeight = FontWeight.Black, fontSize = 11.sp, fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "${hud.fps} FPS",
                        style = TextStyle(color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.Bold, fontSize = 10.sp, fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "C++20",
                        style = TextStyle(color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 9.sp)
                    )
                }
            }

            // First-run Gesture Helper Pill
            val hintText = when {
                hud.showSlideHint -> copy.slideHint
                hud.showJumpHint -> copy.jumpHint
                hud.showSteerHint -> copy.steerHint
                else -> null
            }
            if (hintText != null && hud.phase == GamePhase.PLAYING) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PaperCream.copy(alpha = 0.94f))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(hintText, color = InkNavy, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun RandomEventBanner(
    event: ActiveRandomEvent,
    copy: LocalizedText,
    modifier: Modifier = Modifier
) {
    val isBoss = event.type == RandomEventType.DRONE_PURSUIT
    val isQuake = event.type == RandomEventType.EARTHQUAKE
    val isFlood = event.type == RandomEventType.FLASH_FLOOD
    val bgCol = when {
        isBoss -> InkNavy
        isQuake -> Color(0xFF991B1B)
        isFlood -> Color(0xFF0369A1)
        else -> CoralAction
    }
    val borderCol = when {
        isBoss -> Color(0xFFFF2A3C)
        isQuake -> SignalAmber
        isFlood -> Color(0xFF38BDF8)
        else -> Color.Transparent
    }
    val accentCol = when {
        isBoss -> Color(0xFFFF2A3C)
        isQuake -> SignalAmber
        isFlood -> Color(0xFF38BDF8)
        else -> SignalAmber
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgCol)
            .border(
                width = if (isBoss || isQuake || isFlood) 2.dp else 0.dp,
                color = borderCol,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = copy.eventNames[event.type].orEmpty(),
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 11.sp,
                letterSpacing = 1.sp
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isBoss) Color(0xFFFF2A3C) else InkNavy)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = copy.eventBadges[event.type].orEmpty(),
                    color = if (isBoss) Color.White else accentCol,
                    fontWeight = FontWeight.Black,
                    fontSize = 9.sp
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.width(150.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
            Box(Modifier.fillMaxWidth(event.fraction).height(4.dp).clip(CircleShape).background(accentCol))
        }
    }
}

@Composable
private fun PowerUpTimerPill(status: ActivePowerUpStatus, copy: LocalizedText) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TransitBadgeBg)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PowerUpBadgeIcon(status.type, Modifier.size(22.dp))
        Column {
            Text(copy.powerUpShort[status.type].orEmpty(), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 9.sp)
            Spacer(Modifier.height(3.dp))
            Box(Modifier.width(52.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) {
                Box(Modifier.fillMaxWidth(status.fraction).height(5.dp).clip(CircleShape).background(SignalAmber))
            }
        }
    }
}

@Composable
private fun TransitGateClueSign(gate: ActiveTransitGate, copy: LocalizedText, modifier: Modifier = Modifier) {
    val label = when (gate.kind) {
        TransitGateKind.MATCH_SYMBOL -> copy.transitMatchSymbol
        TransitGateKind.SOLVE_PLATFORM -> copy.transitSolvePlatform
        TransitGateKind.PICK_HIGHEST -> copy.transitPickHighest
        TransitGateKind.PICK_LOWEST -> copy.transitPickLowest
    }
    Column(
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(InkNavy)
            .border(2.5.dp, SignalAmber, RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = SignalAmber, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, letterSpacing = 1.1.sp)
        Spacer(Modifier.height(4.dp))
        if (gate.clueSymbol != null) {
            TransitSymbolIcon(gate.clueSymbol, Color.White, Modifier.size(30.dp), strokeWidthPx = 4.6f)
        } else {
            Text(gate.clueExpression, color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp)
        }
    }
}

@Composable
private fun BorderPuzzleModal(puzzle: ActiveBorderPuzzle, copy: LocalizedText, onTapIndex: (Int) -> Unit) {
    val nextCityName = copy.cityNames[puzzle.nextCity].orEmpty()
    val headerBg = if (puzzle.errorFlashTimer > 0f) CoralAction else InkNavy

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99121B28))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = {})
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(14.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(PaperCream),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().background(headerBg).padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("${copy.nextStopLabel} · $nextCityName", color = SignalAmber, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(3.dp))
                Text(copy.borderGateTitle, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))) {
                    Box(Modifier.fillMaxWidth(puzzle.timeFraction).height(6.dp).clip(CircleShape).background(if (puzzle.timeFraction < 0.28f) CoralAction else SignalAmber))
                }
            }

            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when (puzzle.type) {
                    BorderPuzzleType.ROUTE_SWITCHES -> {
                        Text(copy.switchPrompt, color = InkNavy, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(18.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            puzzle.switchRotations.forEachIndexed { idx, rot ->
                                val aligned = rot == 0
                                Box(
                                    modifier = Modifier
                                        .size(86.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (aligned) Color(0xFFD9F3E7) else PaperSurface)
                                        .border(2.dp, if (aligned) EmeraldOk else Color(0xFFCBC1AF), RoundedCornerShape(16.dp))
                                        .clickable { onTapIndex(idx) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    RouteSwitchDialIcon(rot, aligned, Modifier.size(64.dp))
                                }
                            }
                        }
                    }
                    BorderPuzzleType.FARE_BALANCE -> {
                        Text(copy.farePrompt, color = InkMuted, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(InkNavy).padding(horizontal = 24.dp, vertical = 8.dp)) {
                            Text(puzzle.fareTarget.toString(), color = SignalAmber, fontWeight = FontWeight.Black, fontSize = 32.sp)
                        }
                        Spacer(Modifier.height(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (r in 0..1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    for (c in 0..1) {
                                        val idx = r * 2 + c
                                        val selected = idx in puzzle.fareSelectedIndices
                                        TactileButton(
                                            label = puzzle.fareOptions[idx].toString(),
                                            bgColor = if (selected) SignalAmber else PaperSurface,
                                            lipColor = if (selected) SignalAmberDark else Color(0xFFC5BAA8),
                                            textColor = InkNavy,
                                            fontSize = 22,
                                            onClick = { onTapIndex(idx) },
                                            modifier = Modifier.size(width = 118.dp, height = 58.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    BorderPuzzleType.SIGNAL_CODE -> {
                        Text(copy.signalPrompt, color = InkMuted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (puzzle.isPreviewingSignal) SignalAmber else EmeraldOk)
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (puzzle.isPreviewingSignal) copy.signalWatch else copy.signalTap,
                                color = if (puzzle.isPreviewingSignal) InkNavy else Color.White,
                                fontWeight = FontWeight.Black, fontSize = 11.sp
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (r in 0..1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    for (c in 0..1) {
                                        val idx = r * 2 + c
                                        val lit = puzzle.activePreviewTileIndex == idx
                                        Box(
                                            modifier = Modifier
                                                .size(90.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(if (lit) SignalAmber else InkNavy)
                                                .border(2.dp, if (lit) Color.White else Color(0xFF2D425C), RoundedCornerShape(16.dp))
                                                .clickable(enabled = !puzzle.isPreviewingSignal) { onTapIndex(idx) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            TransitSymbolIcon(puzzle.signalSymbols[idx], if (lit) InkNavy else Color.White, Modifier.size(44.dp), 5f)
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
}

@Composable
private fun HangarModal(
    profile: PlayerProfile,
    copy: LocalizedText,
    onPurchaseUpgrade: (UpgradeId) -> Unit,
    onSelectOrBuyCraft: (HoverCraftModel) -> Unit,
    onPreviewCraft: (HoverCraftModel) -> Unit,
    onPreviewPaint: (CraftPaintPreset) -> Unit,
    onSelectOrBuyPaint: (CraftPaintPreset) -> Unit,
    onPreviewGlow: (ThrusterGlowPreset) -> Unit,
    onSelectOrBuyGlow: (ThrusterGlowPreset) -> Unit,
    onSpinHangar: (Float) -> Unit,
    onClose: () -> Unit
) {
    var tab by remember { mutableStateOf(1) } // 1 = 3D Hover-Crafts, 2 = Paint & Glow Studio, 0 = Systems/Upgrades
    var previewCraft by remember { mutableStateOf(profile.selectedCraft) }
    var previewPaint by remember { mutableStateOf(profile.selectedPaint) }
    var previewGlow by remember { mutableStateOf(profile.selectedThrusterGlow) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Sleek floating top bar (leaves the live 3D C++20 turntable completely visible!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(InkNavy)
                    .border(2.dp, SignalAmber, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(copy.shop, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 1.3.sp)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(SignalAmber)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text("3D", color = InkNavy, fontWeight = FontWeight.Black, fontSize = 10.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CoinPill(amount = profile.walletCoins)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PaperCream)
                        .border(1.5.dp, InkNavy.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(copy.close, color = InkNavy, fontWeight = FontWeight.Black, fontSize = 11.sp)
                }
            }
        }

        // Open transparent 3D turntable drag-zone! Dragging left/right rotates the real 3D PBR Hover-Craft 360 degrees!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        onSpinHangar(dragAmount * 0.52f)
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(TransitBadgeBg)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "◄  ${copy.dragToSpin3d}  ►",
                    color = SignalAmber,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.9.sp
                )
            }
        }

        // Compact Warm-Cream Bottom Deck
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(18.dp, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(PaperCream)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TactileButton(
                    label = copy.craftsTab,
                    bgColor = if (tab == 1) SignalAmber else PaperSurface,
                    lipColor = if (tab == 1) SignalAmberDark else Color(0xFFC5BAA8),
                    textColor = InkNavy,
                    fontSize = 11,
                    onClick = { tab = 1 },
                    modifier = Modifier.weight(1f).height(40.dp)
                )
                TactileButton(
                    label = copy.paintTab,
                    bgColor = if (tab == 2) SignalAmber else PaperSurface,
                    lipColor = if (tab == 2) SignalAmberDark else Color(0xFFC5BAA8),
                    textColor = InkNavy,
                    fontSize = 11,
                    onClick = { tab = 2 },
                    modifier = Modifier.weight(0.95f).height(40.dp)
                )
                TactileButton(
                    label = copy.upgradesTab,
                    bgColor = if (tab == 0) SignalAmber else PaperSurface,
                    lipColor = if (tab == 0) SignalAmberDark else Color(0xFFC5BAA8),
                    textColor = InkNavy,
                    fontSize = 11,
                    onClick = { tab = 0 },
                    modifier = Modifier.weight(1f).height(40.dp)
                )
            }

            if (tab == 1) {
                // 4-Craft horizontal live switcher chips
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HoverCraftModel.entries.forEach { craft ->
                        val isPreview = previewCraft == craft
                        val isEquipped = profile.selectedCraft == craft
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isPreview) InkNavy else PaperSurface)
                                .border(
                                    width = 2.dp,
                                    color = when {
                                        isPreview -> SignalAmber
                                        isEquipped -> EmeraldOk
                                        else -> Color.Transparent
                                    },
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    previewCraft = craft
                                    onPreviewCraft(craft)
                                }
                                .padding(vertical = 7.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            HoverCraftPreview(craft, Modifier.size(44.dp))
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = craft.id.uppercase(),
                                color = if (isPreview) SignalAmber else InkNavy,
                                fontWeight = FontWeight.Black,
                                fontSize = 9.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Selected 3D Preview Spec Card + Action Button
                val owned = previewCraft in profile.unlockedCrafts
                val active = profile.selectedCraft == previewCraft
                val canBuy = !owned && profile.walletCoins >= previewCraft.cost

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PaperSurface)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = copy.craftNames[previewCraft].orEmpty(),
                            color = InkNavy,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = copy.craftDescs[previewCraft].orEmpty(),
                            color = InkMuted,
                            fontSize = 11.sp,
                            lineHeight = 14.sp
                        )
                    }
                    TactileButton(
                        label = when {
                            active -> copy.equipped
                            owned -> copy.equip
                            else -> "${previewCraft.cost}"
                        },
                        bgColor = when {
                            active -> SignalAmber
                            owned -> InkNavy
                            canBuy -> EmeraldOk
                            else -> Color(0xFFC5BAA8)
                        },
                        lipColor = when {
                            active -> SignalAmberDark
                            owned -> Color(0xFF0E1722)
                            canBuy -> EmeraldOkDark
                            else -> Color(0xFFA69B89)
                        },
                        textColor = if (active) InkNavy else Color.White,
                        fontSize = 12,
                        enabled = owned || canBuy,
                        onClick = { onSelectOrBuyCraft(previewCraft) },
                        modifier = Modifier.width(102.dp).height(44.dp)
                    )
                }
            } else if (tab == 2) {
                // Live 3D Hull Paint & Thruster Glow Studio!
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Hull Paint Swatch Strip
                    val paintOwned = previewPaint in profile.unlockedPaints
                    val paintEquipped = profile.selectedPaint == previewPaint
                    val canBuyPaint = !paintOwned && !previewPaint.achievementOnly && profile.walletCoins >= previewPaint.cost
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PaperSurface)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(copy.paintBodyLabel, color = InkNavy, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 0.8.sp)
                            TactileButton(
                                label = when {
                                    paintEquipped -> copy.equipped
                                    paintOwned -> copy.equip
                                    previewPaint.achievementOnly -> "${previewPaint.requiredDistanceMeters}m"
                                    else -> "${previewPaint.cost}"
                                },
                                bgColor = when {
                                    paintEquipped -> SignalAmber
                                    paintOwned -> InkNavy
                                    previewPaint.achievementOnly -> PortalViolet
                                    canBuyPaint -> EmeraldOk
                                    else -> Color(0xFFC5BAA8)
                                },
                                lipColor = when {
                                    paintEquipped -> SignalAmberDark
                                    paintOwned -> Color(0xFF0E1722)
                                    previewPaint.achievementOnly -> Color(0xFF4C1D95)
                                    canBuyPaint -> EmeraldOkDark
                                    else -> Color(0xFFA69B89)
                                },
                                textColor = if (paintEquipped) InkNavy else Color.White,
                                fontSize = 10,
                                enabled = paintOwned || canBuyPaint,
                                onClick = { onSelectOrBuyPaint(previewPaint) },
                                modifier = Modifier.width(86.dp).height(30.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CraftPaintPreset.entries.forEach { paint ->
                                val isSel = previewPaint == paint
                                val isEq = profile.selectedPaint == paint
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(paint.swatchHex))
                                        .border(
                                            width = if (isSel) 3.dp else if (isEq) 2.dp else 1.dp,
                                            color = when {
                                                isSel -> InkNavy
                                                isEq -> EmeraldOk
                                                paint.achievementOnly -> PortalViolet
                                                else -> Color(0x6616263A)
                                            },
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            previewPaint = paint
                                            onPreviewPaint(paint)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (paint !in profile.unlockedPaints) {
                                        Text(
                                            text = if (paint.achievementOnly) "${paint.requiredDistanceMeters / 1000}k" else "${paint.cost}",
                                            color = InkNavy,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 8.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Thruster & Repulsor Glow Swatch Strip
                    val glowOwned = previewGlow in profile.unlockedThrusterGlows
                    val glowEquipped = profile.selectedThrusterGlow == previewGlow
                    val canBuyGlow = !glowOwned && !previewGlow.achievementOnly && profile.walletCoins >= previewGlow.cost
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PaperSurface)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(copy.thrusterGlowLabel, color = InkNavy, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 0.8.sp)
                            TactileButton(
                                label = when {
                                    glowEquipped -> copy.equipped
                                    glowOwned -> copy.equip
                                    previewGlow.achievementOnly -> "${previewGlow.requiredDistanceMeters}m"
                                    else -> "${previewGlow.cost}"
                                },
                                bgColor = when {
                                    glowEquipped -> SignalAmber
                                    glowOwned -> InkNavy
                                    previewGlow.achievementOnly -> PortalViolet
                                    canBuyGlow -> EmeraldOk
                                    else -> Color(0xFFC5BAA8)
                                },
                                lipColor = when {
                                    glowEquipped -> SignalAmberDark
                                    glowOwned -> Color(0xFF0E1722)
                                    previewGlow.achievementOnly -> Color(0xFF4C1D95)
                                    canBuyGlow -> EmeraldOkDark
                                    else -> Color(0xFFA69B89)
                                },
                                textColor = if (glowEquipped) InkNavy else Color.White,
                                fontSize = 10,
                                enabled = glowOwned || canBuyGlow,
                                onClick = { onSelectOrBuyGlow(previewGlow) },
                                modifier = Modifier.width(86.dp).height(30.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThrusterGlowPreset.entries.forEach { glow ->
                                val isSel = previewGlow == glow
                                val isEq = profile.selectedThrusterGlow == glow
                                val swatchColor = Color(glow.resolveFor(previewCraft))
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(InkNavy)
                                        .border(
                                            width = if (isSel) 3.dp else if (isEq) 2.dp else 1.5.dp,
                                            color = if (isSel) SignalAmber else if (glow.achievementOnly && glow !in profile.unlockedThrusterGlows) PortalViolet else swatchColor,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            previewGlow = glow
                                            onPreviewGlow(glow)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Compact scrollable Systems Upgrades list
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UpgradeId.entries.forEach { upg ->
                        val level = profile.upgrades[upg] ?: 1
                        val maxed = level >= upg.maxLevel
                        val cost = upg.costForNextLevel(level)
                        val canBuy = !maxed && profile.walletCoins >= cost
                        val iconType = when (upg) {
                            UpgradeId.MAGNET -> PowerUpType.MAGNET
                            UpgradeId.SPRING_BOOTS -> PowerUpType.SPRING_BOOTS
                            UpgradeId.SCORE_2X -> PowerUpType.SCORE_2X
                            UpgradeId.SHIELD -> PowerUpType.SHIELD
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(PaperSurface)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PowerUpBadgeIcon(iconType, Modifier.size(34.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(copy.upgradeNames[upg].orEmpty(), color = InkNavy, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                Text(copy.upgradeDescs[upg].orEmpty(), color = InkMuted, fontSize = 10.sp, lineHeight = 13.sp)
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (i in 1..upg.maxLevel) {
                                        Box(Modifier.width(16.dp).height(5.dp).clip(CircleShape).background(if (i <= level) EmeraldOk else Color(0xFFCBC1AF)))
                                    }
                                }
                            }
                            TactileButton(
                                label = if (maxed) copy.maxLevel else "$cost",
                                bgColor = if (maxed) Color(0xFFCBD5E1) else if (canBuy) EmeraldOk else Color(0xFFC5BAA8),
                                lipColor = if (maxed) Color(0xFF94A3B8) else if (canBuy) EmeraldOkDark else Color(0xFFA69B89),
                                textColor = if (maxed) InkNavy else Color.White,
                                fontSize = 12,
                                enabled = canBuy,
                                onClick = { onPurchaseUpgrade(upg) },
                                modifier = Modifier.width(68.dp).height(38.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrophiesModal(
    profile: PlayerProfile,
    copy: LocalizedText,
    onClaimAchievement: (AchievementId) -> Unit,
    onClose: () -> Unit
) {
    var tab by remember { mutableStateOf(0) } // 0 = Achievements, 1 = Top-5 Local Records
    val claimableCount = profile.claimableAchievementCount()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA6121B28))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(16.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(PaperCream)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().background(InkNavy).padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(copy.trophies, color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp, letterSpacing = 1.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FuelPill(amount = profile.fuelCells, unit = copy.fuelUnit)
                    CoinPill(amount = profile.walletCoins)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TactileButton(
                    label = if (claimableCount > 0) "${copy.achievementsTab} (+$claimableCount)" else copy.achievementsTab,
                    bgColor = if (tab == 0) SignalAmber else PaperSurface,
                    lipColor = if (tab == 0) SignalAmberDark else Color(0xFFC5BAA8),
                    textColor = InkNavy,
                    fontSize = 11,
                    onClick = { tab = 0 },
                    modifier = Modifier.weight(1f).height(40.dp)
                )
                TactileButton(
                    label = copy.recordsTab,
                    bgColor = if (tab == 1) SignalAmber else PaperSurface,
                    lipColor = if (tab == 1) SignalAmberDark else Color(0xFFC5BAA8),
                    textColor = InkNavy,
                    fontSize = 11,
                    onClick = { tab = 1 },
                    modifier = Modifier.weight(1f).height(40.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 380.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (tab == 0) {
                    AchievementId.entries.forEach { ach ->
                        val prog = profile.achievementProgress(ach)
                        val unlocked = profile.isAchievementUnlocked(ach)
                        val claimed = ach in profile.claimedAchievements
                        val canClaim = unlocked && !claimed
                        val frac = (prog.toFloat() / ach.target.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val specialItemLabel = copy.achievementSpecialItems[ach]

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (claimed) Color(0xFFD9F3E7) else PaperSurface)
                                .border(
                                    width = if (canClaim) 2.dp else if (specialItemLabel != null) 1.dp else 0.dp,
                                    color = if (canClaim) EmeraldOk else if (specialItemLabel != null) PortalViolet.copy(alpha = 0.45f) else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = copy.achievementNames[ach].orEmpty(),
                                        color = InkNavy,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(InkNavy)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text("+${ach.rewardCoins}", color = SignalAmber, fontWeight = FontWeight.Black, fontSize = 9.sp)
                                    }
                                    if (ach.rewardFuel > 0) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(EmeraldOk)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text("+${ach.rewardFuel} ${copy.fuelUnit}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 8.sp)
                                        }
                                    }
                                }
                                if (specialItemLabel != null) {
                                    Spacer(Modifier.height(3.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(PortalViolet)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "${copy.specialRewardTag}: $specialItemLabel",
                                            color = Color.White,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 9.sp
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(copy.achievementDescs[ach].orEmpty(), color = InkMuted, fontSize = 11.sp, lineHeight = 13.sp)
                                Spacer(Modifier.height(6.dp))
                                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.08f))) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(frac)
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(if (unlocked) EmeraldOk else SignalAmber)
                                    )
                                }
                            }

                            TactileButton(
                                label = when {
                                    claimed -> copy.claimed
                                    canClaim -> copy.claimReward
                                    else -> "$prog/${ach.target}"
                                },
                                bgColor = when {
                                    canClaim -> EmeraldOk
                                    claimed -> Color(0xFFB7E4CE)
                                    else -> Color(0xFFD6CEC0)
                                },
                                lipColor = when {
                                    canClaim -> EmeraldOkDark
                                    claimed -> Color(0xFF8CCFB0)
                                    else -> Color(0xFFB8AFA0)
                                },
                                textColor = if (canClaim) Color.White else InkNavy,
                                fontSize = 10,
                                enabled = canClaim,
                                onClick = { onClaimAchievement(ach) },
                                modifier = Modifier.width(74.dp).height(38.dp)
                            )
                        }
                    }
                } else {
                    if (profile.topRuns.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = copy.noRecordsYet,
                                color = InkMuted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        profile.topRuns.forEachIndexed { idx, rec ->
                            val rankBg = when (idx) {
                                0 -> SignalAmber
                                1 -> Color(0xFFCBD5E1)
                                2 -> Color(0xFFD99B66)
                                else -> InkNavy
                            }
                            val rankFg = if (idx < 3) InkNavy else Color.White
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(PaperSurface)
                                    .border(
                                        width = if (idx == 0) 2.dp else 0.dp,
                                        color = if (idx == 0) SignalAmber else Color.Transparent,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(rankBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("#${idx + 1}", color = rankFg, fontWeight = FontWeight.Black, fontSize = 13.sp)
                                }
                                HoverCraftPreview(rec.craft, Modifier.size(36.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.score.toString(),
                                        style = TextStyle(color = InkNavy, fontWeight = FontWeight.Black, fontSize = 18.sp, fontFeatureSettings = "tnum")
                                    )
                                    Text(
                                        text = "${rec.distanceMeters} m  ·  ${rec.citiesVisited} ${copy.citiesLabel}",
                                        color = InkMuted,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    text = rec.craft.id.uppercase(),
                                    color = InkNavy.copy(alpha = 0.7f),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }

            TactileButton(
                label = copy.close,
                bgColor = InkNavy,
                lipColor = Color(0xFF0D1622),
                textColor = Color.White,
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp).height(46.dp)
            )
        }
    }
}

@Composable
private fun SettingsModal(
    profile: PlayerProfile,
    copy: LocalizedText,
    settings: GameSettings,
    language: AppLanguage,
    updateState: UpdateUiState,
    onSettingsChanged: (GameSettings) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onManualCheckUpdates: () -> Unit,
    onEditProfile: () -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA6121B28))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(16.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(PaperCream)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().background(InkNavy).padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(copy.settings, color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp, letterSpacing = 1.5.sp)
                LanguagePills(selected = language, onSelect = onLanguageSelected)
            }

            // Pilot Profile Identity Row (Name / Nickname + Age)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PaperSurface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = copy.pilotProfileLabel,
                        color = InkMuted,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = if (profile.playerName.isNotBlank()) {
                            "${profile.playerName}  ·  ${profile.playerAge} ${copy.onboardingAgeUnit}"
                        } else {
                            "—"
                        },
                        color = InkNavy,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp
                    )
                }
                TactileButton(
                    label = copy.editProfile,
                    bgColor = InkNavy,
                    lipColor = Color(0xFF0D1622),
                    textColor = Color.White,
                    fontSize = 10,
                    onClick = onEditProfile,
                    modifier = Modifier.height(34.dp)
                )
            }

            SettingsControlsBlock(
                copy = copy,
                settings = settings,
                onSettingsChanged = onSettingsChanged,
                modifier = Modifier.padding(16.dp)
            )

            // Version & Manual Update Check Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PaperSurface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "v${updateState.installedVersion.substringBefore('-')}",
                        color = InkNavy,
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp
                    )
                    if (updateState.upToDateNotice) {
                        Text(
                            text = copy.upToDate,
                            color = EmeraldOk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
                TactileButton(
                    label = if (updateState.checking) "..." else copy.checkForUpdates,
                    bgColor = SignalAmber,
                    lipColor = SignalAmberDark,
                    textColor = InkNavy,
                    fontSize = 10,
                    onClick = { if (!updateState.checking) onManualCheckUpdates() },
                    modifier = Modifier.height(34.dp)
                )
            }

            TactileButton(
                label = copy.close,
                bgColor = InkNavy,
                lipColor = Color(0xFF0D1622),
                textColor = Color.White,
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(48.dp)
            )
        }
    }
}

/**
 * First-launch 2-Step Pilot Onboarding Modal:
 * Step 1: Selectable Age Picker (1 to 60 years old via slider, -/+ steppers & scrollable 1..60 chips)
 * Step 2: Name / Nickname Entry with quick-pick pilot callsigns & validation!
 */
@Composable
private fun PilotOnboardingModal(
    initialName: String,
    initialAge: Int,
    canDismiss: Boolean,
    copy: LocalizedText,
    language: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
    onComplete: (String, Int) -> Unit,
    onCancel: () -> Unit
) {
    var step by remember { mutableStateOf(0) } // 0 = Age (1..60), 1 = Name / Nickname
    var selectedAge by remember { mutableStateOf(initialAge.coerceIn(1, 60)) }
    var nameInput by remember { mutableStateOf(initialName) }
    val trimmedName = nameInput.trim()
    val nameValid = trimmedName.length >= 2

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC8101824))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(20.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(PaperCream)
                .verticalScroll(rememberScrollState())
        ) {
            // Header with Step Pill + Language Switcher
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(InkNavy)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(SignalAmber)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${step + 1} / 2",
                            color = InkNavy,
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp
                        )
                    }
                    LanguagePills(selected = language, onSelect = onLanguageSelected)
                }
                Text(
                    text = copy.onboardingWelcomeTitle,
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    letterSpacing = 1.2.sp
                )
            }

            if (step == 0) {
                // === STEP 1: SELECTABLE AGE (1 - 60) ===
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = copy.onboardingAgeStepTitle,
                        color = InkNavy,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        letterSpacing = 0.8.sp
                    )

                    // Big central age readout flanked by crisp - / + buttons
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        TactileButton(
                            label = "-",
                            bgColor = PaperSurface,
                            lipColor = Color(0xFFC5BAA8),
                            textColor = InkNavy,
                            fontSize = 22,
                            enabled = selectedAge > 1,
                            onClick = { if (selectedAge > 1) selectedAge-- },
                            modifier = Modifier.size(52.dp)
                        )
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(InkNavy)
                                .border(2.5.dp, SignalAmber, RoundedCornerShape(16.dp))
                                .padding(horizontal = 26.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = selectedAge.toString(),
                                style = TextStyle(
                                    color = SignalAmber,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 38.sp,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                            Text(
                                text = copy.onboardingAgeUnit,
                                color = Color.White.copy(alpha = 0.8f),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp,
                                letterSpacing = 1.4.sp
                            )
                        }
                        TactileButton(
                            label = "+",
                            bgColor = PaperSurface,
                            lipColor = Color(0xFFC5BAA8),
                            textColor = InkNavy,
                            fontSize = 22,
                            enabled = selectedAge < 60,
                            onClick = { if (selectedAge < 60) selectedAge++ },
                            modifier = Modifier.size(52.dp)
                        )
                    }

                    // Smooth 1..60 Slider
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Slider(
                            value = selectedAge.toFloat(),
                            onValueChange = { selectedAge = it.roundToInt().coerceIn(1, 60) },
                            valueRange = 1f..60f,
                            steps = 58,
                            colors = SliderDefaults.colors(
                                thumbColor = SignalAmber,
                                activeTrackColor = InkNavy,
                                inactiveTrackColor = PaperSurface
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("1", color = InkMuted, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text("15", color = InkMuted, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text("30", color = InkMuted, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text("45", color = InkMuted, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text("60", color = InkMuted, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    // Horizontally scrollable numbered chips for all ages 1..60
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (ageVal in 1..60) {
                            val picked = selectedAge == ageVal
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (picked) SignalAmber else PaperSurface)
                                    .border(
                                        width = 1.dp,
                                        color = if (picked) SignalAmberDark else Color.Transparent,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedAge = ageVal }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = ageVal.toString(),
                                    color = InkNavy,
                                    fontWeight = if (picked) FontWeight.Black else FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    TactileButton(
                        label = copy.onboardingContinue,
                        bgColor = SignalAmber,
                        lipColor = SignalAmberDark,
                        textColor = InkNavy,
                        fontSize = 15,
                        onClick = { step = 1 },
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    )
                    if (canDismiss) {
                        TactileButton(
                            label = copy.close,
                            bgColor = PaperSurface,
                            lipColor = Color(0xFFC5BAA8),
                            textColor = InkNavy,
                            fontSize = 13,
                            onClick = onCancel,
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        )
                    }
                }
            } else {
                // === STEP 2: NAME / NICKNAME ENTRY ===
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = copy.onboardingNameStepTitle,
                            color = InkNavy,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            letterSpacing = 0.8.sp
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(InkNavy)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "$selectedAge ${copy.onboardingAgeUnit}",
                                color = SignalAmber,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp
                            )
                        }
                    }

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { raw ->
                            val clean = raw.replace("\n", "").take(18)
                            nameInput = clean
                        },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = copy.onboardingNamePlaceholder,
                                color = InkMuted,
                                fontSize = 14.sp
                            )
                        },
                        textStyle = TextStyle(
                            color = InkNavy,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SignalAmberDark,
                            unfocusedBorderColor = InkNavy.copy(alpha = 0.30f),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            cursorColor = InkNavy
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!nameValid) {
                        Text(
                            text = copy.onboardingNameHint,
                            color = InkMuted,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.Start)
                        )
                    }

                    // Quick-pick pilot nickname chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("ALPHA", "NOVA", "TURBO", "VORTEX", "SKYLINE").forEach { suggestion ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PaperSurface)
                                    .clickable { nameInput = suggestion }
                                    .padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = suggestion,
                                    color = InkNavy,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TactileButton(
                            label = copy.onboardingBack,
                            bgColor = PaperSurface,
                            lipColor = Color(0xFFC5BAA8),
                            textColor = InkNavy,
                            fontSize = 13,
                            onClick = { step = 0 },
                            modifier = Modifier.weight(0.42f).height(52.dp)
                        )
                        TactileButton(
                            label = copy.onboardingStart,
                            bgColor = if (nameValid) EmeraldOk else Color(0xFFBDC3C7),
                            lipColor = if (nameValid) EmeraldOkDark else Color(0xFF95A5A6),
                            textColor = Color.White,
                            fontSize = 14,
                            enabled = nameValid,
                            onClick = {
                                if (nameValid) onComplete(trimmedName, selectedAge)
                            },
                            modifier = Modifier.weight(0.58f).height(52.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateAvailableModal(
    copy: LocalizedText,
    updateState: UpdateUiState,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit
) {
    val release = updateState.available ?: return
    val currentShort = updateState.installedVersion.substringBefore('-').ifBlank { "?" }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8121B28))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(18.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(PaperCream)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(InkNavy)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = copy.updateAvailableTitle,
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    letterSpacing = 1.2.sp
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SignalAmber)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = release.tagName,
                        color = InkNavy,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp
                    )
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PaperSurface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "v$currentShort  →  ${release.tagName}",
                        color = InkNavy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                    if (release.sizeMbLabel.isNotEmpty()) {
                        Text(
                            text = release.sizeMbLabel,
                            color = InkMuted,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }

                if (release.releaseNotes.isNotBlank()) {
                    Text(
                        text = release.releaseNotes,
                        color = InkNavy.copy(alpha = 0.86f),
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        maxLines = 5
                    )
                }

                if (updateState.downloading) {
                    val pct = (updateState.downloadProgress * 100f).roundToInt().coerceIn(0, 100)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(copy.updateDownloading, color = InkNavy, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("$pct%", color = CoralAction, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(PaperSurface)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(updateState.downloadProgress.coerceIn(0.02f, 1f))
                                    .height(8.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldOk)
                            )
                        }
                    }
                } else {
                    if (updateState.needsInstallPermission) {
                        Text(
                            text = copy.updateInstallPermHint,
                            color = CoralAction,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                    if (updateState.downloadFailed) {
                        Text(
                            text = copy.updateFailed,
                            color = CoralAction,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TactileButton(
                            label = copy.updateLater,
                            bgColor = PaperSurface,
                            lipColor = Color(0xFFC5BAA8),
                            textColor = InkNavy,
                            onClick = onLater,
                            modifier = Modifier.weight(0.9f).height(46.dp)
                        )
                        TactileButton(
                            label = copy.updateNow,
                            bgColor = EmeraldOk,
                            lipColor = EmeraldOkDark,
                            textColor = Color.White,
                            onClick = onUpdateNow,
                            modifier = Modifier.weight(1.3f).height(46.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsControlsBlock(
    copy: LocalizedText,
    settings: GameSettings,
    onSettingsChanged: (GameSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 3D Graphics Quality selector
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperSurface).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(copy.graphicsLabel, color = InkNavy, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GraphicsQuality.entries.forEach { q ->
                    val sel = settings.graphicsQuality == q
                    TactileButton(
                        label = copy.qualityNames[q].orEmpty(),
                        bgColor = if (sel) SignalAmber else PaperCream,
                        lipColor = if (sel) SignalAmberDark else Color(0xFFC5BAA8),
                        textColor = InkNavy,
                        fontSize = 11,
                        onClick = { onSettingsChanged(settings.copy(graphicsQuality = q)) },
                        modifier = Modifier.weight(1f).height(36.dp)
                    )
                }
            }
        }

        // Camera View selector
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperSurface).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(copy.cameraLabel, color = InkNavy, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CameraMode.entries.forEach { m ->
                    val sel = settings.cameraMode == m
                    TactileButton(
                        label = copy.cameraNames[m].orEmpty(),
                        bgColor = if (sel) SignalAmber else PaperCream,
                        lipColor = if (sel) SignalAmberDark else Color(0xFFC5BAA8),
                        textColor = InkNavy,
                        fontSize = 11,
                        onClick = { onSettingsChanged(settings.copy(cameraMode = m)) },
                        modifier = Modifier.weight(1f).height(36.dp)
                    )
                }
            }
        }

        // Steering Sensitivity Slider
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperSurface).padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(copy.sensitivityLabel, color = InkNavy, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("${String.format("%.1f", settings.steeringSensitivity)}×", color = CoralAction, fontWeight = FontWeight.Black, fontSize = 12.sp)
            }
            Slider(
                value = settings.steeringSensitivity,
                onValueChange = { v -> onSettingsChanged(settings.copy(steeringSensitivity = v)) },
                valueRange = 0.6f..1.8f,
                colors = SliderDefaults.colors(thumbColor = InkNavy, activeTrackColor = SignalAmber)
            )
        }

        SettingToggleRow(copy.telemetryLabel, if (settings.showTelemetry) copy.on else copy.off, settings.showTelemetry) {
            onSettingsChanged(settings.copy(showTelemetry = !settings.showTelemetry))
        }
        SettingToggleRow(copy.ghostToggleLabel, if (settings.ghostEnabled) copy.on else copy.off, settings.ghostEnabled) {
            onSettingsChanged(settings.copy(ghostEnabled = !settings.ghostEnabled))
        }

        // Music Audio Settings Card (top: Music List button, bottom: Volume slider + On/Off toggle)
        var showMusicList by remember { mutableStateOf(false) }
        val musicContext = androidx.compose.ui.platform.LocalContext.current
        val activeTrackMeta = remember(settings.selectedMusicTrackId) {
            com.cityline.game.audio.MusicCatalog.byId(settings.selectedMusicTrackId)?.let { track ->
                com.cityline.game.audio.MusicCatalog.readTrackMeta(musicContext, track)
            }
        }
        val activeTrackLabel = when {
            activeTrackMeta == null -> copy.musicAutoPlaylist
            !activeTrackMeta.artist.isNullOrBlank() -> "${activeTrackMeta.title} — ${activeTrackMeta.artist}"
            else -> activeTrackMeta.title
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(PaperSurface)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = copy.musicAudioSettingsTitle,
                color = InkNavy,
                fontWeight = FontWeight.Black,
                fontSize = 11.sp,
                letterSpacing = 0.8.sp
            )

            // Top button: Music List
            TactileButton(
                label = "${copy.musicListButton}  ·  $activeTrackLabel",
                bgColor = InkNavy,
                lipColor = Color(0xFF0D1622),
                textColor = Color.White,
                fontSize = 11,
                onClick = { showMusicList = true },
                modifier = Modifier.fillMaxWidth().height(40.dp)
            )

            // Bottom control: Volume level slider + On/Off toggle button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PaperCream)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = copy.musicVolumeLabel,
                        color = InkNavy,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    Text(
                        text = if (settings.musicEnabled) "${(settings.musicVolume * 100f).toInt()}%" else copy.off,
                        color = if (settings.musicEnabled) CoralAction else InkMuted,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp
                    )
                }
                Slider(
                    value = settings.musicVolume,
                    onValueChange = { v ->
                        onSettingsChanged(settings.copy(musicVolume = v.coerceIn(0f, 1f), musicEnabled = v > 0.01f))
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = InkNavy, activeTrackColor = SignalAmber)
                )
                TactileButton(
                    label = "${copy.musicVolumeLabel}: ${if (settings.musicEnabled) copy.on else copy.off}",
                    bgColor = if (settings.musicEnabled) SignalAmber else Color(0xFFD9D1C3),
                    lipColor = if (settings.musicEnabled) SignalAmberDark else Color(0xFFB5AC9E),
                    textColor = InkNavy,
                    fontSize = 11,
                    onClick = { onSettingsChanged(settings.copy(musicEnabled = !settings.musicEnabled)) },
                    modifier = Modifier.fillMaxWidth().height(36.dp)
                )
            }
        }

        if (showMusicList) {
            MusicListModal(
                copy = copy,
                selectedTrackId = settings.selectedMusicTrackId,
                onSelectTrack = { trackId ->
                    onSettingsChanged(settings.copy(selectedMusicTrackId = trackId, musicEnabled = true))
                    showMusicList = false
                },
                onClose = { showMusicList = false }
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                SettingToggleRow(copy.sound, if (settings.soundEnabled) copy.on else copy.off, settings.soundEnabled) {
                    onSettingsChanged(settings.copy(soundEnabled = !settings.soundEnabled))
                }
            }
            Box(Modifier.weight(1f)) {
                SettingToggleRow(copy.haptics, if (settings.hapticsEnabled) copy.on else copy.off, settings.hapticsEnabled) {
                    onSettingsChanged(settings.copy(hapticsEnabled = !settings.hapticsEnabled))
                }
            }
        }
    }
}

@Composable
private fun MusicListModal(
    copy: LocalizedText,
    selectedTrackId: String,
    onSelectTrack: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val trackMetas = remember {
        com.cityline.game.audio.MusicCatalog.tracks.map { track ->
            track to com.cityline.game.audio.MusicCatalog.readTrackMeta(context, track)
        }
    }

    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(16.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(PaperCream)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(InkNavy)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = copy.musicListButton,
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = "${com.cityline.game.audio.MusicCatalog.tracks.size}",
                    color = SignalAmber,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isAuto = selectedTrackId == com.cityline.game.audio.MusicCatalog.AUTO_TRACK_ID
                TactileButton(
                    label = if (isAuto) "●  ${copy.musicAutoPlaylist}" else copy.musicAutoPlaylist,
                    bgColor = if (isAuto) SignalAmber else PaperSurface,
                    lipColor = if (isAuto) SignalAmberDark else Color(0xFFC5BAA8),
                    textColor = InkNavy,
                    fontSize = 12,
                    onClick = { onSelectTrack(com.cityline.game.audio.MusicCatalog.AUTO_TRACK_ID) },
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                )

                trackMetas.forEachIndexed { idx, (track, meta) ->
                    val sel = selectedTrackId == track.id
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) SignalAmberDark else Color(0xFFC5BAA8))
                            .padding(bottom = 3.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) SignalAmber else PaperSurface)
                                .clickable { onSelectTrack(track.id) }
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = "${idx + 1}.  ${meta.title}",
                                color = InkNavy,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                            if (!meta.artist.isNullOrBlank()) {
                                Text(
                                    text = meta.artist,
                                    color = if (sel) Color(0xFF2B3A4D) else InkMuted,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                TactileButton(
                    label = copy.close,
                    bgColor = InkNavy,
                    lipColor = Color(0xFF0D1622),
                    textColor = Color.White,
                    fontSize = 13,
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                )
            }
        }
    }
}

@Composable
private fun PauseModal(
    copy: LocalizedText,
    settings: GameSettings,
    language: AppLanguage,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onHome: () -> Unit,
    onSettingsChanged: (GameSettings) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xA6121B28)).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().shadow(16.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(PaperCream)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().background(InkNavy).padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(copy.paused, color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                LanguagePills(selected = language, onSelect = onLanguageSelected)
            }

            SettingsControlsBlock(copy, settings, onSettingsChanged, Modifier.padding(14.dp))

            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TactileButton(
                    label = copy.resume,
                    bgColor = SignalAmber,
                    lipColor = SignalAmberDark,
                    textColor = InkNavy,
                    fontSize = 16,
                    onClick = onResume,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TactileButton(copy.retry, PaperSurface, Color(0xFFC5BAA8), InkNavy, onRetry, Modifier.weight(1f).height(44.dp))
                    TactileButton(copy.home, PaperSurface, Color(0xFFC5BAA8), InkNavy, onHome, Modifier.weight(1f).height(44.dp))
                }
            }
        }
    }
}

@Composable
private fun ReviveModal(hud: HudSnapshot, copy: LocalizedText, onAccept: () -> Unit, onDecline: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xA6121B28)).padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().shadow(14.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(PaperCream).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(copy.reviveTitle, color = InkNavy, fontWeight = FontWeight.Black, fontSize = 24.sp)
            Spacer(Modifier.height(8.dp))
            FuelPill(amount = hud.fuelCells, unit = copy.fuelUnit)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(PaperSurface)) {
                Box(Modifier.fillMaxWidth((hud.reviveCountdownSec / 5f).coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(CoralAction))
            }
            Spacer(Modifier.height(18.dp))
            val btnLabel = if (hud.canAffordRevive) {
                "${copy.reviveAction}  ·  ${hud.reviveCostFuel} ${copy.fuelUnit}"
            } else {
                "${copy.notEnoughFuel}  (${hud.reviveCostFuel} ${copy.fuelUnit})"
            }
            TactileButton(
                label = btnLabel,
                bgColor = if (hud.canAffordRevive) EmeraldOk else Color(0xFFBDC3C7),
                lipColor = if (hud.canAffordRevive) EmeraldOkDark else Color(0xFF95A5A6),
                textColor = Color.White,
                fontSize = 15,
                enabled = hud.canAffordRevive,
                onClick = onAccept,
                modifier = Modifier.fillMaxWidth().height(54.dp)
            )
            Spacer(Modifier.height(10.dp))
            TactileButton(copy.reviveSkip, PaperSurface, Color(0xFFC9BEA8), InkNavy, onDecline, Modifier.fillMaxWidth().height(46.dp))
        }
    }
}

@Composable
private fun FuelPill(amount: Int, unit: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF14532D))
            .border(1.dp, Color(0xFF4ADE80), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        PowerUpBadgeIcon(PowerUpType.FUEL_CELL, Modifier.size(14.dp))
        Text(
            text = "$amount $unit",
            color = Color(0xFFDCFCE7),
            fontWeight = FontWeight.Black,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun MissionsModal(profile: PlayerProfile, language: AppLanguage, copy: LocalizedText, onClose: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xA6121B28)).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(modifier = Modifier.fillMaxWidth().shadow(16.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(PaperCream)) {
            Row(
                modifier = Modifier.fillMaxWidth().background(InkNavy).padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${copy.missionSetTitle} #${profile.missionSetLevel}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(SignalAmber).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("×${profile.baseMultiplier}", color = InkNavy, fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
            }
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(copy.missionRewardHint, color = InkMuted, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                profile.missions.forEach { m ->
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (m.completed) Color(0xFFD9F3E7) else PaperSurface)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(GameStrings.formatMission(language, m), color = InkNavy, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("${m.progress}/${m.target}", color = if (m.completed) EmeraldOk else InkMuted, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.08f))) {
                            Box(Modifier.fillMaxWidth(m.fraction).height(7.dp).clip(CircleShape).background(if (m.completed) EmeraldOk else SignalAmber))
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                TactileButton(copy.close, InkNavy, Color(0xFF0D1622), Color.White, onClose, Modifier.fillMaxWidth().height(48.dp))
            }
        }
    }
}

@Composable
private fun GameOverModal(hud: HudSnapshot, copy: LocalizedText, onRetry: () -> Unit, onOpenHangar: () -> Unit, onHome: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xA6121B28)).padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().shadow(16.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(PaperCream),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().background(InkNavy).padding(vertical = 18.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (hud.isNewRecord) {
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(SignalAmber).padding(horizontal = 10.dp, vertical = 3.dp)) {
                        Text(copy.newRecord, color = InkNavy, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Text(copy.runOver, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, letterSpacing = 1.6.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = hud.score.toString(),
                    style = TextStyle(color = SignalAmber, fontWeight = FontWeight.Black, fontSize = 44.sp, fontFeatureSettings = "tnum")
                )
            }
            Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperSurface).padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SummaryStat(copy.coins, "+${hud.runCoins}")
                    SummaryStat(copy.distance, "${hud.distanceMeters} m")
                    SummaryStat(copy.citiesLabel, "${hud.citiesVisitedThisRun}")
                    SummaryStat(copy.gates, "${hud.puzzlesSolved}")
                }
                Spacer(Modifier.height(20.dp))
                TactileButton(copy.retry, SignalAmber, SignalAmberDark, InkNavy, onRetry, Modifier.fillMaxWidth().height(54.dp), fontSize = 16)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TactileButton(copy.shop, PaperSurface, Color(0xFFC5BAA8), InkNavy, onOpenHangar, Modifier.weight(1f).height(46.dp))
                    TactileButton(copy.home, PaperSurface, Color(0xFFC5BAA8), InkNavy, onHome, Modifier.weight(1f).height(46.dp))
                }
            }
        }
    }
}

@Composable
private fun CoinPill(amount: Int) {
    Row(
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(TransitBadgeBg).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CoinIcon(Modifier.size(16.dp))
        Text(amount.toString(), style = TextStyle(color = SignalAmber, fontWeight = FontWeight.Black, fontSize = 13.sp, fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun LanguagePills(selected: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    Row(
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(TransitBadgeBg).padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        AppLanguage.entries.forEach { lang ->
            val active = lang == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (active) SignalAmber else Color.Transparent)
                    .clickable { onSelect(lang) }
                    .padding(horizontal = 7.dp, vertical = 5.dp)
            ) {
                Text(lang.badge, color = if (active) InkNavy else Color.White.copy(alpha = 0.78f), fontWeight = FontWeight.ExtraBold, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun SmallStatChip(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
        Text(label, color = Color(0xFFA9B7C6), fontWeight = FontWeight.Bold, fontSize = 9.sp)
    }
}

@Composable
private fun SummaryStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = InkNavy, fontWeight = FontWeight.Black, fontSize = 17.sp)
        Spacer(Modifier.height(2.dp))
        Text(label, color = InkMuted, fontWeight = FontWeight.Bold, fontSize = 9.sp)
    }
}

@Composable
private fun SettingToggleRow(label: String, value: String, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PaperSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = InkNavy, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (active) EmeraldOk else Color(0xFF9AA7B5))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(value, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp)
        }
    }
}

@Composable
private fun TactileButton(
    label: String,
    bgColor: Color,
    lipColor: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontSize: Int = 13,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(lipColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(bottom = 4.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = textColor, fontWeight = FontWeight.Black, fontSize = fontSize.sp, letterSpacing = 0.7.sp, textAlign = TextAlign.Center)
        }
    }
}
