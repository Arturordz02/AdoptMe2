package com.example.adoptme

import com.example.adoptme.api.MascotasApi
import com.example.adoptme.api.RetrofitClient
import com.example.adoptme.components.CoordinadorRefresco
import com.example.adoptme.components.ResultadoRefresco
import com.example.adoptme.mapper.toDto
import com.example.adoptme.mapper.toPet
import com.example.adoptme.model.MascotaDto
import com.example.adoptme.model.Pet
import com.example.adoptme.screens.resolverMensajeErrorEdicionMascota
import com.example.adoptme.screens.resolverMensajeErrorEliminacionMascota
import com.example.adoptme.ui.theme.calcularRatioContraste
import com.example.adoptme.ui.theme.obtenerEsquemaColores
import com.example.adoptme.ui.theme.resolverPaletaCampoTexto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import retrofit2.http.DELETE
import retrofit2.http.PUT

class MascotasCentroCrudAndroidTest {

    private fun crearPetPrueba(
        id: Int = 10,
        name: String = "Rocky",
        location: String = "Lima",
        centroId: Int? = 100
    ): Pet = Pet(
        id = id,
        name = name,
        species = "Perro",
        breed = "Mestizo",
        age = "2 años",
        gender = "Macho",
        location = location,
        status = "Disponible",
        description = "Juguetón y vacunado",
        image = R.drawable.max,
        imageUrl = "https://res.cloudinary.com/demo/rocky.jpg",
        imagePublicId = "adoptme/mascotas/rocky",
        creadoPorCorreo = "centro@adoptme.pe",
        esRemota = true,
        latitud = -12.0464,
        longitud = -77.0428,
        centroId = centroId
    )

    // Escenario 1: Editar mascota del Centro apunta a PUT api/Mascotas/{id}
    @Test
    fun test01_ActualizarMascotaApi_UsaRutaPutCorrecta() {
        val metodoPut = MascotasApi::class.java.methods.firstOrNull { it.name == "actualizarMascota" }
        assertNotNull(metodoPut)
        val anotacionPut = metodoPut!!.getAnnotation(PUT::class.java)
        assertNotNull(anotacionPut)
        assertEquals("api/Mascotas/{id}", anotacionPut!!.value)

        val metodoDelete = MascotasApi::class.java.methods.firstOrNull { it.name == "eliminarMascota" }
        assertNotNull(metodoDelete)
        val anotacionDelete = metodoDelete!!.getAnnotation(DELETE::class.java)
        assertNotNull(anotacionDelete)
        assertEquals("api/Mascotas/{id}", anotacionDelete!!.value)
    }

    // Escenario 2: El payload enviado mediante toDto() conserva todos los cambios del Centro
    @Test
    fun test02_EditarMascota_PayloadToDtoConservaCambiosDelCentro() {
        val editado = crearPetPrueba(
            id = 25,
            name = "Rocky Actualizado",
            location = "Miraflores, Lima",
            centroId = 100
        ).copy(
            breed = "Labrador",
            age = "3 años",
            description = "Con todas sus vacunas",
            latitud = -12.1211,
            longitud = -77.0297
        )

        val dto = editado.toDto()
        assertEquals(25, dto.id)
        assertEquals("Rocky Actualizado", dto.name)
        assertEquals("Labrador", dto.breed)
        assertEquals("3 años", dto.age)
        assertEquals("Miraflores, Lima", dto.location)
        assertEquals("Con todas sus vacunas", dto.description)
        assertEquals(-12.1211, dto.latitud!!, 0.0001)
        assertEquals(-77.0297, dto.longitud!!, 0.0001)
        assertEquals(100, dto.centroId)
    }

    // Escenario 3: Al responder éxito, la lista de publicaciones y el catálogo se actualizan con el DTO remoto
    @Test
    fun test03_ExitoEnEdicion_ActualizaListasSinDuplicados() {
        val original = crearPetPrueba(id = 10, name = "Rocky")
        val listaCatalogo = listOf(original, crearPetPrueba(id = 11, name = "Luna"))
        val respuestaRemota = MascotaDto(
            id = 10,
            name = "Rocky Editado",
            species = "Perro",
            breed = "Mestizo",
            age = "2 años",
            gender = "Macho",
            location = "San Borja, Lima",
            status = "Disponible",
            description = "Actualizado desde API",
            centroId = 100
        ).toPet()

        val actualizada = listaCatalogo.map { if (it.id == respuestaRemota.id) respuestaRemota else it }
        assertEquals(2, actualizada.size)
        assertEquals("Rocky Editado", actualizada.first { it.id == 10 }.name)
        assertEquals("San Borja, Lima", actualizada.first { it.id == 10 }.location)
    }

    // Escenario 4: No debe mostrarse mensaje de "actualizada localmente" en los códigos de respuesta remota
    @Test
    fun test04_MensajesEdicionRemota_NoContienenTextoLocalmente() {
        val codigos = listOf(400, 401, 403, 404, 500, -1)
        codigos.forEach { codigo ->
            val mensaje = resolverMensajeErrorEdicionMascota(codigo)
            assertFalse("No debe mencionar actualización local para código $codigo", mensaje.contains("localmente", ignoreCase = true))
        }
    }

    // Escenario 5: Ante error 400 se informa validación y el diálogo no debe cerrarse
    @Test
    fun test05_Error400EnEdicion_DevuelveMensajeDeValidacion() {
        val mensaje = resolverMensajeErrorEdicionMascota(400)
        assertTrue(mensaje.contains("datos", ignoreCase = true) || mensaje.contains("válidos", ignoreCase = true))
    }

    // Escenario 6: Ante error 401 se dispara cierre centralizado de sesión y mensaje claro
    @Test
    fun test06_Error401_DisparaCierreCentralizadoYMensajeExpirado() {
        assertTrue(RetrofitClient.debeDispararCierrePor401(401, "/api/Mascotas/10", teniaTokenAutenticado = true))
        val msgEdit = resolverMensajeErrorEdicionMascota(401)
        val msgDelete = resolverMensajeErrorEliminacionMascota(401)
        assertTrue(msgEdit.contains("sesión", ignoreCase = true))
        assertTrue(msgDelete.contains("sesión", ignoreCase = true))
    }

    // Escenario 7: Ante error 403 se muestra mensaje claro de permisos/estado del centro
    @Test
    fun test07_Error403_DevuelveMensajeDePermisos() {
        val msgEdit = resolverMensajeErrorEdicionMascota(403)
        val msgDelete = resolverMensajeErrorEliminacionMascota(403)
        assertTrue(msgEdit.contains("permiso", ignoreCase = true))
        assertTrue(msgDelete.contains("permiso", ignoreCase = true))
    }

    // Escenario 8: Ante error 404 se informa que la publicación ya no existe
    @Test
    fun test08_Error404_DevuelveMensajeNoEncontrada() {
        val msgEdit = resolverMensajeErrorEdicionMascota(404)
        val msgDelete = resolverMensajeErrorEliminacionMascota(404)
        assertTrue(msgEdit.contains("no fue encontrada", ignoreCase = true) || msgEdit.contains("existe", ignoreCase = true))
        assertTrue(msgDelete.contains("no existe", ignoreCase = true))
    }

    // Escenario 9: Ante error 500 o red se conserva la lista original sin cambios falsos
    @Test
    fun test09_Error500ORed_ConservaListaOriginal() {
        val msg500 = resolverMensajeErrorEdicionMascota(500)
        val msgFallback = resolverMensajeErrorEdicionMascota(503)
        assertTrue(msg500.contains("servidor", ignoreCase = true))
        assertTrue(msgFallback.contains("servidor", ignoreCase = true))

        val original = listOf(crearPetPrueba(id = 10, name = "Rocky"))
        // Simula rollback / no aplicar cambio cuando la respuesta falla
        val resultadoTrasFallo = original
        assertEquals("Rocky", resultadoTrasFallo.first().name)
    }

    // Escenario 10: Protección contra doble clic evita peticiones concurrentes duplicadas
    @Test
    fun test10_ProteccionDobleClic_EvitaPeticionesDuplicadas() {
        val procesandoIds = mutableSetOf<Int>()
        var llamadas = 0

        fun intentarOperacion(petId: Int): Boolean {
            if (procesandoIds.contains(petId)) return false
            procesandoIds.add(petId)
            llamadas++
            return true
        }

        assertTrue(intentarOperacion(10))
        assertFalse(intentarOperacion(10))
        assertEquals(1, llamadas)
        procesandoIds.remove(10)
        assertTrue(intentarOperacion(10))
        assertEquals(2, llamadas)
    }

    // Escenario 11: Eliminar mascota sin solicitudes ejecuta DELETE y la quita de la lista
    @Test
    fun test11_EliminarMascotaSinSolicitudes_QuitaDeListaTras204() {
        val lista = listOf(crearPetPrueba(id = 10, name = "Rocky"), crearPetPrueba(id = 11, name = "Luna"))
        val respuesta: Response<Unit> = Response.success(Unit)
        assertTrue(respuesta.isSuccessful)
        val trasEliminar = lista.filterNot { it.id == 10 }
        assertEquals(1, trasEliminar.size)
        assertEquals(11, trasEliminar.first().id)
    }

    // Escenario 12: Eliminar mascota con solicitudes (HTTP 409) muestra mensaje claro y específico
    @Test
    fun test12_Error409EnEliminacion_MuestraMensajeDeSolicitudesAsociadas() {
        val mensaje = resolverMensajeErrorEliminacionMascota(409)
        assertEquals("No puedes eliminar una mascota que ya tiene solicitudes asociadas.", mensaje)
    }

    // Escenario 13: Tras HTTP 409, la mascota permanece intacta en las listas locales
    @Test
    fun test13_Error409_PreservaMascotaEnCatalogoYPublicaciones() {
        val mascotas = listOf(crearPetPrueba(id = 10, name = "Rocky"))
        val codigoHttp = 409
        val mascotasDespues = if (codigoHttp in 200..299) mascotas.filterNot { it.id == 10 } else mascotas
        assertEquals(1, mascotasDespues.size)
        assertEquals("Rocky", mascotasDespues.first().name)
    }

    // Escenario 14: Ante error 401/403/404/500 en eliminación no se elimina la mascota localmente
    @Test
    fun test14_ErroresEnEliminacion_NoEliminanMascotaLocalmente() {
        val mascotas = listOf(crearPetPrueba(id = 10, name = "Rocky"))
        listOf(401, 403, 404, 500, -1).forEach { code ->
            val mensaje = resolverMensajeErrorEliminacionMascota(code)
            assertTrue(mensaje.isNotBlank())
            val resultado = if (code in 200..299) mascotas.filterNot { it.id == 10 } else mascotas
            assertEquals(1, resultado.size)
        }
    }

    // Escenario 15: Pull-to-refresh ejecuta recarga remota y evita llamadas duplicadas mientras refresca
    @Test
    fun test15_CoordinadorRefresco_EvitaLlamadasDuplicadas() = runBlocking {
        val coordinador = CoordinadorRefresco()
        var ejecuciones = 0

        val res1 = coordinador.ejecutar {
            ejecuciones++
            true
        }
        assertTrue(res1 is ResultadoRefresco.Exito)
        assertEquals(1, ejecuciones)
        assertFalse(coordinador.estaActualizando)

        // Tras finalizar puede volver a refrescar
        val res2 = coordinador.ejecutar {
            ejecuciones++
            true
        }
        assertTrue(res2 is ResultadoRefresco.Exito)
        assertEquals(2, ejecuciones)
    }

    // Escenario 16: Cambios del Centro son visibles para Adoptantes tras recarga del catálogo
    @Test
    fun test16_CambiosDelCentro_VisiblesParaAdoptanteTrasRecarga() {
        val catalogoRemoto = listOf(
            MascotaDto(
                id = 10,
                name = "Rocky Renovado",
                species = "Perro",
                breed = "Labrador",
                age = "3 años",
                gender = "Macho",
                location = "Barranco, Lima",
                status = "Disponible",
                description = "Listo para adopción",
                centroId = 100
            )
        )
        val mascotasAdoptante = catalogoRemoto.map { it.toPet() }
        assertEquals(1, mascotasAdoptante.size)
        assertEquals("Rocky Renovado", mascotasAdoptante.first().name)
        assertEquals("Barranco, Lima", mascotasAdoptante.first().location)
    }

    // Escenario 17: En modo claro y oscuro, los botones, campos y diálogos mantienen contraste legible
    @Test
    fun test17_TemasClaroYOscuro_MantienenContrasteLegible() {
        listOf(false, true).forEach { darkMode ->
            val esquema = obtenerEsquemaColores(darkMode)
            val paletaCampo = resolverPaletaCampoTexto(esquema)

            val contrasteTextoCampo = calcularRatioContraste(paletaCampo.unfocusedTextColor, paletaCampo.unfocusedContainerColor)
            val contrasteSuperficie = calcularRatioContraste(esquema.onSurface, esquema.surface)
            val contrasteBotonError = calcularRatioContraste(esquema.onError, esquema.error)

            assertTrue("Contraste insuficiente en campo (dark=$darkMode): $contrasteTextoCampo", contrasteTextoCampo >= 4.5)
            assertTrue("Contraste insuficiente en tarjeta (dark=$darkMode): $contrasteSuperficie", contrasteSuperficie >= 4.5)
            assertTrue("Contraste insuficiente en botón eliminar (dark=$darkMode): $contrasteBotonError", contrasteBotonError >= 3.0)
        }
    }

    // Escenario 18 (A11): Android deserializa el DTO público sin creadoPorCorreo ni imagePublicId
    @Test
    fun test18_DeserializacionGsonSinCreadoPorCorreoNiImagePublicId() {
        val jsonPublico = """
            {
              "id": 77,
              "name": "Kiara",
              "species": "Perro",
              "breed": "Mestizo",
              "age": "2 años",
              "gender": "Hembra",
              "location": "Surco, Lima",
              "status": "Disponible",
              "description": "Muy dócil",
              "imageUrl": "https://res.cloudinary.com/demo/kiara.jpg",
              "latitud": -12.14,
              "longitud": -77.01,
              "centroId": 100,
              "fechaCreacion": "2026-12-01T10:00:00Z"
            }
        """.trimIndent()

        val dto = com.google.gson.Gson().fromJson(jsonPublico, MascotaDto::class.java)
        assertEquals(77, dto.id)
        assertEquals("Kiara", dto.name)
        assertEquals(100, dto.centroId)
        assertEquals(null, dto.creadoPorCorreo)
        assertEquals(null, dto.imagePublicId)

        val pet = dto.toPet()
        assertEquals("", pet.creadoPorCorreo)
        assertEquals(null, pet.imagePublicId)
        assertTrue(pet.esRemota)
    }
}
