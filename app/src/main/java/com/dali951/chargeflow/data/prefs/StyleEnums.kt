package com.dali951.chargeflow.data.prefs

enum class AodActivationMode {
    ALWAYS_WHEN_CHARGING,
    LOCKED_AND_CHARGING,
    NEVER,
}

/** 12 Clock styles (all free & unlocked) */
enum class ClockStyle {
    OFF,
    MODERN_SANS,
    HEAVY_SLAB,
    INLINE_LINES,
    STENCIL_SERIF,
    TECH_WIDE,
    PIXEL_LIGHT,
    ROUNDED_CLEAN,
    DOT_MATRIX_BOLD,
    CONDENSED_BOLD,
    SERIF_SLAB_MONO,
    CHUNK_ROUNDED,
}

/** 34 Animated Speedometer styles (all free & unlocked) */
enum class SpeedometerStyle {
    THIN_ARC,
    THICK_RING_FULL,
    THICK_ARC_OPEN,
    RADIAL_TICKS_OPEN,
    RADIAL_BARS_FULL,
    RADIAL_BARS_OPEN,
    MINIMAL_TEXT,
    DOTTED_CIRCLE,
    DOUBLE_DOT_ARCH,
    TRIPLE_WAVE,
    SIDE_MATRIX,
    BOTTOM_ARCS_STACK,
    TAPERED_DOT_RING,
    SPIRAL_VORTEX,
    DENSE_DASH_RING,
    VERTICAL_CAPSULE,
    LIQUID_SPHERE,
    DASHED_SQUIRCLE,
    HEART_OUTLINE,
    HORIZONTAL_BAR,
    LIVE_WAVEFORM,
    DUAL_CONCENTRIC_RING,
    CORNER_BRACKETS,
    INVERTED_FUNNEL,
    ORGANIC_DOUBLE_RING,
    BLOB_WAVE,
    BRAIDED_RING,
    ORBITAL_SWIRL,
    OFFSET_TRIPLE_RINGS,
    ANALOG_GAUGE,
    STACKED_BARS,
    EQUALIZER_BARS,
    ATOM_ORBITS,
    SPIROGRAPH_FLOWER,
}

/** 11 Battery Details layouts (all free & unlocked) */
enum class BatteryDetailsStyle {
    SUBTLE_CARDS,
    OUTLINED_CARDS,
    TOP_LABEL_CARDS,
    ICON_OUTLINED_CARDS,
    CORNER_BRACKET_CARDS,
    ICON_FILLED_CARDS,
    SINGLE_PILL,
    CIRCULAR_BADGES,
    MINIMAL_TOP_RULE,
    MONO_LABELED_CARDS,
    INLINE_ROW,
}

/** 10 Speedometer colors (all free & unlocked) */
enum class SpeedometerColor(val argb: Long, val isGradient: Boolean = false) {
    DYNAMIC_GRADIENT(0xFF76FF03, isGradient = true),
    PINK(0xFFF50057),
    PURPLE(0xFFD500F9),
    DEEP_PURPLE(0xFF651FFF),
    BLUE(0xFF2979FF),
    CYAN(0xFF00E5FF),
    TEAL(0xFF1DE9B6),
    LIME(0xFF76FF03),
    AMBER(0xFFFFC400),
    WHITE(0xFFFFFFFF),
}

enum class AodMetric {
    TEMP,
    VOLTAGE,
    WATTAGE,
    CURRENT,
    ESTIMATE,
    CHARGING_TIME,
}

enum class DateFormatOption(val pattern: String, val sampleLabel: String) {
    EEE_MMM_D("EEE, MMM d", "Tue, Sept 7 (Weekday, Abbrev Month Day)"),
    EEE_MMM_D_YYYY("EEE, MMM d, yyyy", "Tue, Sept 7, 2024 (Weekday, Abbrev Month Day, Year)"),
    MMM_D_YYYY("MMM d, yyyy", "Sept 7, 2024 (Abbrev Month Day, Year)"),
    MMMM_D_YYYY("MMMM d, yyyy", "September 7, 2024 (Month Day, Year)"),
    D_MMM_YYYY("d MMM yyyy", "7 Sept 2024 (Day Abbrev Month Year)"),
    YYYY_MM_DD("yyyy-MM-dd", "2024-09-07 (Year-Month-Day)"),
    DD_MM_YYYY_SLASH("dd/MM/yyyy", "07/09/2024 (Day/Month/Year)"),
    MM_DD_YYYY_SLASH("MM/dd/yyyy", "09/07/2024 (Month/Day/Year)"),
    EEE_D_MMM_YYYY("EEE, d MMM yyyy", "Tue, 7 Sept 2024 (Weekday, Day Month Year)"),
    D_MMMM_YYYY("d MMMM yyyy", "7 September 2024 (Day Month Year)"),
    YYYY_MM_DD_SLASH("yyyy/MM/dd", "2024/09/07 (Year/Month/Day)"),
    DD_MM_YYYY_DASH("dd-MM-yyyy", "07-09-2024 (Day-Month-Year)"),
    MM_DD_YYYY_DASH("MM-dd-yyyy", "09-07-2024 (Month-Day-Year)"),
    EEEE_MMMM_D("EEEE, MMMM d", "Tuesday, September 7 (Full Weekday & Month)"),
}

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
}

enum class TempUnit {
    CELSIUS,
    FAHRENHEIT,
}

enum class NotifMetric {
    PERCENT,
    WATTAGE,
    CURRENT,
    VOLTAGE,
    TEMPERATURE,
    ESTIMATE,
    STATUS,
}
