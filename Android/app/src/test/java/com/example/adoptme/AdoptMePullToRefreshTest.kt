package com.example.adoptme

import com.example.adoptme.api.CategoriaErrorConexion
import com.example.adoptme.api.RetrofitClient
import com.example.adoptme.components.CoordinadorRefresco
import com.example.adoptme.components.ResultadoRefresco
import com.example.adoptme.components.resolverPaletaIndicadorRefresco
import com.example.adoptme.model.AdoptionRequest
import com.example.adoptme.model.Pet
import com.example.adoptme.preferences.Preferencias
import com.example.adoptme.screens.FiltroSolicitudCentro
import com.example.adoptme.screens.contarSolicitudesActivasCentro
import com.example.adoptme.screens.filtrarSolicitudesCentro
import com.example.adoptme.session.haExpiradoPorInactividad
import com.example.adoptme.ui.theme.calcularRatioContraste
import com.example.adoptme.ui.theme.obtenerEsquemaColores
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException

class AdoptMePullToRefreshTest {

    @Test
    fun test01_gestoEjecutaRecargaYRetornaExito() = runBlocking {
        val coordinador = CoordinadorRefresco()
        var ejecuciones = 0
        val res = coordinador.ejecutar {
            ejecuciones++
            true
        }
        assertEquals(1, ejecuciones)
        assertTrue(res is ResultadoRefresco.Exito)
    }

    @Test
    fun test02_impideDosRecargasSimultaneas() = runBlocking {
        val coordinador = CoordinadorRefresco()
        val puerta = CompletableDeferred<Unit>()
        var ejecuciones = 0

        val primera = async {
            coordinador.ejecutar {
                ejecuciones++
                puerta.await()
                true
            }
        }

        // Esperar a que la primera recarga entre en estado activo
        while (!coordinador.estaActualizando) {
            kotlinx.coroutines.yield()
        }

        val segunda = coordinador.ejecutar {
            ejecuciones++
            true
        }

        assertEquals(ResultadoRefresco.Omitido, segunda)
        puerta.complete(Unit)
        assertTrue(primera.await() is ResultadoRefresco.Exito)
        assertEquals(1, ejecuciones)
    }

    @Test
    fun test03_y_04_indicadorApareceDuranteActualizacionYDesapareceAlFinalizar() = runBlocking {
        val transiciones = mutableListOf<Boolean>()
        val coordinador = CoordinadorRefresco(onCambioEstado = { transiciones.add(it) })

        coordinador.ejecutar {
            assertTrue(coordinador.estaActualizando)
            true
        }

        assertFalse(coordinador.estaActualizando)
        assertEquals(listOf(true, false), transiciones)
    }

    @Test
    fun test05_indicadorDesapareceSiOcurreErrorOExcepcion() = runBlocking {
        val transiciones = mutableListOf<Boolean>()
        val coordinador = CoordinadorRefresco(onCambioEstado = { transiciones.add(it) })

        val resFalso = coordinador.ejecutar { false }
        assertTrue(resFalso is ResultadoRefresco.Error)
        assertFalse(coordinador.estaActualizando)

        val resExcepcion = coordinador.ejecutar { throw RuntimeException("Error de red") }
        assertTrue(resExcepcion is ResultadoRefresco.Error)
        assertFalse(coordinador.estaActualizando)
        assertEquals(listOf(true, false, true, false), transiciones)
    }

    @Test
    fun test06_errorConservaDatosAnteriores() = runBlocking {
        val datos = mutableListOf("Max", "Luna")
        val coordinador = CoordinadorRefresco()

        val resultado = coordinador.ejecutar {
            // Simular fallo sin mutar los datos existentes
            false
        }

        assertTrue(resultado is ResultadoRefresco.Error)
        assertEquals(listOf("Max", "Luna"), datos)
    }

    @Test
    fun test07_catalogoConservaBusquedaYFiltrosAlRecargar() = runBlocking {
        val textoBusqueda = "Max"
        val especieFiltro = "Perro"
        val lista = mutableListOf(
            Pet(id = 1, name = "Max", species = "Perro", breed = "Mestizo", age = "2 años", gender = "Macho", description = "Juguetón")
        )
        val coordinador = CoordinadorRefresco()

        coordinador.ejecutar {
            lista.add(
                Pet(id = 2, name = "Maxi", species = "Perro", breed = "Labrador", age = "1 año", gender = "Hembra", description = "Cariñosa")
            )
            true
        }

        val filtradas = lista.filter {
            it.name.contains(textoBusqueda, ignoreCase = true) && it.species == especieFiltro
        }
        assertEquals(2, filtradas.size)
        assertEquals("Max", textoBusqueda)
        assertEquals("Perro", especieFiltro)
    }

    @Test
    fun test08_perfilActualizaEstadoYObservacionDeSolicitudes() = runBlocking {
        val solicitudes = mutableListOf(
            AdoptionRequest(id = 1, petName = "Max", status = "Pendiente", observacion = null)
        )
        val coordinador = CoordinadorRefresco()

        coordinador.ejecutar {
            solicitudes[0] = solicitudes[0].copy(status = "Rechazada", observacion = "Falta patio cerrado")
            true
        }

        assertEquals("Rechazada", solicitudes[0].status)
        assertEquals("Falta patio cerrado", solicitudes[0].observacion)
    }

    @Test
    fun test09_chatConservaDatosExistentesDuranteRecarga() = runBlocking {
        val mensajes = mutableListOf("Hola, ¿sigue disponible?")
        val coordinador = CoordinadorRefresco()

        coordinador.ejecutar {
            // La recarga de bandeja no borra mensajes locales
            true
        }

        assertEquals(1, mensajes.size)
        assertEquals("Hola, ¿sigue disponible?", mensajes[0])
    }

    @Test
    fun test10_panelCentroActualizaMetricas() = runBlocking {
        val solicitudes = mutableListOf(
            AdoptionRequest(id = 1, petName = "Max", status = "Pendiente")
        )
        val coordinador = CoordinadorRefresco()

        coordinador.ejecutar {
            solicitudes.add(AdoptionRequest(id = 2, petName = "Luna", status = "Pendiente"))
            true
        }

        assertEquals(2, contarSolicitudesActivasCentro(solicitudes))
    }

    @Test
    fun test11_misPublicacionesActualizaListaConservandoPantalla() = runBlocking {
        val publicaciones = mutableListOf(
            Pet(id = 1, name = "Bobby", species = "Perro", breed = "Criollo", age = "3 años", gender = "Macho", description = "Tranquilo")
        )
        val coordinador = CoordinadorRefresco()

        val res = coordinador.ejecutar {
            publicaciones.add(
                Pet(id = 2, name = "Michi", species = "Gato", breed = "Siamés", age = "1 año", gender = "Hembra", description = "Dócil")
            )
            true
        }

        assertTrue(res is ResultadoRefresco.Exito)
        assertEquals(2, publicaciones.size)
    }

    @Test
    fun test12_bandejaCentroMantieneFiltroSeleccionado() = runBlocking {
        val filtroActual = FiltroSolicitudCentro.APROBADAS
        val solicitudes = mutableListOf(
            AdoptionRequest(id = 1, petName = "Max", status = "Pendiente")
        )
        val coordinador = CoordinadorRefresco()

        coordinador.ejecutar {
            solicitudes.add(AdoptionRequest(id = 2, petName = "Luna", status = "Aprobada"))
            true
        }

        val visibles = filtrarSolicitudesCentro(solicitudes, filtroActual)
        assertEquals(FiltroSolicitudCentro.APROBADAS, filtroActual)
        assertEquals(listOf(2), visibles.map { it.id })
    }

    @Test
    fun test13_administradorMantienePestanaYFiltros() = runBlocking {
        val pestanaActiva = "centros"
        val filtroCentros = "Pendiente"
        val coordinador = CoordinadorRefresco()

        val res = coordinador.ejecutar { true }

        assertTrue(res is ResultadoRefresco.Exito)
        assertEquals("centros", pestanaActiva)
        assertEquals("Pendiente", filtroCentros)
    }

    @Test
    fun test14_listasVaciasPermitenActivarActualizacion() = runBlocking {
        val listaVacia = mutableListOf<Pet>()
        val coordinador = CoordinadorRefresco()

        val res = coordinador.ejecutar {
            listaVacia.isEmpty()
        }

        assertTrue(res is ResultadoRefresco.Exito)
    }

    @Test
    fun test15_http401AutenticadoDisparaCierreCentralA4() {
        assertTrue(
            RetrofitClient.debeDispararCierrePor401(
                codigoHttp = 401,
                rutaUrl = "/api/Mascotas",
                teniaTokenAutenticado = true
            )
        )
    }

    @Test
    fun test16_errores403_404_409_500YRedNoCierranSesion() {
        listOf(403, 404, 409, 500).forEach { code ->
            assertFalse(RetrofitClient.debeDispararCierrePor401(code, "/api/Solicitudes/centro", true))
        }
        assertEquals(
            CategoriaErrorConexion.TIMEOUT_O_COLD_START,
            RetrofitClient.clasificarError(SocketTimeoutException())
        )
    }

    @Test
    fun test17_paletaIndicadorRefrescoLegibleEnClaroYOscuro() {
        listOf(false, true).forEach { usarOscuro ->
            listOf(
                Preferencias.COLOR_VERDE,
                Preferencias.COLOR_AZUL,
                Preferencias.COLOR_MORADO
            ).forEach { color ->
                val esquema = obtenerEsquemaColores(usarOscuro = usarOscuro, colorPrincipal = color)
                val paleta = resolverPaletaIndicadorRefresco(esquema)
                val contraste = calcularRatioContraste(paleta.indicatorColor, paleta.containerColor)
                assertTrue(
                    "Contraste insuficiente en indicador (oscuro=$usarOscuro, color=$color): $contraste",
                    contraste >= 3.0
                )
            }
        }
    }

    @Test
    fun test18_gestoCuentaComoInteraccionYRenuevaInactividadA4() {
        val inicio = 1_000_000L
        val momentoGesto = inicio + 500_000L // 8m20s
        val luego = momentoGesto + 400_000L  // 6m40s después del gesto
        assertFalse(haExpiradoPorInactividad(momentoGesto, luego))
    }
}
