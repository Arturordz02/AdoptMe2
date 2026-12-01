package com.example.adoptme

import com.example.adoptme.mapper.toDomain
import com.example.adoptme.model.AdoptionRequest
import com.example.adoptme.model.SolicitudResponseDto
import com.example.adoptme.preferences.Preferencias
import com.example.adoptme.screens.FiltroSolicitudCentro
import com.example.adoptme.screens.construirDtoAprobacionCentro
import com.example.adoptme.screens.construirDtoRechazoCentro
import com.example.adoptme.screens.contarSolicitudesActivasCentro
import com.example.adoptme.screens.esSolicitudTerminal
import com.example.adoptme.screens.filtrarSolicitudesCentro
import com.example.adoptme.screens.formatearFechaSolicitud
import com.example.adoptme.screens.resolverBloqueObservacionAdoptante
import com.example.adoptme.screens.resolverMensajeErrorSolicitudCentro
import com.example.adoptme.screens.validarMotivoRechazoCentro
import com.example.adoptme.ui.theme.calcularRatioContraste
import com.example.adoptme.ui.theme.obtenerEsquemaColores
import com.example.adoptme.ui.theme.resolverPaletaCampoTexto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SolicitudesCentroAndroidTest {

    @Test
    fun test01_mapeoCorrectoDeRespuestaDelCentro() {
        val dto = SolicitudResponseDto(
            id = 42,
            mascotaId = 7,
            adoptanteId = 15,
            petName = "Max",
            petSpecies = "Perro",
            applicantName = "Lucía Pérez",
            phone = "987654321",
            email = "lucia@adoptme.com",
            address = "Av. Arequipa 100",
            housingType = "Casa con patio",
            timeAvailability = "Tardes",
            previousExperience = "Sí, 5 años",
            reason = "Quiero darle un hogar",
            status = "Pendiente",
            observacion = "En espera",
            fechaSolicitud = "2026-11-30T18:20:00Z"
        )

        val dominio = dto.toDomain()
        assertEquals(42, dominio.id)
        assertEquals(7, dominio.petId)
        assertEquals("Max", dominio.petName)
        assertEquals("Lucía Pérez", dominio.applicantName)
        assertEquals("Pendiente", dominio.status)
        assertEquals("En espera", dominio.observacion)
        assertEquals("30/11/2026", formatearFechaSolicitud(dominio.fechaSolicitud))
    }

    @Test
    fun test02_ordenYFiltrosDeSolicitudes() {
        val lista = listOf(
            AdoptionRequest(id = 3, petName = "A", status = "Pendiente"),
            AdoptionRequest(id = 2, petName = "B", status = "En revisión"),
            AdoptionRequest(id = 1, petName = "C", status = "Aprobada"),
            AdoptionRequest(id = 0, petName = "D", status = "Rechazada")
        )

        assertEquals(2, contarSolicitudesActivasCentro(lista))
        assertEquals(4, filtrarSolicitudesCentro(lista, FiltroSolicitudCentro.TODAS).size)
        assertEquals(listOf(3, 2), filtrarSolicitudesCentro(lista, FiltroSolicitudCentro.PENDIENTES).map { it.id })
        assertEquals(listOf(1), filtrarSolicitudesCentro(lista, FiltroSolicitudCentro.APROBADAS).map { it.id })
        assertEquals(listOf(0), filtrarSolicitudesCentro(lista, FiltroSolicitudCentro.RECHAZADAS).map { it.id })
    }

    @Test
    fun test03_estadoVacioSinSolicitudes() {
        val vacia = emptyList<AdoptionRequest>()
        assertEquals(0, contarSolicitudesActivasCentro(vacia))
        assertTrue(filtrarSolicitudesCentro(vacia, FiltroSolicitudCentro.TODAS).isEmpty())
    }

    @Test
    fun test04_motivoMenorDe5Caracteres_rechazadoLocalmente() {
        assertFalse(validarMotivoRechazoCentro("").first)
        assertFalse(validarMotivoRechazoCentro("    ").first)
        assertFalse(validarMotivoRechazoCentro("  abc ").first)
        assertFalse(validarMotivoRechazoCentro("1234").first)
    }

    @Test
    fun test05_motivoValido_recortadoAntesDeEnviar() {
        val (esValido, error) = validarMotivoRechazoCentro("  No cumple requisitos  ")
        assertTrue(esValido)
        assertNull(error)

        val dto = construirDtoRechazoCentro("  No cumple requisitos  ")
        assertEquals("Rechazada", dto.status)
        assertEquals("No cumple requisitos", dto.observacion)
    }

    @Test
    fun test06_aprobacionEnviaEstadoAprobada() {
        val dto = construirDtoAprobacionCentro()
        assertEquals("Aprobada", dto.status)
        assertNull(dto.observacion)
    }

    @Test
    fun test07_rechazoEnviaEstadoYObservacion() {
        val dto = construirDtoRechazoCentro("Falta malla de seguridad")
        assertEquals("Rechazada", dto.status)
        assertEquals("Falta malla de seguridad", dto.observacion)
    }

    @Test
    fun test08_solicitudTerminalNoPermiteAcciones() {
        assertTrue(esSolicitudTerminal("Aprobada"))
        assertTrue(esSolicitudTerminal("aprobada"))
        assertTrue(esSolicitudTerminal("Rechazada"))
        assertFalse(esSolicitudTerminal("Pendiente"))
        assertFalse(esSolicitudTerminal("En revisión"))
    }

    @Test
    fun test09_exitoActualizaEstadoLocal() {
        val lista = mutableListOf(
            AdoptionRequest(id = 10, petName = "Max", status = "Pendiente"),
            AdoptionRequest(id = 11, petName = "Luna", status = "Pendiente")
        )
        val actualizada = lista[0].copy(status = "Aprobada")
        val idx = lista.indexOfFirst { it.id == 10 }
        lista[idx] = actualizada

        assertEquals("Aprobada", lista[0].status)
        assertEquals(1, contarSolicitudesActivasCentro(lista))
    }

    @Test
    fun test10_errorHttpConservaDatosYDevuelveMensajeClaro() {
        val original = listOf(AdoptionRequest(id = 10, petName = "Max", status = "Pendiente"))
        assertTrue(resolverMensajeErrorSolicitudCentro(401).contains("sesión", ignoreCase = true))
        assertTrue(resolverMensajeErrorSolicitudCentro(403).contains("permiso", ignoreCase = true))
        assertTrue(resolverMensajeErrorSolicitudCentro(404).contains("existe", ignoreCase = true))
        assertTrue(resolverMensajeErrorSolicitudCentro(409).contains("conflicto", ignoreCase = true))
        assertEquals("Pendiente", original[0].status)
    }

    @Test
    fun test11_observacionVisibleParaAdoptanteConEtiquetaCorrecta() {
        val rechazo = resolverBloqueObservacionAdoptante("Rechazada", "  Espacio insuficiente  ")
        assertNotNull(rechazo)
        assertEquals("Motivo del rechazo", rechazo!!.first)
        assertEquals("Espacio insuficiente", rechazo.second)

        val otro = resolverBloqueObservacionAdoptante("En revisión", "Entrevista programada")
        assertNotNull(otro)
        assertEquals("Observación del centro", otro!!.first)
        assertEquals("Entrevista programada", otro.second)
    }

    @Test
    fun test12_observacionVaciaNoGeneraBloqueVisual() {
        assertNull(resolverBloqueObservacionAdoptante("Rechazada", null))
        assertNull(resolverBloqueObservacionAdoptante("Rechazada", ""))
        assertNull(resolverBloqueObservacionAdoptante("Pendiente", "   "))
    }

    @Test
    fun test13_paletaConContrasteCorrectoEnModoOscuro() {
        listOf(
            Preferencias.COLOR_VERDE,
            Preferencias.COLOR_AZUL,
            Preferencias.COLOR_MORADO
        ).forEach { color ->
            val esquema = obtenerEsquemaColores(usarOscuro = true, colorPrincipal = color)
            val paletaCampo = resolverPaletaCampoTexto(esquema)

            val contrasteTexto = calcularRatioContraste(esquema.onSurface, esquema.surface)
            val contrasteCampo = calcularRatioContraste(paletaCampo.focusedTextColor, paletaCampo.focusedContainerColor)

            assertTrue("Contraste insuficiente en tarjeta oscura ($color): $contrasteTexto", contrasteTexto >= 4.5)
            assertTrue("Contraste insuficiente en campo rechazo oscuro ($color): $contrasteCampo", contrasteCampo >= 4.5)
        }
    }
}
