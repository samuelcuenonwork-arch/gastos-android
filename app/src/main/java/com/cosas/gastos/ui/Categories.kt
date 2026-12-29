package com.cosas.gastos.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** `color` solo se usa en las gráficas; los íconos van en el color secundario del tema. */
data class Category(val name: String, val icon: ImageVector, val color: Color)

val CATEGORIES = listOf(
    Category("Comida", LineIcons.Utensils, Color(0xFFFF8A5B)),
    Category("Transporte", LineIcons.Car, Color(0xFF5B9BFF)),
    Category("Súper", LineIcons.Cart, Color(0xFF4CC38A)),
    Category("Hogar", LineIcons.House, Color(0xFFC792EA)),
    Category("Servicios", LineIcons.Zap, Color(0xFFFFC857)),
    Category("Entretenimiento", LineIcons.Gamepad, Color(0xFFFF6B9A)),
    Category("Salud", LineIcons.Pill, Color(0xFF4DD4C6)),
    Category("Compras", LineIcons.Bag, Color(0xFFB38BFF)),
    Category("Otros", LineIcons.Package, Color(0xFF9AA0A6)),
)

val UNCATEGORIZED = Category("Sin categoría", LineIcons.Help, Color(0xFF8A8F98))

/** Acepta tanto "Comida" como el formato viejo "🍔 Comida". */
fun categoryOf(stored: String?): Category? =
    stored?.let { s -> CATEGORIES.firstOrNull { s == it.name || s.endsWith(" ${it.name}") } }
