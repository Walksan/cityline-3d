package com.cityline.game.i18n

import com.cityline.game.model.CalloutKind
import com.cityline.game.model.CameraMode
import com.cityline.game.model.CityId
import com.cityline.game.model.GraphicsQuality
import com.cityline.game.model.HoverCraftModel
import com.cityline.game.model.MissionItem
import com.cityline.game.model.MissionKind
import com.cityline.game.model.PowerUpType
import com.cityline.game.model.RandomEventType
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
    val cityNames: Map<CityId, String>,
    val upgradeNames: Map<UpgradeId, String>,
    val upgradeDescs: Map<UpgradeId, String>,
    val powerUpShort: Map<PowerUpType, String>,
    val craftNames: Map<HoverCraftModel, String>,
    val craftDescs: Map<HoverCraftModel, String>,
    val eventNames: Map<RandomEventType, String>,
    val eventBadges: Map<RandomEventType, String>,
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
        on = "AÇIK",
        off = "KAPALI",
        steerHint = "Serbestçe sağa-sola kaydır",
        jumpHint = "Yukarı kaydır: Hover Zıpla",
        slideHint = "Aşağı kaydır: Alçal ve Altından Geç",
        upgradesTab = "SİSTEMLER",
        craftsTab = "ARAÇLAR",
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
        cityNames = mapOf(
            CityId.ISTANBUL to "İSTANBUL",
            CityId.TOKYO to "TOKYO",
            CityId.PARIS to "PARİS",
            CityId.NEW_YORK to "NEW YORK",
            CityId.CAIRO to "KAHİRE"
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
            PowerUpType.TURBO to "TURBO"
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
            RandomEventType.CITY_BLACKOUT to "GECE KESİNTİSİ"
        ),
        eventBadges = mapOf(
            RandomEventType.RAIN_STORM to "+50% SKOR",
            RandomEventType.RUSH_CONVOY to "EXTRA ALTIN",
            RandomEventType.TREASURE_DRONE to "ALTIN YAĞMURU",
            RandomEventType.TAILWIND_SURGE to "DÜŞÜK YERÇEKİMİ",
            RandomEventType.ROADWORK_GAUNTLET to "KALKAN ÖDÜLLÜ",
            RandomEventType.CITY_BLACKOUT to "2× ALTIN"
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
            CalloutKind.EVENT_CLEARED to "OLAY ATLATILDI"
        )
    )

    private val en = LocalizedText(
        subtitle = "3D WORLD-TOUR HOVER RUNNER",
        play = "LAUNCH",
        shop = "HANGAR",
        missions = "MISSIONS",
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
        on = "ON",
        off = "OFF",
        steerHint = "Drag freely left or right",
        jumpHint = "Swipe up: Hover Jump",
        slideHint = "Swipe down: Aero-Skim under",
        upgradesTab = "SYSTEMS",
        craftsTab = "CRAFTS",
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
        cityNames = mapOf(
            CityId.ISTANBUL to "ISTANBUL",
            CityId.TOKYO to "TOKYO",
            CityId.PARIS to "PARIS",
            CityId.NEW_YORK to "NEW YORK",
            CityId.CAIRO to "CAIRO"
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
            PowerUpType.TURBO to "TURBO"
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
            RandomEventType.CITY_BLACKOUT to "NIGHT BLACKOUT"
        ),
        eventBadges = mapOf(
            RandomEventType.RAIN_STORM to "+50% SCORE",
            RandomEventType.RUSH_CONVOY to "BONUS COINS",
            RandomEventType.TREASURE_DRONE to "COIN SHOWER",
            RandomEventType.TAILWIND_SURGE to "LOW GRAVITY",
            RandomEventType.ROADWORK_GAUNTLET to "SHIELD REWARD",
            RandomEventType.CITY_BLACKOUT to "2× COINS"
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
            CalloutKind.EVENT_CLEARED to "EVENT CLEARED"
        )
    )

    private val de = LocalizedText(
        subtitle = "3D WELTREISE-HOVER-RUNNER",
        play = "STARTEN",
        shop = "HANGAR",
        missions = "MISSIONEN",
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
        on = "AN",
        off = "AUS",
        steerHint = "Frei nach links oder rechts ziehen",
        jumpHint = "Nach oben wischen: Hover-Sprung",
        slideHint = "Nach unten wischen: Tiefflug",
        upgradesTab = "SYSTEME",
        craftsTab = "GLEITER",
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
        cityNames = mapOf(
            CityId.ISTANBUL to "ISTANBUL",
            CityId.TOKYO to "TOKIO",
            CityId.PARIS to "PARIS",
            CityId.NEW_YORK to "NEW YORK",
            CityId.CAIRO to "KAIRO"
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
            PowerUpType.TURBO to "TURBO"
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
            RandomEventType.CITY_BLACKOUT to "STROMAUSFALL"
        ),
        eventBadges = mapOf(
            RandomEventType.RAIN_STORM to "+50% PUNKTE",
            RandomEventType.RUSH_CONVOY to "EXTRA MÜNZEN",
            RandomEventType.TREASURE_DRONE to "MÜNZREGEN",
            RandomEventType.TAILWIND_SURGE to "LEICHTER FLUG",
            RandomEventType.ROADWORK_GAUNTLET to "SCHILD-BONUS",
            RandomEventType.CITY_BLACKOUT to "2× MÜNZEN"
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
            CalloutKind.EVENT_CLEARED to "ÜBERSTANDEN"
        )
    )

    private val es = LocalizedText(
        subtitle = "CARRERA 3D HOVER POR CIUDADES",
        play = "DESPEGAR",
        shop = "HANGAR",
        missions = "MISIONES",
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
        on = "SÍ",
        off = "NO",
        steerHint = "Desliza libremente a los lados",
        jumpHint = "Desliza arriba: Salto Hover",
        slideHint = "Desliza abajo: Vuelo rasante",
        upgradesTab = "SISTEMAS",
        craftsTab = "NAVES",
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
        cityNames = mapOf(
            CityId.ISTANBUL to "ESTAMBUL",
            CityId.TOKYO to "TOKIO",
            CityId.PARIS to "PARÍS",
            CityId.NEW_YORK to "NUEVA YORK",
            CityId.CAIRO to "EL CAIRO"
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
            PowerUpType.TURBO to "TURBO"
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
            RandomEventType.CITY_BLACKOUT to "APAGÓN NOCTURNO"
        ),
        eventBadges = mapOf(
            RandomEventType.RAIN_STORM to "+50% PUNTOS",
            RandomEventType.RUSH_CONVOY to "MONEDAS EXTRA",
            RandomEventType.TREASURE_DRONE to "LLUVIA DE ORO",
            RandomEventType.TAILWIND_SURGE to "BAJA GRAVEDAD",
            RandomEventType.ROADWORK_GAUNTLET to "PREMIO ESCUDO",
            RandomEventType.CITY_BLACKOUT to "2× MONEDAS"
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
            CalloutKind.EVENT_CLEARED to "EVENTO SUPERADO"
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
            }
            AppLanguage.EN -> when (item.kind) {
                MissionKind.COLLECT_COINS -> "Collect $t coins"
                MissionKind.RUN_DISTANCE -> "Fly $t meters"
                MissionKind.SLIDE_UNDER -> "Skim under $t gantries"
                MissionKind.JUMP_COUNT -> "Hover-jump $t times"
                MissionKind.SOLVE_GATES -> "Solve $t transit gates"
                MissionKind.CLOSE_CALLS -> "Score $t close calls"
                MissionKind.SURVIVE_EVENTS -> "Survive $t street events"
            }
            AppLanguage.DE -> when (item.kind) {
                MissionKind.COLLECT_COINS -> "$t Münzen sammeln"
                MissionKind.RUN_DISTANCE -> "$t Meter fliegen"
                MissionKind.SLIDE_UNDER -> "$t-mal tief durchfliegen"
                MissionKind.JUMP_COUNT -> "$t-mal springen"
                MissionKind.SOLVE_GATES -> "$t Tor-Rätsel lösen"
                MissionKind.CLOSE_CALLS -> "$t knappe Manöver"
                MissionKind.SURVIVE_EVENTS -> "$t Ereignisse meistern"
            }
            AppLanguage.ES -> when (item.kind) {
                MissionKind.COLLECT_COINS -> "Recoge $t monedas"
                MissionKind.RUN_DISTANCE -> "Vuela $t metros"
                MissionKind.SLIDE_UNDER -> "Pasa rasante $t veces"
                MissionKind.JUMP_COUNT -> "Salta $t veces"
                MissionKind.SOLVE_GATES -> "Resuelve $t portales"
                MissionKind.CLOSE_CALLS -> "Haz $t roces justos"
                MissionKind.SURVIVE_EVENTS -> "Supera $t eventos"
            }
        }
    }
}
