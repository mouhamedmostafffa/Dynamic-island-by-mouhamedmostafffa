package com.example.dynamicisland.data

data class IslandTheme(val name: String, val bg: Int, val accent: Int, val opacity: Float, val shape: Int)

private fun c(v: Long): Int = v.toInt()

val ISLAND_THEMES = listOf(
    IslandTheme("كلاسيك", c(0xFF000000), c(0xFF4DA3FF), 1f, 0),
    IslandTheme("منتصف الليل", c(0xFF0B1026), c(0xFF7C9CFF), 1f, 0),
    IslandTheme("بنفسجي", c(0xFF1A0B2E), c(0xFFB57BFF), 1f, 1),
    IslandTheme("أخضر", c(0xFF06210F), c(0xFF34C759), 1f, 0),
    IslandTheme("أحمر", c(0xFF2A0707), c(0xFFFF453A), 1f, 1),
    IslandTheme("زجاجي", c(0xFF1C1C1E), c(0xFFFFFFFF), 0.75f, 1),
    IslandTheme("نوتش", c(0xFF000000), c(0xFF4DA3FF), 1f, 3),
)

val SWATCHES = listOf(
    c(0xFF000000), c(0xFF1C1C1E), c(0xFF0B1026), c(0xFF1A0B2E),
    c(0xFF06210F), c(0xFF2A0707), c(0xFF4DA3FF), c(0xFF34C759),
    c(0xFFFF9F0A), c(0xFFFF453A), c(0xFFB57BFF), c(0xFFFFFFFF),
)
