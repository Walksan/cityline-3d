package com.cityline.game.i18n

import com.cityline.game.model.AchievementId
import com.cityline.game.model.CalloutKind
import com.cityline.game.model.CameraMode
import com.cityline.game.model.CityId
import com.cityline.game.model.DistrictZone
import com.cityline.game.model.GraphicsQuality
import com.cityline.game.model.HoverCraftModel
import com.cityline.game.model.MissionItem
import com.cityline.game.model.MissionKind
import com.cityline.game.model.PowerUpType
import com.cityline.game.model.RandomEventType
import com.cityline.game.model.UniverseId
import com.cityline.game.model.UpgradeId
import java.util.Locale

enum class AppLanguage(val code: String, val badge: String) {
    TR("tr", "TR"),
    EN("en", "EN"),
    DE("de", "DE"),
    ES("es", "ES");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: detectDefault()

        fun detectDefault(): AppLanguage {
            val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
            return when {
                lang.startsWith("tr") -> TR
                lang.startsWith("de") -> DE
                lang.startsWith("es") -> ES
                else -> EN
            }
        }
    }
}

data class LocalizedText(
    val subtitle: String,
    val play: String,
    val shop: String,
    val missions: String,
    val trophies: String,
    val recordsTab: String,
    val achievementsTab: String,
    val claimReward: String,
    val claimed: String,
    val locked: String,
    val noRecordsYet: String,
    val dragToSpin3d: String,
    val settings: String,
    val dailyGift: String,
    val dailyClaimed: String,
    val resume: String,
    val retry: String,
    val home: String,
    val close: String,
    val paused: String,
    val runOver: String,
    val newRecord: String,
    val best: String,
    val score: String,
    val coins: String,
    val distance: String,
    val gates: String,
    val citiesLabel: String,
    val sound: String,
    val haptics: String,
    val language: String,
    val graphicsLabel: String,
    val cameraLabel: String,
    val sensitivityLabel: String,
    val telemetryLabel: String,
    val updateAvailableTitle: String,
    val updateNow: String,
    val updateLater: String,
    val updateDownloading: String,
    val updateInstallPermHint: String,
    val updateFailed: String,
    val checkForUpdates: String,
    val upToDate: String,
    val on: String,
    val off: String,
    val steerHint: String,
    val jumpHint: String,
    val slideHint: String,
    val upgradesTab: String,
    val craftsTab: String,
    val equip: String,
    val equipped: String,
    val maxLevel: String,
    val missionSetTitle: String,
    val missionRewardHint: String,
    val reviveTitle: String,
    val reviveAction: String,
    val reviveSkip: String,
    val nextStopLabel: String,
    val borderGateTitle: String,
    val switchPrompt: String,
    val farePrompt: String,
    val signalPrompt: String,
    val signalWatch: String,
    val signalTap: String,
    val transitMatchSymbol: String,
    val transitSolvePlatform: String,
    val transitPickHighest: String,
    val transitPickLowest: String,
    val blockRealmTagline: String,
    val onboardingWelcomeTitle: String,
    val onboardingAgeStepTitle: String,
    val onboardingAgeUnit: String,
    val onboardingNameStepTitle: String,
    val onboardingNamePlaceholder: String,
    val onboardingNameHint: String,
    val onboardingContinue: String,
    val onboardingBack: String,
    val onboardingStart: String,
    val pilotProfileLabel: String,
    val editProfile: String,
    val musicAudioSettingsTitle: String,
    val musicListButton: String,
    val musicVolumeLabel: String,
    val musicAutoPlaylist: String,
    val paintTab: String,
    val paintBodyLabel: String,
    val thrusterGlowLabel: String,
    val ghostRivalLabel: String,
    val ghostToggleLabel: String,
    val dailyRouteTitle: String,
    val dailyRouteDone: String,
    val fuelUnit: String,
    val notEnoughFuel: String,
    val specialRewardTag: String,
    val achievementSpecialItems: Map<AchievementId, String>,
    val universeNames: Map<UniverseId, String>,
    val cityNames: Map<CityId, String>,
    val zoneNames: Map<DistrictZone, String>,
    val upgradeNames: Map<UpgradeId, String>,
    val upgradeDescs: Map<UpgradeId, String>,
    val powerUpShort: Map<PowerUpType, String>,
    val craftNames: Map<HoverCraftModel, String>,
    val craftDescs: Map<HoverCraftModel, String>,
    val eventNames: Map<RandomEventType, String>,
    val eventBadges: Map<RandomEventType, String>,
    val achievementNames: Map<AchievementId, String>,
    val achievementDescs: Map<AchievementId, String>,
    val qualityNames: Map<GraphicsQuality, String>,
    val cameraNames: Map<CameraMode, String>,
    val callouts: Map<CalloutKind, String>
)

object GameStrings {
    private val tr = LocalizedText(
        subtitle = "3D ŞEHİRDEN ŞEHİRE HOVER KOŞUSU",
        play = "KALKIŞA GEÇ",
        shop = "HANGAR",
        missions = "GÖREVLER",
        trophies = "KUPALAR",
        recordsTab = "REKORLAR",
        achievementsTab = "BAŞARIMLAR",
        claimReward = "AL",
        claimed = "ALINDI",
        locked = "KİLİTLİ",
        noRecordsYet = "Henüz kayıtlı koşu yok. İlk rekorunu kır!",
        dragToSpin3d = "360° İNCELEMEK İÇİN KAYDIR",
        settings = "AYARLAR",
        dailyGift = "GÜNLÜK ÖDÜL +100",
        dailyClaimed = "ALINDI",
        resume = "DEVAM ET",
        retry = "TEKRAR UÇ",
        home = "ANA MENÜ",
        close = "KAPAT",
        paused = "DURAKLATILDI",
        runOver = "ROTA TAMAMLANDI",
        newRecord = "YENİ REKOR!",
        best = "REKOR",
        score = "SKOR",
        coins = "ALTIN",
        distance = "MESAFE",
        gates = "GEÇİT",
        citiesLabel = "ŞEHİR",
        sound = "Ses Efektleri",
        haptics = "Titreşim",
        language = "Dil",
        graphicsLabel = "3D Grafik Kalitesi",
        cameraLabel = "Kamera Açısı",
        sensitivityLabel = "Kaydırma Hassasiyeti",
        telemetryLabel = "Hız & FPS Göstergesi",
        updateAvailableTitle = "YENİ GÜNCELLEME",
        updateNow = "GÜNCELLE",
        updateLater = "SONRA",
        updateDownloading = "İNDİRİLİYOR...",
        updateInstallPermHint = "Bilinmeyen uygulama kurulum iznini aç ve geri dön",
        updateFailed = "İndirme başarısız. Tekrar dene.",
        checkForUpdates = "GÜNCELLEME KONTROLÜ",
        upToDate = "Sürüm güncel",
        on = "AÇIK",
        off = "KAPALI",
        steerHint = "Serbestçe sağa-sola kaydır",
        jumpHint = "Yukarı kaydır: Hover Zıpla",
        slideHint = "Aşağı kaydır: Alçal ve Altından Geç",
        upgradesTab = "SİSTEMLER",
        craftsTab = "3D ARAÇLAR",
        equip = "SEÇ",
        equipped = "AKTİF",
        maxLevel = "MAKS",
        missionSetTitle = "GÖREV SETİ",
        missionRewardHint = "3 görevi bitir: Kalıcı çarpan +1× ve +120 Altın",
        reviveTitle = "DEVAM ET?",
        reviveAction = "KURTAR",
        reviveSkip = "BİTİR",
        nextStopLabel = "SIRADAKİ ŞEHİR",
        borderGateTitle = "ŞEHİR SINIR GEÇİDİ",
        switchPrompt = "Tüm yön oklarını ileri hizala",
        farePrompt = "Hedef tutarı veren iki bileti seç",
        signalPrompt = "Sinyal sırasını tekrarla",
        signalWatch = "İZLE",
        signalTap = "DOKUN",
        transitMatchSymbol = "EŞLEŞEN TABELADAN GEÇ",
        transitSolvePlatform = "DOĞRU PERONDAN GEÇ",
        transitPickHighest = "EN YÜKSEK NUMARADAN GEÇ",
        transitPickLowest = "EN DÜŞÜK NUMARADAN GEÇ",
        blockRealmTagline = "16×16 PİKSEL VOKSEL BOYUTU",
        onboardingWelcomeTitle = "HOŞ GELDİN PİLOT!",
        onboardingAgeStepTitle = "YAŞINI SEÇ (1 - 60)",
        onboardingAgeUnit = "YAŞ",
        onboardingNameStepTitle = "AD VEYA TAKMA AD",
        onboardingNamePlaceholder = "Adını veya takma adını yaz...",
        onboardingNameHint = "En az 2 karakter gir",
        onboardingContinue = "DEVAM",
        onboardingBack = "GERİ",
        onboardingStart = "OYUNA BAŞLA",
        pilotProfileLabel = "PİLOT PROFİLİ",
        editProfile = "DÜZENLE",
        musicAudioSettingsTitle = "MÜZİK SES AYARLARI",
        musicListButton = "MÜZİK LİSTESİ",
        musicVolumeLabel = "SES SEVİYESİ",
        musicAutoPlaylist = "Otomatik Liste (Sırayla)",
        paintTab = "BOYA",
        paintBodyLabel = "GÖVDE BOYASI",
        thrusterGlowLabel = "MOTOR IŞIĞI",
        ghostRivalLabel = "HAYALET",
        ghostToggleLabel = "3D Hayalet Yarışı",
        dailyRouteTitle = "GÜNÜN ROTASI",
        dailyRouteDone = "TAMAMLANDI",
        fuelUnit = "YAKIT",
        notEnoughFuel = "YAKIT YETERSİZ",
        specialRewardTag = "ÖZEL EŞYA",
        achievementSpecialItems = mapOf(
            AchievementId.DISTANCE_500M to "Yakıt Kapsülü ×2",
            AchievementId.DISTANCE_1500M to "Buzul Krom Boyası",
            AchievementId.DISTANCE_3000M to "Aurora Motor Işığı",
            AchievementId.DISTANCE_5000M to "İmparatorluk Altını Boyası"
        ),
        universeNames = mapOf(
            UniverseId.EARTH to "DÜNYA",
            UniverseId.BLOCK_WORLD to "BLOK EVRENİ"
        ),
        cityNames = mapOf(
            CityId.ISTANBUL to "İSTANBUL",
            CityId.TOKYO to "TOKYO",
            CityId.PARIS to "PARİS",
            CityId.NEW_YORK to "NEW YORK",
            CityId.CAIRO to "KAHİRE",
            CityId.LONDON to "LONDRA",
            CityId.DUBAI to "DUBAİ"
        ),
        zoneNames = mapOf(
            DistrictZone.DOWNTOWN to "ŞEHİR MERKEZİ",
            DistrictZone.BRIDGE to "ASMA KÖPRÜ",
            DistrictZone.TUNNEL to "METRO TÜNELİ",
            DistrictZone.HARBOR to "LİMAN İSKELESİ",
            DistrictZone.PARK to "MERKEZ PARK",
            DistrictZone.BAZAAR to "KAPALI ÇARŞI"
        ),
        upgradeNames = mapOf(
            UpgradeId.MAGNET to "Altın Mıknatısı",
            UpgradeId.SPRING_BOOTS to "İtici Güçlendirici",
            UpgradeId.SCORE_2X to "2× Skor Artırıcı",
            UpgradeId.SHIELD to "Enerji Kalkanı"
        ),
        upgradeDescs = mapOf(
            UpgradeId.MAGNET to "Caddedeki tüm altınları araca çeker",
            UpgradeId.SPRING_BOOTS to "Çok daha yüksek hover zıplaması sağlar",
            UpgradeId.SCORE_2X to "Süre boyunca tüm puanları ikiye katlar",
            UpgradeId.SHIELD to "Çarpışmada gövdeyi korur, engeli dağıtır"
        ),
        powerUpShort = mapOf(
            PowerUpType.MAGNET to "MIKNATIS",
            PowerUpType.SPRING_BOOTS to "İTİCİ",
            PowerUpType.SCORE_2X to "2× PUAN",
            PowerUpType.SHIELD to "KALKAN",
            PowerUpType.TURBO to "TURBO",
            PowerUpType.FUEL_CELL to "+1 YAKIT"
        ),
        craftNames = mapOf(
            HoverCraftModel.VORTEX to "Vortex · Aero",
            HoverCraftModel.VALKYRIE to "Valkyrie · Çift Kanat",
            HoverCraftModel.PHANTOM to "Phantom · Delta",
            HoverCraftModel.SOLARIS to "Solaris · Prototip"
        ),
        craftDescs = mapOf(
            HoverCraftModel.VORTEX to "Dengeli şehir hover-kapsülü",
            HoverCraftModel.VALKYRIE to "İleri açılı keskin avcı kanatlar",
            HoverCraftModel.PHANTOM to "Mat karbon gizli delta gövde",
            HoverCraftModel.SOLARIS to "Çift motorlu altın yarış prototipi"
        ),
        eventNames = mapOf(
            RandomEventType.RAIN_STORM to "SAĞANAK FIRTINA",
            RandomEventType.RUSH_CONVOY to "YOĞUN KONVOY",
            RandomEventType.TREASURE_DRONE to "ALTIN DRONU",
            RandomEventType.TAILWIND_SURGE to "RÜZGAR TÜNELİ",
            RandomEventType.ROADWORK_GAUNTLET to "YOL ÇALIŞMASI",
            RandomEventType.CITY_BLACKOUT to "GECE KESİNTİSİ",
            RandomEventType.DRONE_PURSUIT to "AVCI DRONU TAKİBİ",
            RandomEventType.EARTHQUAKE to "DEPREM!",
            RandomEventType.FLASH_FLOOD to "SU BASKINI!"
        ),
        eventBadges = mapOf(
            RandomEventType.RAIN_STORM to "+50% SKOR",
            RandomEventType.RUSH_CONVOY to "EXTRA ALTIN",
            RandomEventType.TREASURE_DRONE to "ALTIN YAĞMURU",
            RandomEventType.TAILWIND_SURGE to "DÜŞÜK YERÇEKİMİ",
            RandomEventType.ROADWORK_GAUNTLET to "KALKAN ÖDÜLLÜ",
            RandomEventType.CITY_BLACKOUT to "2× ALTIN",
            RandomEventType.DRONE_PURSUIT to "BOSS · +400",
            RandomEventType.EARTHQUAKE to "BİNALAR YIKILIYOR",
            RandomEventType.FLASH_FLOOD to "SEL DALGASI · +75%"
        ),
        achievementNames = mapOf(
            AchievementId.FIRST_FLIGHT to "İlk Kalkış",
            AchievementId.DISTANCE_500M to "Şehir Kaşifi",
            AchievementId.DISTANCE_1500M to "Ufuk Koşucusu",
            AchievementId.DISTANCE_3000M to "Kıta Aşan",
            AchievementId.DISTANCE_5000M to "Efsanevi Maraton",
            AchievementId.SKY_ACROBAT to "Hava Akrobatı",
            AchievementId.GRAZE_MASTER to "Kıl Payı Ustası",
            AchievementId.GATE_GENIUS to "Geçit Dehası",
            AchievementId.BOSS_ESCAPER to "Takip Kaçağı",
            AchievementId.WORLD_TRAVELER to "Dünya Gezgini",
            AchievementId.HANGAR_COLLECTOR to "Hangar Koleksiyoneri",
            AchievementId.HIGH_ROLLER to "Efsane Pilot"
        ),
        achievementDescs = mapOf(
            AchievementId.FIRST_FLIGHT to "İlk koşunu tamamla",
            AchievementId.DISTANCE_500M to "Tek koşuda 500 m mesafeye ulaş",
            AchievementId.DISTANCE_1500M to "Tek koşuda 1.500 m'ye ulaş → Özel Boya",
            AchievementId.DISTANCE_3000M to "Tek koşuda 3.000 m'ye ulaş → Özel Motor Işığı",
            AchievementId.DISTANCE_5000M to "Tek koşuda 5.000 m'ye ulaş → Efsanevi Boya",
            AchievementId.SKY_ACROBAT to "10 hava halkasından geç",
            AchievementId.GRAZE_MASTER to "15 kez kıl payı manevra yap",
            AchievementId.GATE_GENIUS to "10 geçit bulmacası çöz",
            AchievementId.BOSS_ESCAPER to "2 Avcı Dronu takibinden kurtul",
            AchievementId.WORLD_TRAVELER to "5 farklı dünya şehrini ziyaret et",
            AchievementId.HANGAR_COLLECTOR to "3 farklı 3D Hover-Aracı aç",
            AchievementId.HIGH_ROLLER to "Tek koşuda 10.000 skora ulaş"
        ),
        qualityNames = mapOf(
            GraphicsQuality.LOW to "DÜŞÜK",
            GraphicsQuality.MEDIUM to "ORTA",
            GraphicsQuality.HIGH to "YÜKSEK"
        ),
        cameraNames = mapOf(
            CameraMode.DYNAMIC to "DİNAMİK",
            CameraMode.CLOSE to "YAKIN",
            CameraMode.WIDE to "GENİŞ"
        ),
        callouts = mapOf(
            CalloutKind.CLOSE_CALL to "KIL PAYI",
            CalloutKind.GATE_CLEARED to "GEÇİT AÇILDI",
            CalloutKind.GATE_MISSED to "YANLIŞ HAT",
            CalloutKind.SHIELD_SAVED to "KALKAN KORUDU",
            CalloutKind.MISSION_COMPLETE to "GÖREV SETİ +1×",
            CalloutKind.CITY_ARRIVED to "HOŞ GELDİN",
            CalloutKind.POWERUP_PICKED to "",
            CalloutKind.EVENT_STARTED to "OLAY",
            CalloutKind.EVENT_CLEARED to "OLAY ATLATILDI",
            CalloutKind.RAMP_LAUNCH to "RAMPA FIRLATIŞI!",
            CalloutKind.SKY_RING_COMBO to "HAVA HALKASI",
            CalloutKind.BOSS_ESCAPED to "AVCI DRON ATLATILDI!",
            CalloutKind.ZONE_ENTERED to "BÖLGE",
            CalloutKind.RUBBLE_VAULT to "ENKAZ ATLANDI!",
            CalloutKind.UNIVERSE_SHIFT to "BOYUT GEÇİŞİ"
        )
    )

    private val en = LocalizedText(
        subtitle = "3D WORLD-TOUR HOVER RUNNER",
        play = "LAUNCH",
        shop = "HANGAR",
        missions = "MISSIONS",
        trophies = "TROPHIES",
        recordsTab = "RECORDS",
        achievementsTab = "BADGES",
        claimReward = "CLAIM",
        claimed = "CLAIMED",
        locked = "LOCKED",
        noRecordsYet = "No recorded runs yet. Set your first record!",
        dragToSpin3d = "DRAG TO INSPECT 360°",
        settings = "SETTINGS",
        dailyGift = "DAILY BONUS +100",
        dailyClaimed = "CLAIMED",
        resume = "RESUME",
        retry = "FLY AGAIN",
        home = "HOME",
        close = "CLOSE",
        paused = "PAUSED",
        runOver = "RUN COMPLETE",
        newRecord = "NEW RECORD!",
        best = "BEST",
        score = "SCORE",
        coins = "COINS",
        distance = "DISTANCE",
        gates = "GATES",
        citiesLabel = "CITIES",
        sound = "Sound FX",
        haptics = "Haptics",
        language = "Language",
        graphicsLabel = "3D Graphics Quality",
        cameraLabel = "Camera View",
        sensitivityLabel = "Steer Sensitivity",
        telemetryLabel = "Speed & FPS HUD",
        updateAvailableTitle = "UPDATE AVAILABLE",
        updateNow = "UPDATE NOW",
        updateLater = "LATER",
        updateDownloading = "DOWNLOADING...",
        updateInstallPermHint = "Allow install permission and return to install",
        updateFailed = "Download failed. Please try again.",
        checkForUpdates = "CHECK FOR UPDATES",
        upToDate = "Up to date",
        on = "ON",
        off = "OFF",
        steerHint = "Drag freely left or right",
        jumpHint = "Swipe up: Hover Jump",
        slideHint = "Swipe down: Aero-Skim under",
        upgradesTab = "SYSTEMS",
        craftsTab = "3D CRAFTS",
        equip = "SELECT",
        equipped = "ACTIVE",
        maxLevel = "MAX",
        missionSetTitle = "MISSION SET",
        missionRewardHint = "Finish all 3: Permanent +1× multiplier & +120 Coins",
        reviveTitle = "SAVE ME?",
        reviveAction = "CONTINUE",
        reviveSkip = "END RUN",
        nextStopLabel = "NEXT CITY",
        borderGateTitle = "CITY BORDER CHECKPOINT",
        switchPrompt = "Align all route arrows upward",
        farePrompt = "Pick two tickets totaling the fare",
        signalPrompt = "Repeat the signal sequence",
        signalWatch = "WATCH",
        signalTap = "TAP",
        transitMatchSymbol = "TAKE THE MATCHING SIGN",
        transitSolvePlatform = "TAKE THE RIGHT PLATFORM",
        transitPickHighest = "TAKE THE HIGHEST NUMBER",
        transitPickLowest = "TAKE THE LOWEST NUMBER",
        blockRealmTagline = "16×16 PIXEL VOXEL REALM",
        onboardingWelcomeTitle = "WELCOME PILOT!",
        onboardingAgeStepTitle = "SELECT YOUR AGE (1 - 60)",
        onboardingAgeUnit = "YRS",
        onboardingNameStepTitle = "NAME OR NICKNAME",
        onboardingNamePlaceholder = "Enter your name or nickname...",
        onboardingNameHint = "Enter at least 2 characters",
        onboardingContinue = "CONTINUE",
        onboardingBack = "BACK",
        onboardingStart = "START PLAYING",
        pilotProfileLabel = "PILOT PROFILE",
        editProfile = "EDIT",
        musicAudioSettingsTitle = "MUSIC AUDIO SETTINGS",
        musicListButton = "MUSIC LIST",
        musicVolumeLabel = "VOLUME LEVEL",
        musicAutoPlaylist = "Auto Playlist",
        paintTab = "PAINT",
        paintBodyLabel = "HULL FINISH",
        thrusterGlowLabel = "THRUSTER GLOW",
        ghostRivalLabel = "GHOST",
        ghostToggleLabel = "3D Ghost Racer",
        dailyRouteTitle = "DAILY ROUTE",
        dailyRouteDone = "COMPLETED",
        fuelUnit = "FUEL",
        notEnoughFuel = "NOT ENOUGH FUEL",
        specialRewardTag = "SPECIAL ITEM",
        achievementSpecialItems = mapOf(
            AchievementId.DISTANCE_500M to "Fuel Cell ×2",
            AchievementId.DISTANCE_1500M to "Glacier Chrome Paint",
            AchievementId.DISTANCE_3000M to "Aurora Thruster Glow",
            AchievementId.DISTANCE_5000M to "Imperial Gold Paint"
        ),
        universeNames = mapOf(
            UniverseId.EARTH to "EARTH",
            UniverseId.BLOCK_WORLD to "BLOCK REALM"
        ),
        cityNames = mapOf(
            CityId.ISTANBUL to "ISTANBUL",
            CityId.TOKYO to "TOKYO",
            CityId.PARIS to "PARIS",
            CityId.NEW_YORK to "NEW YORK",
            CityId.CAIRO to "CAIRO",
            CityId.LONDON to "LONDON",
            CityId.DUBAI to "DUBAI"
        ),
        zoneNames = mapOf(
            DistrictZone.DOWNTOWN to "DOWNTOWN",
            DistrictZone.BRIDGE to "SUSPENSION BRIDGE",
            DistrictZone.TUNNEL to "METRO TUNNEL",
            DistrictZone.HARBOR to "HARBOR PIER",
            DistrictZone.PARK to "CENTRAL PARK",
            DistrictZone.BAZAAR to "GRAND BAZAAR"
        ),
        upgradeNames = mapOf(
            UpgradeId.MAGNET to "Coin Magnet",
            UpgradeId.SPRING_BOOTS to "Thruster Boost",
            UpgradeId.SCORE_2X to "2× Score Core",
            UpgradeId.SHIELD to "Aegis Barrier"
        ),
        upgradeDescs = mapOf(
            UpgradeId.MAGNET to "Pulls coins from across the avenue",
            UpgradeId.SPRING_BOOTS to "High-altitude hover leaps over traffic",
            UpgradeId.SCORE_2X to "Doubles score accumulation while active",
            UpgradeId.SHIELD to "Absorbs one collision and shatters traffic"
        ),
        powerUpShort = mapOf(
            PowerUpType.MAGNET to "MAGNET",
            PowerUpType.SPRING_BOOTS to "BOOST",
            PowerUpType.SCORE_2X to "2× SCORE",
            PowerUpType.SHIELD to "SHIELD",
            PowerUpType.TURBO to "TURBO",
            PowerUpType.FUEL_CELL to "+1 FUEL"
        ),
        craftNames = mapOf(
            HoverCraftModel.VORTEX to "Vortex · Aero",
            HoverCraftModel.VALKYRIE to "Valkyrie · Wing",
            HoverCraftModel.PHANTOM to "Phantom · Delta",
            HoverCraftModel.SOLARIS to "Solaris · Apex"
        ),
        craftDescs = mapOf(
            HoverCraftModel.VORTEX to "Balanced urban hover-pod",
            HoverCraftModel.VALKYRIE to "Forward-swept interceptor chassis",
            HoverCraftModel.PHANTOM to "Stealth carbon delta glider",
            HoverCraftModel.SOLARIS to "Twin-boom gold racing prototype"
        ),
        eventNames = mapOf(
            RandomEventType.RAIN_STORM to "STORM SQUALL",
            RandomEventType.RUSH_CONVOY to "RUSH CONVOY",
            RandomEventType.TREASURE_DRONE to "CARGO DRONE",
            RandomEventType.TAILWIND_SURGE to "TAILWIND TUNNEL",
            RandomEventType.ROADWORK_GAUNTLET to "ROADWORK ZONE",
            RandomEventType.CITY_BLACKOUT to "NIGHT BLACKOUT",
            RandomEventType.DRONE_PURSUIT to "INTERCEPTOR PURSUIT",
            RandomEventType.EARTHQUAKE to "EARTHQUAKE!",
            RandomEventType.FLASH_FLOOD to "FLASH FLOOD!"
        ),
        eventBadges = mapOf(
            RandomEventType.RAIN_STORM to "+50% SCORE",
            RandomEventType.RUSH_CONVOY to "BONUS COINS",
            RandomEventType.TREASURE_DRONE to "COIN SHOWER",
            RandomEventType.TAILWIND_SURGE to "LOW GRAVITY",
            RandomEventType.ROADWORK_GAUNTLET to "SHIELD REWARD",
            RandomEventType.CITY_BLACKOUT to "2× COINS",
            RandomEventType.DRONE_PURSUIT to "BOSS · +400",
            RandomEventType.EARTHQUAKE to "FALLING BUILDINGS",
            RandomEventType.FLASH_FLOOD to "SURGE · +75%"
        ),
        achievementNames = mapOf(
            AchievementId.FIRST_FLIGHT to "First Launch",
            AchievementId.DISTANCE_500M to "City Explorer",
            AchievementId.DISTANCE_1500M to "Horizon Runner",
            AchievementId.DISTANCE_3000M to "Continental Ace",
            AchievementId.DISTANCE_5000M to "Mythic Marathon",
            AchievementId.SKY_ACROBAT to "Sky Acrobat",
            AchievementId.GRAZE_MASTER to "Graze Master",
            AchievementId.GATE_GENIUS to "Gate Genius",
            AchievementId.BOSS_ESCAPER to "Pursuit Evader",
            AchievementId.WORLD_TRAVELER to "World Traveler",
            AchievementId.HANGAR_COLLECTOR to "Hangar Collector",
            AchievementId.HIGH_ROLLER to "Ace Pilot"
        ),
        achievementDescs = mapOf(
            AchievementId.FIRST_FLIGHT to "Complete your first run",
            AchievementId.DISTANCE_500M to "Reach 500 m in a single run",
            AchievementId.DISTANCE_1500M to "Reach 1,500 m in one run → Special Paint",
            AchievementId.DISTANCE_3000M to "Reach 3,000 m in one run → Special Glow",
            AchievementId.DISTANCE_5000M to "Reach 5,000 m in one run → Mythic Paint",
            AchievementId.SKY_ACROBAT to "Fly through 10 Aerial Sky-Rings",
            AchievementId.GRAZE_MASTER to "Score 15 Close Calls",
            AchievementId.GATE_GENIUS to "Solve 10 Transit/Border Gates",
            AchievementId.BOSS_ESCAPER to "Escape 2 Interceptor Drone Pursuits",
            AchievementId.WORLD_TRAVELER to "Visit 5 different world cities",
            AchievementId.HANGAR_COLLECTOR to "Unlock 3 Hover-Crafts in Hangar",
            AchievementId.HIGH_ROLLER to "Reach 10,000 Score in one run"
        ),
        qualityNames = mapOf(
            GraphicsQuality.LOW to "LOW",
            GraphicsQuality.MEDIUM to "MED",
            GraphicsQuality.HIGH to "HIGH"
        ),
        cameraNames = mapOf(
            CameraMode.DYNAMIC to "DYNAMIC",
            CameraMode.CLOSE to "CLOSE",
            CameraMode.WIDE to "WIDE"
        ),
        callouts = mapOf(
            CalloutKind.CLOSE_CALL to "CLOSE CALL",
            CalloutKind.GATE_CLEARED to "GATE CLEARED",
            CalloutKind.GATE_MISSED to "WRONG LANE",
            CalloutKind.SHIELD_SAVED to "SHIELD HELD",
            CalloutKind.MISSION_COMPLETE to "SET CLEAR +1×",
            CalloutKind.CITY_ARRIVED to "ARRIVING",
            CalloutKind.POWERUP_PICKED to "",
            CalloutKind.EVENT_STARTED to "EVENT",
            CalloutKind.EVENT_CLEARED to "EVENT CLEARED",
            CalloutKind.RAMP_LAUNCH to "RAMP LAUNCH!",
            CalloutKind.SKY_RING_COMBO to "SKY RING",
            CalloutKind.BOSS_ESCAPED to "PURSUIT EVADED!",
            CalloutKind.ZONE_ENTERED to "DISTRICT",
            CalloutKind.RUBBLE_VAULT to "RUBBLE VAULT!",
            CalloutKind.UNIVERSE_SHIFT to "DIMENSION JUMP"
        )
    )

    private val de = LocalizedText(
        subtitle = "3D WELTREISE-HOVER-RUNNER",
        play = "STARTEN",
        shop = "HANGAR",
        missions = "MISSIONEN",
        trophies = "POKALE",
        recordsTab = "REKORDE",
        achievementsTab = "ERFOLGE",
        claimReward = "HOLEN",
        claimed = "ERHALTEN",
        locked = "GESPERRT",
        noRecordsYet = "Noch keine Rekorde. Starte deinen ersten Flug!",
        dragToSpin3d = "360° DREHEN ZUM ANSEHEN",
        settings = "OPTIONEN",
        dailyGift = "TAGESBONUS +100",
        dailyClaimed = "ABGEHOLT",
        resume = "WEITER",
        retry = "NOCHMAL",
        home = "MENÜ",
        close = "SCHLIESSEN",
        paused = "PAUSIERT",
        runOver = "LAUF BEENDET",
        newRecord = "NEUER REKORD!",
        best = "REKORD",
        score = "PUNKTE",
        coins = "MÜNZEN",
        distance = "DISTANZ",
        gates = "TORE",
        citiesLabel = "STÄDTE",
        sound = "Ton",
        haptics = "Haptik",
        language = "Sprache",
        graphicsLabel = "3D Grafikqualität",
        cameraLabel = "Kameraperspektive",
        sensitivityLabel = "Lenkempfindlichkeit",
        telemetryLabel = "Tempo & FPS",
        updateAvailableTitle = "UPDATE VERFÜGBAR",
        updateNow = "JETZT LADEN",
        updateLater = "SPÄTER",
        updateDownloading = "WIRD GELADEN...",
        updateInstallPermHint = "Installationsrecht erlauben und zurückkehren",
        updateFailed = "Download fehlgeschlagen. Neu versuchen.",
        checkForUpdates = "AUF UPDATES PRÜFEN",
        upToDate = "Aktuell",
        on = "AN",
        off = "AUS",
        steerHint = "Frei nach links oder rechts ziehen",
        jumpHint = "Nach oben wischen: Hover-Sprung",
        slideHint = "Nach unten wischen: Tiefflug",
        upgradesTab = "SYSTEME",
        craftsTab = "3D GLEITER",
        equip = "WÄHLEN",
        equipped = "AKTIV",
        maxLevel = "MAX",
        missionSetTitle = "MISSIONS-SET",
        missionRewardHint = "Alle 3 schaffen: +1× Multiplikator & +120 Münzen",
        reviveTitle = "WEITERMACHEN?",
        reviveAction = "RETTEN",
        reviveSkip = "BEENDEN",
        nextStopLabel = "NÄCHSTE STADT",
        borderGateTitle = "STADTGRENZE-KONTROLLE",
        switchPrompt = "Alle Richtungspfeile nach oben drehen",
        farePrompt = "Zwei Tickets mit der Zielsumme wählen",
        signalPrompt = "Signalfolge wiederholen",
        signalWatch = "SEHEN",
        signalTap = "TIPPEN",
        transitMatchSymbol = "GLEICHES SCHILD NEHMEN",
        transitSolvePlatform = "RICHTIGEN BAHNSTEIG NEHMEN",
        transitPickHighest = "HÖCHSTE NUMMER NEHMEN",
        transitPickLowest = "NIEDRIGSTE NUMMER NEHMEN",
        blockRealmTagline = "16×16 PIXEL-VOXEL-WELT",
        onboardingWelcomeTitle = "WILLKOMMEN PILOT!",
        onboardingAgeStepTitle = "ALTER WÄHLEN (1 - 60)",
        onboardingAgeUnit = "J.",
        onboardingNameStepTitle = "NAME ODER SPITZNAME",
        onboardingNamePlaceholder = "Name oder Spitzname eingeben...",
        onboardingNameHint = "Mindestens 2 Zeichen eingeben",
        onboardingContinue = "WEITER",
        onboardingBack = "ZURÜCK",
        onboardingStart = "SPIEL STARTEN",
        pilotProfileLabel = "PILOTENPROFIL",
        editProfile = "ÄNDERN",
        musicAudioSettingsTitle = "MUSIK-AUDIO-EINSTELLUNGEN",
        musicListButton = "MUSIKLISTE",
        musicVolumeLabel = "LAUTSTÄRKE",
        musicAutoPlaylist = "Auto-Wiedergabe",
        paintTab = "LACK",
        paintBodyLabel = "RUMPF-FARBE",
        thrusterGlowLabel = "ANTRIEBS-LICHT",
        ghostRivalLabel = "GEIST",
        ghostToggleLabel = "3D-Geist-Rennen",
        dailyRouteTitle = "TAGESROUTE",
        dailyRouteDone = "GESCHAFFT",
        fuelUnit = "TREIBSTOFF",
        notEnoughFuel = "ZU WENIG TREIBSTOFF",
        specialRewardTag = "SPEZIAL-ITEM",
        achievementSpecialItems = mapOf(
            AchievementId.DISTANCE_500M to "Treibstoff ×2",
            AchievementId.DISTANCE_1500M to "Gletscher-Chrom Lack",
            AchievementId.DISTANCE_3000M to "Aurora-Antriebslicht",
            AchievementId.DISTANCE_5000M to "Imperial-Gold Lack"
        ),
        universeNames = mapOf(
            UniverseId.EARTH to "ERDE",
            UniverseId.BLOCK_WORLD to "BLOCK-WELT"
        ),
        cityNames = mapOf(
            CityId.ISTANBUL to "ISTANBUL",
            CityId.TOKYO to "TOKIO",
            CityId.PARIS to "PARIS",
            CityId.NEW_YORK to "NEW YORK",
            CityId.CAIRO to "KAIRO",
            CityId.LONDON to "LONDON",
            CityId.DUBAI to "DUBAI"
        ),
        zoneNames = mapOf(
            DistrictZone.DOWNTOWN to "STADTZENTRUM",
            DistrictZone.BRIDGE to "HÄNGEBRÜCKE",
            DistrictZone.TUNNEL to "METRO-TUNNEL",
            DistrictZone.HARBOR to "FRACHTHAFEN",
            DistrictZone.PARK to "STADTPARK",
            DistrictZone.BAZAAR to "BASARVIERTEL"
        ),
        upgradeNames = mapOf(
            UpgradeId.MAGNET to "Münzmagnet",
            UpgradeId.SPRING_BOOTS to "Schub-Booster",
            UpgradeId.SCORE_2X to "2× Punkte-Kern",
            UpgradeId.SHIELD to "Energieschild"
        ),
        upgradeDescs = mapOf(
            UpgradeId.MAGNET to "Zieht alle Münzen auf der Straße an",
            UpgradeId.SPRING_BOOTS to "Höhere Hover-Sprünge über Verkehr",
            UpgradeId.SCORE_2X to "Verdoppelt Punkte während der Laufzeit",
            UpgradeId.SHIELD to "Schützt vor einem Zusammenstoß"
        ),
        powerUpShort = mapOf(
            PowerUpType.MAGNET to "MAGNET",
            PowerUpType.SPRING_BOOTS to "SCHUB",
            PowerUpType.SCORE_2X to "2× PUNKTE",
            PowerUpType.SHIELD to "SCHILD",
            PowerUpType.TURBO to "TURBO",
            PowerUpType.FUEL_CELL to "+1 TREIBSTOFF"
        ),
        craftNames = mapOf(
            HoverCraftModel.VORTEX to "Vortex · Aero",
            HoverCraftModel.VALKYRIE to "Valkyrie · Wing",
            HoverCraftModel.PHANTOM to "Phantom · Delta",
            HoverCraftModel.SOLARIS to "Solaris · Apex"
        ),
        craftDescs = mapOf(
            HoverCraftModel.VORTEX to "Ausgewogener Stadt-Gleiter",
            HoverCraftModel.VALKYRIE to "Vorwärts gepfeilter Abfangjäger",
            HoverCraftModel.PHANTOM to "Tarn-Delta aus Carbon",
            HoverCraftModel.SOLARIS to "Doppelheck-Rennprototyp"
        ),
        eventNames = mapOf(
            RandomEventType.RAIN_STORM to "STURMBÖE",
            RandomEventType.RUSH_CONVOY to "STOSSZEIT-KONVOI",
            RandomEventType.TREASURE_DRONE to "GOLD-DROHNE",
            RandomEventType.TAILWIND_SURGE to "RÜCKENWIND",
            RandomEventType.ROADWORK_GAUNTLET to "BAUSTELLE",
            RandomEventType.CITY_BLACKOUT to "STROMAUSFALL",
            RandomEventType.DRONE_PURSUIT to "JÄGER-DROHNE",
            RandomEventType.EARTHQUAKE to "ERDBEBEN!",
            RandomEventType.FLASH_FLOOD to "STURZFLUT!"
        ),
        eventBadges = mapOf(
            RandomEventType.RAIN_STORM to "+50% PUNKTE",
            RandomEventType.RUSH_CONVOY to "EXTRA MÜNZEN",
            RandomEventType.TREASURE_DRONE to "MÜNZREGEN",
            RandomEventType.TAILWIND_SURGE to "LEICHTER FLUG",
            RandomEventType.ROADWORK_GAUNTLET to "SCHILD-BONUS",
            RandomEventType.CITY_BLACKOUT to "2× MÜNZEN",
            RandomEventType.DRONE_PURSUIT to "BOSS · +400",
            RandomEventType.EARTHQUAKE to "GEBÄUDE STÜRZEN",
            RandomEventType.FLASH_FLOOD to "FLUT · +75%"
        ),
        achievementNames = mapOf(
            AchievementId.FIRST_FLIGHT to "Erster Start",
            AchievementId.DISTANCE_500M to "Stadt-Entdecker",
            AchievementId.DISTANCE_1500M to "Horizont-Läufer",
            AchievementId.DISTANCE_3000M to "Kontinent-Ass",
            AchievementId.DISTANCE_5000M to "Legenden-Marathon",
            AchievementId.SKY_ACROBAT to "Luftakrobat",
            AchievementId.GRAZE_MASTER to "Knapp-Meister",
            AchievementId.GATE_GENIUS to "Tor-Genie",
            AchievementId.BOSS_ESCAPER to "Entkommen",
            AchievementId.WORLD_TRAVELER to "Weltreisender",
            AchievementId.HANGAR_COLLECTOR to "Sammler",
            AchievementId.HIGH_ROLLER to "Ass-Pilot"
        ),
        achievementDescs = mapOf(
            AchievementId.FIRST_FLIGHT to "Schließe deinen ersten Lauf ab",
            AchievementId.DISTANCE_500M to "Erreiche 500 m in einem Lauf",
            AchievementId.DISTANCE_1500M to "1.500 m in einem Lauf → Spezial-Lack",
            AchievementId.DISTANCE_3000M to "3.000 m in einem Lauf → Spezial-Licht",
            AchievementId.DISTANCE_5000M to "5.000 m in einem Lauf → Legenden-Lack",
            AchievementId.SKY_ACROBAT to "Fliege durch 10 Luftringe",
            AchievementId.GRAZE_MASTER to "15 knappe Manöver schaffen",
            AchievementId.GATE_GENIUS to "10 Tor-Rätsel lösen",
            AchievementId.BOSS_ESCAPER to "2 Jäger-Drohnen entkommen",
            AchievementId.WORLD_TRAVELER to "Besuche 5 verschiedene Weltstädte",
            AchievementId.HANGAR_COLLECTOR to "3 Gleiter im Hangar freischalten",
            AchievementId.HIGH_ROLLER to "10.000 Punkte in einem Lauf"
        ),
        qualityNames = mapOf(
            GraphicsQuality.LOW to "NIEDRIG",
            GraphicsQuality.MEDIUM to "MITTEL",
            GraphicsQuality.HIGH to "HOCH"
        ),
        cameraNames = mapOf(
            CameraMode.DYNAMIC to "DYNAMISCH",
            CameraMode.CLOSE to "NAH",
            CameraMode.WIDE to "WEIT"
        ),
        callouts = mapOf(
            CalloutKind.CLOSE_CALL to "KNAPP VORBEI",
            CalloutKind.GATE_CLEARED to "TOR FREI",
            CalloutKind.GATE_MISSED to "FALSCHE SPUR",
            CalloutKind.SHIELD_SAVED to "SCHILD HIELT",
            CalloutKind.MISSION_COMPLETE to "SET FERTIG +1×",
            CalloutKind.CITY_ARRIVED to "ANKUNFT",
            CalloutKind.POWERUP_PICKED to "",
            CalloutKind.EVENT_STARTED to "EREIGNIS",
            CalloutKind.EVENT_CLEARED to "ÜBERSTANDEN",
            CalloutKind.RAMP_LAUNCH to "RAMPEN-START!",
            CalloutKind.SKY_RING_COMBO to "LUFTRING",
            CalloutKind.BOSS_ESCAPED to "DROHNE ABGEHÄNGT!",
            CalloutKind.ZONE_ENTERED to "BEZIRK",
            CalloutKind.RUBBLE_VAULT to "TRÜMMER-SPRUNG!",
            CalloutKind.UNIVERSE_SHIFT to "DIMENSIONSSPRUNG"
        )
    )

    private val es = LocalizedText(
        subtitle = "CARRERA 3D HOVER POR CIUDADES",
        play = "DESPEGAR",
        shop = "HANGAR",
        missions = "MISIONES",
        trophies = "TROFEOS",
        recordsTab = "RÉCORDS",
        achievementsTab = "LOGROS",
        claimReward = "COBRAR",
        claimed = "COBRADO",
        locked = "BLOQUEADO",
        noRecordsYet = "Sin récords aún. ¡Haz tu primer vuelo!",
        dragToSpin3d = "DESLIZA PARA GIRAR 360°",
        settings = "AJUSTES",
        dailyGift = "REGALO DIARIO +100",
        dailyClaimed = "COBRADO",
        resume = "SEGUIR",
        retry = "OTRA VEZ",
        home = "INICIO",
        close = "CERRAR",
        paused = "PAUSA",
        runOver = "RUTA COMPLETADA",
        newRecord = "¡NUEVO RÉCORD!",
        best = "RÉCORD",
        score = "PUNTOS",
        coins = "MONEDAS",
        distance = "DISTANCIA",
        gates = "PORTALES",
        citiesLabel = "CIUDADES",
        sound = "Sonido",
        haptics = "Vibración",
        language = "Idioma",
        graphicsLabel = "Calidad 3D",
        cameraLabel = "Cámara",
        sensitivityLabel = "Sensibilidad",
        telemetryLabel = "Velocidad y FPS",
        updateAvailableTitle = "NUEVA ACTUALIZACIÓN",
        updateNow = "ACTUALIZAR",
        updateLater = "LUEGO",
        updateDownloading = "DESCARGANDO...",
        updateInstallPermHint = "Activa permiso de instalación y vuelve",
        updateFailed = "Error al descargar. Reintenta.",
        checkForUpdates = "BUSCAR ACTUALIZACIONES",
        upToDate = "Actualizado",
        on = "SÍ",
        off = "NO",
        steerHint = "Desliza libremente a los lados",
        jumpHint = "Desliza arriba: Salto Hover",
        slideHint = "Desliza abajo: Vuelo rasante",
        upgradesTab = "SISTEMAS",
        craftsTab = "NAVES 3D",
        equip = "ELEGIR",
        equipped = "ACTIVA",
        maxLevel = "MÁX",
        missionSetTitle = "SET DE MISIONES",
        missionRewardHint = "Completa las 3: Multiplicador +1× y +120 Monedas",
        reviveTitle = "¿CONTINUAR?",
        reviveAction = "SEGUIR",
        reviveSkip = "SALIR",
        nextStopLabel = "PRÓXIMA CIUDAD",
        borderGateTitle = "CONTROL DE CIUDAD",
        switchPrompt = "Alinea todas las flechas hacia arriba",
        farePrompt = "Elige dos boletos que sumen la tarifa",
        signalPrompt = "Repite la secuencia de señales",
        signalWatch = "MIRA",
        signalTap = "TOCA",
        transitMatchSymbol = "CRUZA LA SEÑAL IGUAL",
        transitSolvePlatform = "CRUZA EL ANDÉN CORRECTO",
        transitPickHighest = "CRUZA EL NÚMERO MAYOR",
        transitPickLowest = "CRUZA EL NÚMERO MENOR",
        blockRealmTagline = "DIMENSIÓN VÓXEL 16×16",
        onboardingWelcomeTitle = "¡BIENVENIDO PILOTO!",
        onboardingAgeStepTitle = "ELIGE TU EDAD (1 - 60)",
        onboardingAgeUnit = "AÑOS",
        onboardingNameStepTitle = "NOMBRE O APODO",
        onboardingNamePlaceholder = "Escribe tu nombre o apodo...",
        onboardingNameHint = "Escribe al menos 2 caracteres",
        onboardingContinue = "CONTINUAR",
        onboardingBack = "ATRÁS",
        onboardingStart = "EMPEZAR A JUGAR",
        pilotProfileLabel = "PERFIL DE PILOTO",
        editProfile = "EDITAR",
        musicAudioSettingsTitle = "AJUSTES DE MÚSICA",
        musicListButton = "LISTA DE MÚSICA",
        musicVolumeLabel = "VOLUMEN",
        musicAutoPlaylist = "Lista Automática",
        paintTab = "PINTURA",
        paintBodyLabel = "COLOR DEL CASCO",
        thrusterGlowLabel = "LUZ DE PROPULSOR",
        ghostRivalLabel = "FANTASMA",
        ghostToggleLabel = "Carrera Fantasma 3D",
        dailyRouteTitle = "RUTA DIARIA",
        dailyRouteDone = "COMPLETADA",
        fuelUnit = "COMBUSTIBLE",
        notEnoughFuel = "SIN COMBUSTIBLE",
        specialRewardTag = "OBJETO ESPECIAL",
        achievementSpecialItems = mapOf(
            AchievementId.DISTANCE_500M to "Combustible ×2",
            AchievementId.DISTANCE_1500M to "Pintura Cromo Glaciar",
            AchievementId.DISTANCE_3000M to "Luz Propulsor Aurora",
            AchievementId.DISTANCE_5000M to "Pintura Oro Imperial"
        ),
        universeNames = mapOf(
            UniverseId.EARTH to "TIERRA",
            UniverseId.BLOCK_WORLD to "REINO BLOQUE"
        ),
        cityNames = mapOf(
            CityId.ISTANBUL to "ESTAMBUL",
            CityId.TOKYO to "TOKIO",
            CityId.PARIS to "PARÍS",
            CityId.NEW_YORK to "NUEVA YORK",
            CityId.CAIRO to "EL CAIRO",
            CityId.LONDON to "LONDRES",
            CityId.DUBAI to "DUBÁI"
        ),
        zoneNames = mapOf(
            DistrictZone.DOWNTOWN to "CENTRO URBANO",
            DistrictZone.BRIDGE to "PUENTE COLGANTE",
            DistrictZone.TUNNEL to "TÚNEL METRO",
            DistrictZone.HARBOR to "PUERTO DE CARGA",
            DistrictZone.PARK to "PARQUE REAL",
            DistrictZone.BAZAAR to "GRAN BAZAR"
        ),
        upgradeNames = mapOf(
            UpgradeId.MAGNET to "Imán de Monedas",
            UpgradeId.SPRING_BOOTS to "Propulsor Alto",
            UpgradeId.SCORE_2X to "Núcleo 2×",
            UpgradeId.SHIELD to "Escudo Urbano"
        ),
        upgradeDescs = mapOf(
            UpgradeId.MAGNET to "Atrae monedas de toda la avenida",
            UpgradeId.SPRING_BOOTS to "Saltos hover más altos sobre el tráfico",
            UpgradeId.SCORE_2X to "Duplica tus puntos mientras dura",
            UpgradeId.SHIELD to "Absorbe un impacto y limpia la vía"
        ),
        powerUpShort = mapOf(
            PowerUpType.MAGNET to "IMÁN",
            PowerUpType.SPRING_BOOTS to "IMPULSO",
            PowerUpType.SCORE_2X to "PUNTOS 2×",
            PowerUpType.SHIELD to "ESCUDO",
            PowerUpType.TURBO to "TURBO",
            PowerUpType.FUEL_CELL to "+1 COMBUSTIBLE"
        ),
        craftNames = mapOf(
            HoverCraftModel.VORTEX to "Vortex · Aero",
            HoverCraftModel.VALKYRIE to "Valkyrie · Ala",
            HoverCraftModel.PHANTOM to "Phantom · Delta",
            HoverCraftModel.SOLARIS to "Solaris · Ápice"
        ),
        craftDescs = mapOf(
            HoverCraftModel.VORTEX to "Cápsula hover urbana equilibrada",
            HoverCraftModel.VALKYRIE to "Interceptor de alas invertidas",
            HoverCraftModel.PHANTOM to "Planeador delta de carbono",
            HoverCraftModel.SOLARIS to "Prototipo dorado bimotor"
        ),
        eventNames = mapOf(
            RandomEventType.RAIN_STORM to "TORMENTA SÚBITA",
            RandomEventType.RUSH_CONVOY to "HORA PUNTA",
            RandomEventType.TREASURE_DRONE to "DRON DE ORO",
            RandomEventType.TAILWIND_SURGE to "VIENTO A FAVOR",
            RandomEventType.ROADWORK_GAUNTLET to "ZONA DE OBRAS",
            RandomEventType.CITY_BLACKOUT to "APAGÓN NOCTURNO",
            RandomEventType.DRONE_PURSUIT to "DRON CAZADOR",
            RandomEventType.EARTHQUAKE to "¡TERREMOTO!",
            RandomEventType.FLASH_FLOOD to "¡INUNDACIÓN!"
        ),
        eventBadges = mapOf(
            RandomEventType.RAIN_STORM to "+50% PUNTOS",
            RandomEventType.RUSH_CONVOY to "MONEDAS EXTRA",
            RandomEventType.TREASURE_DRONE to "LLUVIA DE ORO",
            RandomEventType.TAILWIND_SURGE to "BAJA GRAVEDAD",
            RandomEventType.ROADWORK_GAUNTLET to "PREMIO ESCUDO",
            RandomEventType.CITY_BLACKOUT to "2× MONEDAS",
            RandomEventType.DRONE_PURSUIT to "JEFE · +400",
            RandomEventType.EARTHQUAKE to "EDIFICIOS CAEN",
            RandomEventType.FLASH_FLOOD to "OLEADA · +75%"
        ),
        achievementNames = mapOf(
            AchievementId.FIRST_FLIGHT to "Primer Despegue",
            AchievementId.DISTANCE_500M to "Explorador Urbano",
            AchievementId.DISTANCE_1500M to "Corredor Horizonte",
            AchievementId.DISTANCE_3000M to "As Continental",
            AchievementId.DISTANCE_5000M to "Maratón Mítico",
            AchievementId.SKY_ACROBAT to "Acróbata Aéreo",
            AchievementId.GRAZE_MASTER to "Maestro del Roce",
            AchievementId.GATE_GENIUS to "Genio de Portales",
            AchievementId.BOSS_ESCAPER to "Fuga Imposible",
            AchievementId.WORLD_TRAVELER to "Viajero Mundial",
            AchievementId.HANGAR_COLLECTOR to "Coleccionista",
            AchievementId.HIGH_ROLLER to "Piloto As"
        ),
        achievementDescs = mapOf(
            AchievementId.FIRST_FLIGHT to "Completa tu primera carrera",
            AchievementId.DISTANCE_500M to "Alcanza 500 m en una carrera",
            AchievementId.DISTANCE_1500M to "1.500 m en una carrera → Pintura Especial",
            AchievementId.DISTANCE_3000M to "3.000 m en una carrera → Luz Especial",
            AchievementId.DISTANCE_5000M to "5.000 m en una carrera → Pintura Mítica",
            AchievementId.SKY_ACROBAT to "Cruza 10 anillos aéreos",
            AchievementId.GRAZE_MASTER to "Logra 15 roces justos",
            AchievementId.GATE_GENIUS to "Resuelve 10 portales",
            AchievementId.BOSS_ESCAPER to "Escapa de 2 drones cazadores",
            AchievementId.WORLD_TRAVELER to "Visita 5 ciudades del mundo",
            AchievementId.HANGAR_COLLECTOR to "Desbloquea 3 naves en el Hangar",
            AchievementId.HIGH_ROLLER to "Alcanza 10.000 puntos en una carrera"
        ),
        qualityNames = mapOf(
            GraphicsQuality.LOW to "BAJA",
            GraphicsQuality.MEDIUM to "MEDIA",
            GraphicsQuality.HIGH to "ALTA"
        ),
        cameraNames = mapOf(
            CameraMode.DYNAMIC to "DINÁMICA",
            CameraMode.CLOSE to "CERCA",
            CameraMode.WIDE to "AMPLIA"
        ),
        callouts = mapOf(
            CalloutKind.CLOSE_CALL to "ROCE JUSTO",
            CalloutKind.GATE_CLEARED to "PASO LIBRE",
            CalloutKind.GATE_MISSED to "CARRIL ERRÓNEO",
            CalloutKind.SHIELD_SAVED to "ESCUDO ACTIVO",
            CalloutKind.MISSION_COMPLETE to "SET LISTO +1×",
            CalloutKind.CITY_ARRIVED to "LLEGANDO A",
            CalloutKind.POWERUP_PICKED to "",
            CalloutKind.EVENT_STARTED to "EVENTO",
            CalloutKind.EVENT_CLEARED to "EVENTO SUPERADO",
            CalloutKind.RAMP_LAUNCH to "¡DESPEGUE EN RAMPA!",
            CalloutKind.SKY_RING_COMBO to "ANILLO AÉREO",
            CalloutKind.BOSS_ESCAPED to "¡DRON EVADIDO!",
            CalloutKind.ZONE_ENTERED to "ZONA",
            CalloutKind.RUBBLE_VAULT to "¡ESCOMBRO SALTADO!",
            CalloutKind.UNIVERSE_SHIFT to "SALTO DIMENSIONAL"
        )
    )

    fun of(lang: AppLanguage): LocalizedText = when (lang) {
        AppLanguage.TR -> tr
        AppLanguage.EN -> en
        AppLanguage.DE -> de
        AppLanguage.ES -> es
    }

    fun formatMission(lang: AppLanguage, item: MissionItem): String {
        val t = item.target
        return when (lang) {
            AppLanguage.TR -> when (item.kind) {
                MissionKind.COLLECT_COINS -> "$t altın topla"
                MissionKind.RUN_DISTANCE -> "$t m mesafe uç"
                MissionKind.SLIDE_UNDER -> "$t kez altından geç"
                MissionKind.JUMP_COUNT -> "$t kez hover zıpla"
                MissionKind.SOLVE_GATES -> "$t geçit bulmacası çöz"
                MissionKind.CLOSE_CALLS -> "$t kez kıl payı geç"
                MissionKind.SURVIVE_EVENTS -> "$t rastgele olayı atlat"
                MissionKind.PASS_SKY_RINGS -> "$t hava halkasından geç"
            }
            AppLanguage.EN -> when (item.kind) {
                MissionKind.COLLECT_COINS -> "Collect $t coins"
                MissionKind.RUN_DISTANCE -> "Fly $t meters"
                MissionKind.SLIDE_UNDER -> "Skim under $t gantries"
                MissionKind.JUMP_COUNT -> "Hover-jump $t times"
                MissionKind.SOLVE_GATES -> "Solve $t transit gates"
                MissionKind.CLOSE_CALLS -> "Score $t close calls"
                MissionKind.SURVIVE_EVENTS -> "Survive $t street events"
                MissionKind.PASS_SKY_RINGS -> "Fly through $t sky rings"
            }
            AppLanguage.DE -> when (item.kind) {
                MissionKind.COLLECT_COINS -> "$t Münzen sammeln"
                MissionKind.RUN_DISTANCE -> "$t Meter fliegen"
                MissionKind.SLIDE_UNDER -> "$t-mal tief durchfliegen"
                MissionKind.JUMP_COUNT -> "$t-mal springen"
                MissionKind.SOLVE_GATES -> "$t Tor-Rätsel lösen"
                MissionKind.CLOSE_CALLS -> "$t knappe Manöver"
                MissionKind.SURVIVE_EVENTS -> "$t Ereignisse meistern"
                MissionKind.PASS_SKY_RINGS -> "Durch $t Luftringe fliegen"
            }
            AppLanguage.ES -> when (item.kind) {
                MissionKind.COLLECT_COINS -> "Recoge $t monedas"
                MissionKind.RUN_DISTANCE -> "Vuela $t metros"
                MissionKind.SLIDE_UNDER -> "Pasa rasante $t veces"
                MissionKind.JUMP_COUNT -> "Salta $t veces"
                MissionKind.SOLVE_GATES -> "Resuelve $t portales"
                MissionKind.CLOSE_CALLS -> "Haz $t roces justos"
                MissionKind.SURVIVE_EVENTS -> "Supera $t eventos"
                MissionKind.PASS_SKY_RINGS -> "Cruza $t anillos aéreos"
            }
        }
    }
}
