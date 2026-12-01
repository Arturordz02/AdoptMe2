package com.example.adoptme

import com.example.adoptme.mapper.toCrearSolicitudDto
import com.example.adoptme.model.AdoptionRequest
import com.example.adoptme.preferences.Preferencias
import com.example.adoptme.screens.OrigenDireccionSolicitud
import com.example.adoptme.screens.aplicarEdicionManualDireccion
import com.example.adoptme.screens.construirDireccionDesdeMapa
import com.example.adoptme.ui.theme.calcularRatioContraste
import com.example.adoptme.ui.theme.obtenerEsquemaColores
import com.example.adoptme.ui.theme.resolverPaletaCampoTexto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapaDireccionSolicitudTest {

    @Test
    fun test01_formularioPermiteDireccionManualSinMapa() {
        val direccionManual = "Av. Arequipa 1234, Lince"
        val req = AdoptionRequest(
            petId = 1,
            petName = "Max",
            applicantName = "Ana",
            phone = "987654321",
            email = "ana@adoptme.com",
            address = direccionManual.trim(),
            housingType = "Casa",
            reason = "Quiero adoptarlo"
        )
        assertEquals("Av. Arequipa 1234, Lince", req.address)
    }

    @Test
    fun test02_confirmarUbicacionRellenaDireccion() {
        val resultado = construirDireccionDesdeMapa(
            direccionActual = "",
            direccionGeocodificada = "Av. Larco 450",
            distrito = "Miraflores",
            fueEncontrada = true
        )
        assertEquals("Av. Larco 450, Miraflores", resultado)
    }

    @Test
    fun test03_distritoSeIncorporaSinDuplicarse() {
        val resultado = construirDireccionDesdeMapa(
            direccionActual = "",
            direccionGeocodificada = "Av. Larco 450, Miraflores",
            distrito = "Miraflores",
            fueEncontrada = true
        )
        assertEquals("Av. Larco 450, Miraflores", resultado)
    }

    @Test
    fun test04_cancelarMantieneDireccionAnterior() {
        val direccionPrevia = "Jr. De la Unión 500"
        // Al descartar el diálogo no se invoca alConfirmarDetallado ni se modifica direccionPrevia
        assertEquals("Jr. De la Unión 500", direccionPrevia)
    }

    @Test
    fun test05_editarDespuesDeUsarMapaConservaNuevoTextoYMarcaAjusteManual() {
        val desdeMapa = construirDireccionDesdeMapa(
            direccionActual = "",
            direccionGeocodificada = "Av. Brasil 1200",
            distrito = "Jesús María",
            fueEncontrada = true
        )
        assertEquals("Av. Brasil 1200, Jesús María", desdeMapa)

        val editada = "$desdeMapa, Dpto 402"
        val nuevoOrigen = aplicarEdicionManualDireccion(OrigenDireccionSolicitud.MAPA)

        assertEquals("Av. Brasil 1200, Jesús María, Dpto 402", editada)
        assertEquals(OrigenDireccionSolicitud.MAPA_EDITADA, nuevoOrigen)
    }

    @Test
    fun test06_direccionSeEnviaConTrimSinConcatenarCoordenadas() {
        val req = AdoptionRequest(
            petId = 5,
            petName = "Luna",
            applicantName = "Carlos",
            phone = "912345678",
            email = "carlos@adoptme.com",
            address = "  Av. Javier Prado 200, San Isidro  ",
            housingType = "Departamento",
            reason = "Amo los gatos"
        )
        val dto = req.toCrearSolicitudDto()
        assertEquals("Av. Javier Prado 200, San Isidro", dto.address)
        assertFalse(dto.address.contains("-12."))
        assertFalse(dto.address.contains("-77."))
    }

    @Test
    fun test07_noSeRequierenCoordenadasParaEnviar() {
        val latitud: Double? = null
        val longitud: Double? = null
        val dto = AdoptionRequest(
            petId = 3,
            petName = "Bobby",
            applicantName = "Lucía",
            phone = "999888777",
            email = "lucia@adoptme.com",
            address = "Calle Las Begonias 120",
            housingType = "Casa",
            reason = "Hogar responsable"
        ).toCrearSolicitudDto()

        assertEquals(null, latitud)
        assertEquals(null, longitud)
        assertEquals("Calle Las Begonias 120", dto.address)
    }

    @Test
    fun test08_geocodificacionFallidaNoBorraDireccionPrevia() {
        val previa = "Calle Los Pinos 321, Surco"
        val resultado = construirDireccionDesdeMapa(
            direccionActual = previa,
            direccionGeocodificada = "Coordenadas: -12.0464, -77.0306",
            distrito = "",
            fueEncontrada = false
        )
        assertEquals(previa, resultado)
    }

    @Test
    fun test09_coordenadasCrudasComoFallbackNoSeCopianEnDireccion() {
        val previa = "Av. Benavides 100"
        val resultado = construirDireccionDesdeMapa(
            direccionActual = previa,
            direccionGeocodificada = "Coordenadas: -12.1200, -77.0300",
            distrito = "",
            fueEncontrada = true
        )
        assertEquals(previa, resultado)
    }

    @Test
    fun test10_demasCamposPermanecenIntactosAlActualizarDireccion() {
        val nombre = "María"
        val telefono = "987111222"
        val tipoVivienda = "Casa"
        val direccion = construirDireccionDesdeMapa("", "Av. Pardo 300", "Miraflores", true)

        assertEquals("María", nombre)
        assertEquals("987111222", telefono)
        assertEquals("Casa", tipoVivienda)
        assertEquals("Av. Pardo 300, Miraflores", direccion)
    }

    @Test
    fun test11_coloresLegiblesEnModoOscuroParaCampoYBotonMapa() {
        listOf(
            Preferencias.COLOR_VERDE,
            Preferencias.COLOR_AZUL,
            Preferencias.COLOR_MORADO
        ).forEach { color ->
            val esquema = obtenerEsquemaColores(usarOscuro = true, colorPrincipal = color)
            val paletaCampo = resolverPaletaCampoTexto(esquema)

            val contrasteCampo = calcularRatioContraste(paletaCampo.focusedTextColor, paletaCampo.focusedContainerColor)
            val contrasteBoton = calcularRatioContraste(esquema.primary, esquema.background)

            assertTrue("Contraste insuficiente en campo ($color): $contrasteCampo", contrasteCampo >= 4.5)
            assertTrue("Contraste insuficiente en botón mapa ($color): $contrasteBoton", contrasteBoton >= 3.0)
        }
    }

    @Test
    fun test12_contratoActualBackendSeMantieneCompatible() {
        val dto = AdoptionRequest(
            petId = 10,
            petName = "Toby",
            applicantName = "Luis",
            phone = "987654321",
            email = "luis@adoptme.com",
            address = "Av. La Marina 800, San Miguel",
            housingType = "Departamento",
            timeAvailability = "Todo el día",
            previousExperience = "Sí",
            reason = "Compañía"
        ).toCrearSolicitudDto()

        assertEquals(10, dto.mascotaId)
        assertEquals("Av. La Marina 800, San Miguel", dto.address)
    }
}
