package com.cityline.game.model

/**
 * Seven iconic world-tour cities with bespoke architecture, lighting,
 * landmarks, and street atmosphere.
 */
enum class CityId(val code: String) {
    ISTANBUL("IST"),
    TOKYO("TYO"),
    PARIS("PAR"),
    NEW_YORK("NYC"),
    CAIRO("CAI"),
    LONDON("LON"),
    DUBAI("DXB")
}

data class CityPalette(
    val id: CityId,
    val skyTop: Int,
    val skyMid: Int,
    val skyHorizon: Int,
    val sunColor: Int,
    val sunGlow: Int,
    val skylineFar: Int,
    val skylineNear: Int,
    val buildingWallA: Int,
    val buildingWallB: Int,
    val buildingSideShade: Int,
    val buildingRoof: Int,
    val windowLit: Int,
    val windowDark: Int,
    val awningAccent: Int,
    val sidewalk: Int,
    val curb: Int,
    val asphaltBase: Int,
    val asphaltAlt: Int,
    val laneMarking: Int,
    val vehicleBodyA: Int,
    val vehicleBodyB: Int,
    val barricadeYellow: Int,
    val gantrySteel: Int,
    val uiAccent: Int
)

object Cities {
    val ISTANBUL = CityPalette(
        id = CityId.ISTANBUL,
        skyTop = 0xFF284B73.toInt(),
        skyMid = 0xFFD97D54.toInt(),
        skyHorizon = 0xFFF9D399.toInt(),
        sunColor = 0xFFFFF4D2.toInt(),
        sunGlow = 0x60FFB866.toInt(),
        skylineFar = 0xFF7B5768.toInt(),
        skylineNear = 0xFF4C3A51.toInt(),
        buildingWallA = 0xFFE6C8A8.toInt(),
        buildingWallB = 0xFFD37D5E.toInt(),
        buildingSideShade = 0xFF6B4C4F.toInt(),
        buildingRoof = 0xFF9E473D.toInt(),
        windowLit = 0xFFFFE59E.toInt(),
        windowDark = 0xFF403647.toInt(),
        awningAccent = 0xFFC93A3A.toInt(), // Classic crimson tram/awning red
        sidewalk = 0xFFC9B7A2.toInt(),
        curb = 0xFFEDE0CE.toInt(),
        asphaltBase = 0xFF393E4A.toInt(),
        asphaltAlt = 0xFF434957.toInt(),
        laneMarking = 0xFFF7D070.toInt(),
        vehicleBodyA = 0xFFF4B93B.toInt(), // Istanbul yellow taxi
        vehicleBodyB = 0xFFC83E37.toInt(), // Nostalgic tram red
        barricadeYellow = 0xFFFFB703.toInt(),
        gantrySteel = 0xFF2D3C4E.toInt(),
        uiAccent = 0xFFE6513B.toInt()
    )

    val TOKYO = CityPalette(
        id = CityId.TOKYO,
        skyTop = 0xFF162442.toInt(),
        skyMid = 0xFF3B4D7A.toInt(),
        skyHorizon = 0xFFE09E96.toInt(),
        sunColor = 0xFFFFE4D6.toInt(),
        sunGlow = 0x55F28482.toInt(),
        skylineFar = 0xFF39466B.toInt(),
        skylineNear = 0xFF232C47.toInt(),
        buildingWallA = 0xFF6D7B94.toInt(),
        buildingWallB = 0xFF4D5A73.toInt(),
        buildingSideShade = 0xFF2A3247.toInt(),
        buildingRoof = 0xFF384259.toInt(),
        windowLit = 0xFF9CEAEF.toInt(),
        windowDark = 0xFF20283B.toInt(),
        awningAccent = 0xFFE84855.toInt(), // Crisp crimson Tokyo signage
        sidewalk = 0xFF959EAE.toInt(),
        curb = 0xFFDCE2EC.toInt(),
        asphaltBase = 0xFF2A303D.toInt(),
        asphaltAlt = 0xFF333A4A.toInt(),
        laneMarking = 0xFFF2F5FA.toInt(), // Crisp Shibuya white stripes
        vehicleBodyA = 0xFF3A86FF.toInt(),
        vehicleBodyB = 0xFFF4F6FA.toInt(),
        barricadeYellow = 0xFFFFC300.toInt(),
        gantrySteel = 0xFF233044.toInt(),
        uiAccent = 0xFFE84855.toInt()
    )

    val PARIS = CityPalette(
        id = CityId.PARIS,
        skyTop = 0xFF4182BE.toInt(),
        skyMid = 0xFF8EC0E4.toInt(),
        skyHorizon = 0xFFF7ECE0.toInt(),
        sunColor = 0xFFFFFBF0.toInt(),
        sunGlow = 0x55FFE6B3.toInt(),
        skylineFar = 0xFF829CB5.toInt(),
        skylineNear = 0xFF5D7287.toInt(),
        buildingWallA = 0xFFECE2D0.toInt(), // Haussmann limestone
        buildingWallB = 0xFFDCCEB8.toInt(),
        buildingSideShade = 0xFF7D7B82.toInt(),
        buildingRoof = 0xFF4A5D70.toInt(), // Parisian zinc roof
        windowLit = 0xFFFFF2C2.toInt(),
        windowDark = 0xFF445261.toInt(),
        awningAccent = 0xFF2A7B5F.toInt(), // Classic Parisian metro/cafe green
        sidewalk = 0xFFC5BEB2.toInt(),
        curb = 0xFFF2ECE2.toInt(),
        asphaltBase = 0xFF434A54.toInt(),
        asphaltAlt = 0xFF4D5561.toInt(),
        laneMarking = 0xFFF8F6F2.toInt(),
        vehicleBodyA = 0xFF2D6A4F.toInt(),
        vehicleBodyB = 0xFF457B9D.toInt(),
        barricadeYellow = 0xFFF4A261.toInt(),
        gantrySteel = 0xFF2B4C3F.toInt(),
        uiAccent = 0xFF2A7B5F.toInt()
    )

    val NEW_YORK = CityPalette(
        id = CityId.NEW_YORK,
        skyTop = 0xFF2A669E.toInt(),
        skyMid = 0xFF76B1DB.toInt(),
        skyHorizon = 0xFFF4D9AD.toInt(),
        sunColor = 0xFFFFF7DC.toInt(),
        sunGlow = 0x55FFD17A.toInt(),
        skylineFar = 0xFF6B85A1.toInt(),
        skylineNear = 0xFF43576E.toInt(),
        buildingWallA = 0xFFB86B52.toInt(), // Manhattan brownstone
        buildingWallB = 0xFF7A8FA3.toInt(), // Steel skyscraper
        buildingSideShade = 0xFF444F5E.toInt(),
        buildingRoof = 0xFF3A4452.toInt(),
        windowLit = 0xFFFFEAAD.toInt(),
        windowDark = 0xFF2D3947.toInt(),
        awningAccent = 0xFF1D4E89.toInt(),
        sidewalk = 0xFFB4B9BF.toInt(),
        curb = 0xFFE3E6EA.toInt(),
        asphaltBase = 0xFF343A42.toInt(),
        asphaltAlt = 0xFF3E454F.toInt(),
        laneMarking = 0xFFFFC300.toInt(), // Manhattan double-yellow
        vehicleBodyA = 0xFFFFC300.toInt(), // NYC yellow cab
        vehicleBodyB = 0xFF5C6B7A.toInt(), // Metro bus
        barricadeYellow = 0xFFFF9F1C.toInt(),
        gantrySteel = 0xFF2E3B4A.toInt(),
        uiAccent = 0xFFF4A226.toInt()
    )

    val CAIRO = CityPalette(
        id = CityId.CAIRO,
        skyTop = 0xFF235E8C.toInt(),
        skyMid = 0xFF72ADC9.toInt(),
        skyHorizon = 0xFFF7D59C.toInt(),
        sunColor = 0xFFFFF6D6.toInt(),
        sunGlow = 0x60FFCA6B.toInt(),
        skylineFar = 0xFFC79D6D.toInt(), // Giza pyramids warm sandstone
        skylineNear = 0xFF8C684C.toInt(),
        buildingWallA = 0xFFEAD0A8.toInt(),
        buildingWallB = 0xFFD9AE7E.toInt(),
        buildingSideShade = 0xFF825D44.toInt(),
        buildingRoof = 0xFFB8885A.toInt(),
        windowLit = 0xFFFFEDB8.toInt(),
        windowDark = 0xFF4F3E35.toInt(),
        awningAccent = 0xFF1F8A9C.toInt(), // Turquoise shutter/awning accent
        sidewalk = 0xFFD4BA94.toInt(),
        curb = 0xFFF5E6CC.toInt(),
        asphaltBase = 0xFF4A4440.toInt(),
        asphaltAlt = 0xFF57504B.toInt(),
        laneMarking = 0xFFFFE194.toInt(),
        vehicleBodyA = 0xFF2A9D8F.toInt(),
        vehicleBodyB = 0xFFE76F51.toInt(),
        barricadeYellow = 0xFFE9C46A.toInt(),
        gantrySteel = 0xFF3E4A59.toInt(),
        uiAccent = 0xFF1F8A9C.toInt()
    )

    val LONDON = CityPalette(
        id = CityId.LONDON,
        skyTop = 0xFF2B4362.toInt(),
        skyMid = 0xFF8C7A85.toInt(),
        skyHorizon = 0xFFDFC7AE.toInt(),
        sunColor = 0xFFFFF0D4.toInt(),
        sunGlow = 0x55E5B88B.toInt(),
        skylineFar = 0xFF5A6577.toInt(),
        skylineNear = 0xFF394252.toInt(),
        buildingWallA = 0xFFB65347.toInt(), // Victorian red brick
        buildingWallB = 0xFFD9CFC1.toInt(), // Portland limestone
        buildingSideShade = 0xFF4A4244.toInt(),
        buildingRoof = 0xFF364252.toInt(), // Dark slate roof
        windowLit = 0xFFFFE49E.toInt(),
        windowDark = 0xFF2B3440.toInt(),
        awningAccent = 0xFFC81D25.toInt(), // Royal crimson awning
        sidewalk = 0xFFB8B2AA.toInt(),
        curb = 0xFFE6E1D9.toInt(),
        asphaltBase = 0xFF31363E.toInt(),
        asphaltAlt = 0xFF3B414B.toInt(),
        laneMarking = 0xFFF4F1E8.toInt(),
        vehicleBodyA = 0xFFD62828.toInt(), // Classic London double-decker crimson
        vehicleBodyB = 0xFF232A34.toInt(), // London black cab charcoal
        barricadeYellow = 0xFFFFB703.toInt(),
        gantrySteel = 0xFF2D3846.toInt(),
        uiAccent = 0xFFC81D25.toInt()
    )

    val DUBAI = CityPalette(
        id = CityId.DUBAI,
        skyTop = 0xFF145C8E.toInt(),
        skyMid = 0xFF4CA8C9.toInt(),
        skyHorizon = 0xFFF9E0A8.toInt(),
        sunColor = 0xFFFFF8E2.toInt(),
        sunGlow = 0x66FFD880.toInt(),
        skylineFar = 0xFF5C8AA6.toInt(),
        skylineNear = 0xFF38607C.toInt(),
        buildingWallA = 0xFF5FA8C4.toInt(), // Reflective sapphire-turquoise glass
        buildingWallB = 0xFFE2C68C.toInt(), // Champagne gold facade
        buildingSideShade = 0xFF2F5368.toInt(),
        buildingRoof = 0xFFC9A24B.toInt(), // Brushed gold crown
        windowLit = 0xFFD6F7FF.toInt(),
        windowDark = 0xFF1C384B.toInt(),
        awningAccent = 0xFF0096C7.toInt(),
        sidewalk = 0xFFD6CBB8.toInt(),
        curb = 0xFFF5EFE2.toInt(),
        asphaltBase = 0xFF383E46.toInt(),
        asphaltAlt = 0xFF434A54.toInt(),
        laneMarking = 0xFFFFDC7A.toInt(),
        vehicleBodyA = 0xFFF4F7FA.toInt(), // Pearl white supercar/cab
        vehicleBodyB = 0xFFE0A93B.toInt(), // Desert gold trim
        barricadeYellow = 0xFFFFB703.toInt(),
        gantrySteel = 0xFF294358.toInt(),
        uiAccent = 0xFF0096C7.toInt()
    )

    val ALL = listOf(ISTANBUL, TOKYO, PARIS, NEW_YORK, CAIRO, LONDON, DUBAI)

    fun byIndex(index: Int): CityPalette = ALL[Math.floorMod(index, ALL.size)]

    fun lerp(a: CityPalette, b: CityPalette, t: Float): CityPalette {
        val f = t.coerceIn(0f, 1f)
        if (f <= 0.001f) return a
        if (f >= 0.999f) return b
        return CityPalette(
            id = if (f < 0.5f) a.id else b.id,
            skyTop = lerpArgb(a.skyTop, b.skyTop, f),
            skyMid = lerpArgb(a.skyMid, b.skyMid, f),
            skyHorizon = lerpArgb(a.skyHorizon, b.skyHorizon, f),
            sunColor = lerpArgb(a.sunColor, b.sunColor, f),
            sunGlow = lerpArgb(a.sunGlow, b.sunGlow, f),
            skylineFar = lerpArgb(a.skylineFar, b.skylineFar, f),
            skylineNear = lerpArgb(a.skylineNear, b.skylineNear, f),
            buildingWallA = lerpArgb(a.buildingWallA, b.buildingWallA, f),
            buildingWallB = lerpArgb(a.buildingWallB, b.buildingWallB, f),
            buildingSideShade = lerpArgb(a.buildingSideShade, b.buildingSideShade, f),
            buildingRoof = lerpArgb(a.buildingRoof, b.buildingRoof, f),
            windowLit = lerpArgb(a.windowLit, b.windowLit, f),
            windowDark = lerpArgb(a.windowDark, b.windowDark, f),
            awningAccent = lerpArgb(a.awningAccent, b.awningAccent, f),
            sidewalk = lerpArgb(a.sidewalk, b.sidewalk, f),
            curb = lerpArgb(a.curb, b.curb, f),
            asphaltBase = lerpArgb(a.asphaltBase, b.asphaltBase, f),
            asphaltAlt = lerpArgb(a.asphaltAlt, b.asphaltAlt, f),
            laneMarking = lerpArgb(a.laneMarking, b.laneMarking, f),
            vehicleBodyA = lerpArgb(a.vehicleBodyA, b.vehicleBodyA, f),
            vehicleBodyB = lerpArgb(a.vehicleBodyB, b.vehicleBodyB, f),
            barricadeYellow = lerpArgb(a.barricadeYellow, b.barricadeYellow, f),
            gantrySteel = lerpArgb(a.gantrySteel, b.gantrySteel, f),
            uiAccent = lerpArgb(a.uiAccent, b.uiAccent, f)
        )
    }

    fun lerpArgb(c1: Int, c2: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val a1 = (c1 ushr 24) and 0xFF
        val r1 = (c1 ushr 16) and 0xFF
        val g1 = (c1 ushr 8) and 0xFF
        val b1 = c1 and 0xFF
        val a2 = (c2 ushr 24) and 0xFF
        val r2 = (c2 ushr 16) and 0xFF
        val g2 = (c2 ushr 8) and 0xFF
        val b2 = c2 and 0xFF
        return ((a1 + (a2 - a1) * f).toInt() shl 24) or
            ((r1 + (r2 - r1) * f).toInt() shl 16) or
            ((g1 + (g2 - g1) * f).toInt() shl 8) or
            (b1 + (b2 - b1) * f).toInt()
    }
}
