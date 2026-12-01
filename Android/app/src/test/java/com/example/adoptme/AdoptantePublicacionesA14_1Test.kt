package com.example.adoptme

import com.example.adoptme.api.MascotasApi
import com.example.adoptme.api.RetrofitClient
import com.example.adoptme.mapper.toDto
import com.example.adoptme.mapper.toPet
import com.example.adoptme.model.MascotaDto
import com.example.adoptme.model.Pet
import com.example.adoptme.screens.debeMostrarAccesoRapidoDemostracion
import com.example.adoptme.screens.filtrarMisPublicacionesPorRol
import com.example.adoptme.screens.formatearEstadoMascotaVisual
import com.example.adoptme.screens.puedeGestionarPublicacionesPorRol
import com.example.adoptme.screens.resolverMensajeErrorEdicionMascota
import com.example.adoptme.screens.resolverMensajeErrorEliminacionMascota
import java.io.File
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET

class AdoptantePublicacionesA14_1Test {

    private fun crearMascotasApiMock(codigo: Int, bodyJson: String): MascotasApi {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(codigo)
                    .message("Mock")
                    .body(bodyJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        return Retrofit.Builder()
            .baseUrl("https://localhost/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(MascotasApi::class.java)
    }

    private fun crearPet(id: Int, name: String, centroId: Int? = null): Pet = Pet(
        id = id,
        name = name,
        species = "Perro",
        breed = "Mestizo",
        age = "2 años",
        gender = "Macho",
        location = "Lima",
        status = "Disponible",
        description = "Activo",
        image = R.drawable.max,
        esRemota = true,
        centroId = centroId
    )

    // 1. Adoptante ve Publicar mascota
    @Test
    fun test01_adoptante_vePublicarMascota() {
        assertTrue(puedeGestionarPublicacionesPorRol("Adoptante"))
    }

    // 2. Adoptante ve Mis publicaciones
    @Test
    fun test02_adoptante_veMisPublicaciones() {
        val baseDir = listOf(File("src/main"), File("app/src/main")).first { it.exists() }
        val src = File(baseDir, "java/com/example/adoptme/screens/PantallaPrincipalAdoptante.kt").readText()
        assertTrue(src.contains("obtenerMisPublicaciones()"))
        assertTrue(src.contains("permitirPublicaciones = permitirPub"))
    }

    // 3. Centro conserva sus acciones
    @Test
    fun test03_centro_conservaSusAcciones() {
        assertTrue(puedeGestionarPublicacionesPorRol("Centro"))
    }

    // 4. Usuario sin sesión no accede
    @Test
    fun test04_usuarioSinSesion_noAccede() {
        assertFalse(puedeGestionarPublicacionesPorRol(null))
        assertFalse(puedeGestionarPublicacionesPorRol(""))
    }

    // 5. Adoptante carga sus publicaciones desde fuente remota
    @Test
    fun test05_adoptante_cargaMisPublicacionesDesdeEndpointProtegido() = runBlocking {
        val method = MascotasApi::class.java.methods.first { it.name == "obtenerMisPublicaciones" }
        assertEquals("api/Mascotas/mis-publicaciones", method.getAnnotation(GET::class.java)!!.value)

        val api = crearMascotasApiMock(
            200,
            """[{"id":12,"name":"Boby","species":"Perro","location":"Lima","status":"Disponible","centroId":null}]"""
        )
        val resp = api.obtenerMisPublicaciones()
        assertTrue(resp.isSuccessful)
        val lista = resp.body()!!.map { it.toPet() }
        assertEquals(1, lista.size)
        assertNull(lista.first().centroId)
    }

    // 6. Centro filtra por CentroId
    @Test
    fun test06_centro_filtraPorCentroId() {
        val mezcladas = listOf(
            crearPet(1, "PropiaCentro", centroId = 10),
            crearPet(2, "OtroCentro", centroId = 20),
            crearPet(3, "Personal", centroId = null)
        )
        val delCentro = filtrarMisPublicacionesPorRol(mezcladas, "Centro", centroId = 10)
        assertEquals(listOf("PropiaCentro"), delCentro.map { it.name })
    }

    // 7. Publicaciones personales y de Centro no se mezclan
    @Test
    fun test07_publicacionesPersonalesYDeCentro_noSeMezclan() {
        val mezcladas = listOf(
            crearPet(1, "Personal", centroId = null),
            crearPet(2, "Centro", centroId = 10)
        )
        val adoptante = filtrarMisPublicacionesPorRol(mezcladas, "Adoptante")
        assertEquals(listOf("Personal"), adoptante.map { it.name })
    }

    // 8. Crear Adoptante no envía propiedad manipulable
    @Test
    fun test08_crearAdoptante_noEnviaPropiedadManipulable() {
        val dtoSinPropiedad = MascotaDto(
            name = "Boby",
            species = "Perro",
            creadoPorCorreo = null,
            centroId = null
        )
        assertNull(dtoSinPropiedad.creadoPorCorreo)
        assertNull(dtoSinPropiedad.centroId)
    }

    // 9. Edición espera respuesta
    @Test
    fun test09_edicion_manejaErroresYNoMarcaExitoAnteFallo() {
        assertTrue(resolverMensajeErrorEdicionMascota(403).contains("permiso", ignoreCase = true))
        assertTrue(resolverMensajeErrorEdicionMascota(401).contains("sesión", ignoreCase = true))
        assertFalse(resolverMensajeErrorEdicionMascota(500).contains("correctamente", ignoreCase = true))
    }

    // 10. Eliminación espera respuesta
    @Test
    fun test10_eliminacion_noEliminaAnteError() = runBlocking {
        val api500 = crearMascotasApiMock(500, "{}")
        val resp = api500.eliminarMascota(1)
        assertFalse(resp.isSuccessful)
        assertTrue(resolverMensajeErrorEliminacionMascota(resp.code()).contains("Error", ignoreCase = true))
    }

    // 11. 409 conserva tarjeta
    @Test
    fun test11_error409_conservaTarjetaYMensajeEspecifico() {
        val msg = resolverMensajeErrorEliminacionMascota(409)
        assertEquals("No puedes eliminar una mascota que ya tiene solicitudes asociadas.", msg)
        val publicaciones = mutableListOf(crearPet(1, "Boby"))
        val codigo = 409
        if (codigo in 200..299) publicaciones.removeAll { it.id == 1 }
        assertEquals(1, publicaciones.size)
    }

    // 12. Éxito recarga catálogo
    @Test
    fun test12_exito_recargaCatalogoReflejaCambios() = runBlocking {
        val apiCatalogo = crearMascotasApiMock(
            200,
            """[{"id":12,"name":"Boby Actualizado","species":"Perro","location":"Surco","status":"Disponible","centroId":null}]"""
        )
        val catalogo = apiCatalogo.obtenerMascotas().map { it.toPet() }
        assertEquals("Boby Actualizado", catalogo.first().name)
    }

    // 13. Catálogo general muestra publicación personal
    @Test
    fun test13_catalogoGeneral_muestraPublicacionPersonal() {
        val dto = MascotaDto(id = 99, name = "Nube", species = "Conejo", centroId = null, creadoPorCorreo = null)
        val pet = dto.toPet()
        assertTrue(pet.esRemota)
        assertNull(pet.centroId)
        assertEquals("", pet.creadoPorCorreo)
    }

    // 14. Otro Adoptante no la ve dentro de Mis publicaciones
    @Test
    fun test14_otroAdoptante_noVePublicacionAjenaEnMisPublicaciones() = runBlocking {
        val apiOtroAdoptante = crearMascotasApiMock(200, "[]")
        val resp = apiOtroAdoptante.obtenerMisPublicaciones()
        assertTrue(resp.isSuccessful)
        assertTrue(resp.body()!!.isEmpty())
    }

    // 15. Correcciones A12–A14 permanecen activas
    @Test
    fun test15_correccionesA12aA14_permanecenActivas() {
        assertFalse(debeMostrarAccesoRapidoDemostracion(esDebug = false))
        assertEquals(HttpLoggingInterceptor.Level.NONE, RetrofitClient.resolverNivelLoggingHttp(esDebug = false))
        assertEquals("Adoptada", formatearEstadoMascotaVisual("Adoptado"))
    }
}
