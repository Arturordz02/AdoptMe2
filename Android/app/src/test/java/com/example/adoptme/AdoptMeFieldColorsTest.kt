package com.example.adoptme

import androidx.compose.ui.graphics.compositeOver
import com.example.adoptme.preferences.Preferencias
import com.example.adoptme.ui.theme.calcularRatioContraste
import com.example.adoptme.ui.theme.obtenerEsquemaColores
import com.example.adoptme.ui.theme.resolverPaletaCampoTexto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdoptMeFieldColorsTest {

    private val coloresPrincipales = listOf(
        Preferencias.COLOR_VERDE,
        Preferencias.COLOR_AZUL,
        Preferencias.COLOR_MORADO
    )

    @Test
    fun temaClaro_textoPrincipalTieneContrasteSuficienteSobreSuperficie() {
        coloresPrincipales.forEach { color ->
            val esquema = obtenerEsquemaColores(usarOscuro = false, colorPrincipal = color)
            val paleta = resolverPaletaCampoTexto(esquema)

            val contrasteFocused = calcularRatioContraste(
                paleta.focusedTextColor,
                paleta.focusedContainerColor
            )
            val contrasteUnfocused = calcularRatioContraste(
                paleta.unfocusedTextColor,
                paleta.unfocusedContainerColor
            )

            assertTrue(
                "Contraste insuficiente en tema claro ($color) enfocado: $contrasteFocused",
                contrasteFocused >= 4.5
            )
            assertTrue(
                "Contraste insuficiente en tema claro ($color) sin foco: $contrasteUnfocused",
                contrasteUnfocused >= 4.5
            )
        }
    }

    @Test
    fun temaOscuro_textoPrincipalTieneContrasteSuficienteSobreSuperficie() {
        coloresPrincipales.forEach { color ->
            val esquema = obtenerEsquemaColores(usarOscuro = true, colorPrincipal = color)
            val paleta = resolverPaletaCampoTexto(esquema)

            val contrasteFocused = calcularRatioContraste(
                paleta.focusedTextColor,
                paleta.focusedContainerColor
            )
            val contrasteUnfocused = calcularRatioContraste(
                paleta.unfocusedTextColor,
                paleta.unfocusedContainerColor
            )

            assertTrue(
                "Contraste insuficiente en tema oscuro ($color) enfocado: $contrasteFocused",
                contrasteFocused >= 4.5
            )
            assertTrue(
                "Contraste insuficiente en tema oscuro ($color) sin foco: $contrasteUnfocused",
                contrasteUnfocused >= 4.5
            )
        }
    }

    @Test
    fun temaClaro_bordeNoEnfocadoEsDistintoDelFondoYVisible() {
        coloresPrincipales.forEach { color ->
            val esquema = obtenerEsquemaColores(usarOscuro = false, colorPrincipal = color)
            val paleta = resolverPaletaCampoTexto(esquema)

            assertNotEquals(
                "El borde no enfocado ($color) no debe coincidir con el fondo",
                paleta.unfocusedContainerColor,
                paleta.unfocusedBorderColor
            )

            val contrasteBorde = calcularRatioContraste(
                paleta.unfocusedBorderColor,
                paleta.unfocusedContainerColor
            )
            assertTrue(
                "El borde no enfocado en tema claro ($color) debe ser claramente visible: $contrasteBorde",
                contrasteBorde >= 3.0
            )
        }
    }

    @Test
    fun camposDeshabilitados_conservanColorDeTextoVisibleEnClaroYOscuro() {
        listOf(false, true).forEach { usarOscuro ->
            coloresPrincipales.forEach { color ->
                val esquema = obtenerEsquemaColores(usarOscuro = usarOscuro, colorPrincipal = color)
                val paleta = resolverPaletaCampoTexto(esquema)
                val fondoEfectivo = paleta.disabledContainerColor.compositeOver(esquema.surface)
                val contrasteDeshabilitado = calcularRatioContraste(
                    paleta.disabledTextColor,
                    fondoEfectivo
                )

                assertTrue(
                    "Texto deshabilitado poco visible (oscuro=$usarOscuro, color=$color): $contrasteDeshabilitado",
                    contrasteDeshabilitado >= 3.5
                )
            }
        }
    }

    @Test
    fun solucionReutilizable_respondeALosTresColoresPrincipales() {
        val verde = resolverPaletaCampoTexto(obtenerEsquemaColores(false, Preferencias.COLOR_VERDE))
        val azul = resolverPaletaCampoTexto(obtenerEsquemaColores(false, Preferencias.COLOR_AZUL))
        val morado = resolverPaletaCampoTexto(obtenerEsquemaColores(false, Preferencias.COLOR_MORADO))

        assertNotEquals(verde.focusedBorderColor, azul.focusedBorderColor)
        assertNotEquals(azul.focusedBorderColor, morado.focusedBorderColor)
        assertNotEquals(verde.focusedBorderColor, morado.focusedBorderColor)

        assertEquals(verde.focusedBorderColor, verde.cursorColor)
        assertEquals(azul.focusedBorderColor, azul.cursorColor)
        assertEquals(morado.focusedBorderColor, morado.cursorColor)
    }
}
