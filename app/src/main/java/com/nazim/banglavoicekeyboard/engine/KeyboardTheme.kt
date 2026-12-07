package com.nazim.banglavoicekeyboard.engine

import android.graphics.Color

data class KeyboardTheme(
    val id: String,
    val name: String,
    val bgColor: Int,
    val keyColor: Int,
    val fnKeyColor: Int,
    val accentColor: Int,
    val textColor: Int,
    val iconTint: Int,
    val enterTextColor: Int
)

object ThemeRegistry {
    val themes = listOf(
        KeyboardTheme(
            "dark-charcoal", "Dark Charcoal",
            Color.parseColor("#181A1D"), Color.parseColor("#2E3136"),
            Color.parseColor("#24272B"), Color.parseColor("#22C5A6"),
            Color.parseColor("#F1F3F5"), Color.parseColor("#D1D5DB"), Color.parseColor("#09221D")
        ),
        KeyboardTheme(
            "dark-teal", "Dark Teal",
            Color.parseColor("#1D2428"), Color.parseColor("#364147"),
            Color.parseColor("#2B343A"), Color.parseColor("#68C2B4"),
            Color.parseColor("#EEF3F5"), Color.parseColor("#84DCD0"), Color.parseColor("#102421")
        ),
        KeyboardTheme(
            "amoled", "AMOLED Black",
            Color.parseColor("#090B0D"), Color.parseColor("#1B2026"),
            Color.parseColor("#14181D"), Color.parseColor("#5EEAD4"),
            Color.parseColor("#F8FAFC"), Color.parseColor("#CBD5E1"), Color.parseColor("#082F2A")
        ),
        KeyboardTheme(
            "ocean-blue", "Ocean Blue",
            Color.parseColor("#131C2B"), Color.parseColor("#24344D"),
            Color.parseColor("#1C293D"), Color.parseColor("#60A5FA"),
            Color.parseColor("#EFF6FF"), Color.parseColor("#93C5FD"), Color.parseColor("#0F172A")
        ),
        KeyboardTheme(
            "clean-light", "Clean Light",
            Color.parseColor("#E5EAEF"), Color.parseColor("#FFFFFF"),
            Color.parseColor("#CFD7DF"), Color.parseColor("#0D9488"),
            Color.parseColor("#1E293B"), Color.parseColor("#334155"), Color.parseColor("#FFFFFF")
        )
    )

    fun getById(id: String): KeyboardTheme = themes.firstOrNull { it.id == id } ?: themes.first()
}
