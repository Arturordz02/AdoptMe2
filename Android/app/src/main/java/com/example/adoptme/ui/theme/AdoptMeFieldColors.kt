package com.example.adoptme.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Paleta explícita y accesible para campos de texto [OutlinedTextField] en AdoptMe.
 * Centraliza los colores para todos los estados (normal, enfocado, error y deshabilitado)
 * derivándolos de [ColorScheme] para garantizar legibilidad en tema claro, oscuro y sistema.
 */
data class PaletaCampoTexto(
    val focusedTextColor: Color,
    val unfocusedTextColor: Color,
    val disabledTextColor: Color,
    val errorTextColor: Color,
    val focusedContainerColor: Color,
    val unfocusedContainerColor: Color,
    val disabledContainerColor: Color,
    val cursorColor: Color,
    val errorCursorColor: Color,
    val focusedLabelColor: Color,
    val unfocusedLabelColor: Color,
    val disabledLabelColor: Color,
    val errorLabelColor: Color,
    val focusedPlaceholderColor: Color,
    val unfocusedPlaceholderColor: Color,
    val disabledPlaceholderColor: Color,
    val focusedLeadingIconColor: Color,
    val unfocusedLeadingIconColor: Color,
    val disabledLeadingIconColor: Color,
    val focusedTrailingIconColor: Color,
    val unfocusedTrailingIconColor: Color,
    val focusedBorderColor: Color,
    val unfocusedBorderColor: Color,
    val disabledBorderColor: Color,
    val errorBorderColor: Color
)

/**
 * Resuelve la [PaletaCampoTexto] a partir de un [ColorScheme] de Material 3.
 */
fun resolverPaletaCampoTexto(colorScheme: ColorScheme): PaletaCampoTexto {
    return PaletaCampoTexto(
        focusedTextColor = colorScheme.onSurface,
        unfocusedTextColor = colorScheme.onSurface,
        disabledTextColor = colorScheme.onSurface.copy(alpha = 0.65f),
        errorTextColor = colorScheme.onSurface,
        focusedContainerColor = colorScheme.surface,
        unfocusedContainerColor = colorScheme.surface,
        disabledContainerColor = colorScheme.surfaceVariant.copy(alpha = 0.50f),
        cursorColor = colorScheme.primary,
        errorCursorColor = colorScheme.error,
        focusedLabelColor = colorScheme.primary,
        unfocusedLabelColor = colorScheme.onSurfaceVariant,
        disabledLabelColor = colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
        errorLabelColor = colorScheme.error,
        focusedPlaceholderColor = colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
        unfocusedPlaceholderColor = colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
        disabledPlaceholderColor = colorScheme.onSurfaceVariant.copy(alpha = 0.58f),
        focusedLeadingIconColor = colorScheme.primary,
        unfocusedLeadingIconColor = colorScheme.onSurfaceVariant,
        disabledLeadingIconColor = colorScheme.onSurfaceVariant.copy(alpha = 0.58f),
        focusedTrailingIconColor = colorScheme.primary,
        unfocusedTrailingIconColor = colorScheme.onSurfaceVariant,
        focusedBorderColor = colorScheme.primary,
        unfocusedBorderColor = colorScheme.outline,
        disabledBorderColor = colorScheme.outline.copy(alpha = 0.60f),
        errorBorderColor = colorScheme.error
    )
}

/**
 * Calcula la luminancia relativa WCAG 2.1 de un [Color] opaco o compuesto sobre [fondo].
 */
fun calcularLuminanciaRelativa(color: Color, fondo: Color = Color.White): Double {
    val compuesto = if (color.alpha < 1f) color.compositeOver(fondo) else color
    fun canal(c: Float): Double {
        val d = c.toDouble()
        return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * canal(compuesto.red) +
        0.7152 * canal(compuesto.green) +
        0.0722 * canal(compuesto.blue)
}

/**
 * Calcula el ratio de contraste WCAG 2.1 entre [primerPlano] y [fondo].
 */
fun calcularRatioContraste(primerPlano: Color, fondo: Color): Double {
    val l1 = calcularLuminanciaRelativa(primerPlano, fondo)
    val l2 = calcularLuminanciaRelativa(fondo, Color.White)
    val mayor = max(l1, l2)
    val menor = min(l1, l2)
    return (mayor + 0.05) / (menor + 0.05)
}

/**
 * Colores reutilizables para [androidx.compose.material3.OutlinedTextField] en toda la app AdoptMe.
 */
@Composable
fun adoptMeOutlinedTextFieldColors(): TextFieldColors {
    val paleta = resolverPaletaCampoTexto(MaterialTheme.colorScheme)
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = paleta.focusedTextColor,
        unfocusedTextColor = paleta.unfocusedTextColor,
        disabledTextColor = paleta.disabledTextColor,
        errorTextColor = paleta.errorTextColor,
        focusedContainerColor = paleta.focusedContainerColor,
        unfocusedContainerColor = paleta.unfocusedContainerColor,
        disabledContainerColor = paleta.disabledContainerColor,
        cursorColor = paleta.cursorColor,
        errorCursorColor = paleta.errorCursorColor,
        focusedLabelColor = paleta.focusedLabelColor,
        unfocusedLabelColor = paleta.unfocusedLabelColor,
        disabledLabelColor = paleta.disabledLabelColor,
        errorLabelColor = paleta.errorLabelColor,
        focusedPlaceholderColor = paleta.focusedPlaceholderColor,
        unfocusedPlaceholderColor = paleta.unfocusedPlaceholderColor,
        disabledPlaceholderColor = paleta.disabledPlaceholderColor,
        focusedLeadingIconColor = paleta.focusedLeadingIconColor,
        unfocusedLeadingIconColor = paleta.unfocusedLeadingIconColor,
        disabledLeadingIconColor = paleta.disabledLeadingIconColor,
        focusedTrailingIconColor = paleta.focusedTrailingIconColor,
        unfocusedTrailingIconColor = paleta.unfocusedTrailingIconColor,
        focusedBorderColor = paleta.focusedBorderColor,
        unfocusedBorderColor = paleta.unfocusedBorderColor,
        disabledBorderColor = paleta.disabledBorderColor,
        errorBorderColor = paleta.errorBorderColor
    )
}

/**
 * Paleta semántica para tarjetas de estado vacío del catálogo en tema claro y oscuro.
 */
data class PaletaEstadoVacio(
    val containerColor: Color,
    val borderColor: Color,
    val iconTint: Color,
    val titleColor: Color,
    val buttonContainerColor: Color,
    val buttonContentColor: Color
)

/**
 * Resuelve los colores semánticos del estado vacío a partir del [ColorScheme] activo.
 */
fun resolverPaletaEstadoVacio(colorScheme: ColorScheme): PaletaEstadoVacio {
    // AdoptMeGreen (#2FA88A) con texto blanco tiene contraste ~2.97:1; AdoptTealDark (#1D7A6B) supera 5.1:1
    val botonFondo = if (colorScheme.primary == AdoptMeGreen) AdoptTealDark else colorScheme.primary
    return PaletaEstadoVacio(
        containerColor = colorScheme.surface,
        borderColor = colorScheme.outline,
        iconTint = colorScheme.onSurfaceVariant,
        titleColor = colorScheme.onSurface,
        buttonContainerColor = botonFondo,
        buttonContentColor = colorScheme.onPrimary
    )
}

/**
 * Devuelve un color de texto accesible (>= 4.5:1) sobre un color de marca dado.
 */
fun resolverContenidoContrasteMarca(fondo: Color): Color {
    val oscuro = Color(0xFF191615)
    return if (calcularRatioContraste(Color.White, fondo) >= 4.5) {
        Color.White
    } else {
        oscuro
    }
}
