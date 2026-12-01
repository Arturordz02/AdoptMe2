package com.example.adoptme

import com.example.adoptme.api.CategoriaErrorConexion
import com.example.adoptme.api.MascotasApi
import com.example.adoptme.api.RetrofitClient
import com.example.adoptme.mapper.toPet
import com.example.adoptme.screens.formatearEstadoMascotaVisual
import com.example.adoptme.ui.theme.AdoptOrange
import com.example.adoptme.ui.theme.AdoptTealDark
import com.example.adoptme.ui.theme.calcularRatioContraste
import com.example.adoptme.ui.theme.resolverContenidoContrasteMarca
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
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

class AccesibilidadIdiomaYPruebasRealesA14Test {

    private fun crearMascotasApiSimulada(
        codigoHttp: Int,
        jsonBody: String,
        lanzarIoException: Boolean = false
    ): MascotasApi {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                if (lanzarIoException) {
                    throw SocketTimeoutException("Simulated timeout")
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(codigoHttp)
                    .message("Mock")
                    .body(jsonBody.toResponseBody("application/json".toMediaType()))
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

    // ==================== PASO 9: LOGGING DEBUG/RELEASE ====================

    @Test
    fun paso9_loggingHttp_resuelveBasicEnDebugYNoneEnReleaseYRedactaAuthorization() {
        assertEquals(HttpLoggingInterceptor.Level.BASIC, RetrofitClient.resolverNivelLoggingHttp(esDebug = true))
        assertEquals(HttpLoggingInterceptor.Level.NONE, RetrofitClient.resolverNivelLoggingHttp(esDebug = false))
        assertEquals(
            if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE,
            RetrofitClient.resolverNivelLoggingHttp()
        )

        val baseDir = listOf(File("src/main"), File("app/src/main")).first { it.exists() }
        val retrofitSrc = File(baseDir, "java/com/example/adoptme/api/RetrofitClient.kt").readText()
        assertTrue(retrofitSrc.contains("""redactHeader("Authorization")"""))
    }

    // ==================== PASO 5: CONTRASTE DE MARCA ====================

    @Test
    fun paso5_contrasteMarca_garantizaRatioAccesibleSobreNaranjaYTealOscuro() {
        val textoSobreNaranja = resolverContenidoContrasteMarca(AdoptOrange)
        val ratioNaranja = calcularRatioContraste(textoSobreNaranja, AdoptOrange)
        assertTrue("Contraste insuficiente sobre AdoptOrange: $ratioNaranja", ratioNaranja >= 4.5)

        val textoSobreTealOscuro = resolverContenidoContrasteMarca(AdoptTealDark)
        val ratioTeal = calcularRatioContraste(textoSobreTealOscuro, AdoptTealDark)
        assertTrue("Contraste insuficiente sobre AdoptTealDark: $ratioTeal", ratioTeal >= 4.5)
    }

    // ==================== PASO 7: COPY DE ESTADOS E IDIOMA ====================

    @Test
    fun paso7_copyEstadosYLimpiezaDeTextosTecnicos() {
        assertEquals("Adoptada", formatearEstadoMascotaVisual("Adoptado"))
        assertEquals("Adoptada", formatearEstadoMascotaVisual("Adoptada"))
        assertEquals("En proceso", formatearEstadoMascotaVisual("En proceso"))
        assertEquals("Disponible", formatearEstadoMascotaVisual("Disponible"))

        val baseDir = listOf(File("src/main"), File("app/src/main")).first { it.exists() }
        val testCompatSrc = File(baseDir, "java/com/example/adoptme/components/DialogoTestCompatibilidad.kt").readText()
        val registroSrc = File(baseDir, "java/com/example/adoptme/screens/PantallaRegistro.kt").readText()
        val publicarSrc = File(baseDir, "java/com/example/adoptme/screens/PantallaPublicarMascota.kt").readText()

        assertFalse(testCompatSrc.contains("% Match"))
        assertTrue(testCompatSrc.contains("% de compatibilidad"))
        assertFalse(registroSrc.contains("contentDescription = null"))
        assertFalse(registroSrc.contains("(HTTP "))
        assertFalse(publicarSrc.contains("RN-02:"))
        assertFalse(publicarSrc.contains("(Cloudinary)"))
    }

    // ==================== PASO 10: PRUEBAS HTTP REALES SOBRE RETROFIT/OKHTTP ====================

    @Test
    fun paso10_01_retrofitDeserializaCatalogoPublicoYJsonIncompleto() = runBlocking {
        val json = """
            [
              {
                "id": 10,
                "name": "Toby",
                "species": "Perro",
                "location": "Lima",
                "status": "Disponible",
                "centroId": 5
              }
            ]
        """.trimIndent()

        val api = crearMascotasApiSimulada(200, json)
        val dtos = api.obtenerMascotas()
        assertEquals(1, dtos.size)
        val dto = dtos.first()
        assertEquals(10, dto.id)
        assertEquals("Toby", dto.name)
        assertNull(dto.creadoPorCorreo)
        assertNull(dto.imagePublicId)

        val pet = dto.toPet()
        assertEquals("", pet.creadoPorCorreo)
        assertTrue(pet.esRemota)
    }

    @Test
    fun paso10_02_retrofitManeja401Y409YErrorDeRedSinExponerDetalles() = runBlocking {
        val api401 = crearMascotasApiSimulada(401, """{"mensaje":"No autorizado"}""")
        val resp401 = api401.eliminarMascota(1)
        assertEquals(401, resp401.code())
        assertTrue(RetrofitClient.debeDispararCierrePor401(resp401.code(), "/api/Mascotas/1", true))

        val api409 = crearMascotasApiSimulada(409, """{"mensaje":"Tiene solicitudes"}""")
        val resp409 = api409.eliminarMascota(1)
        assertEquals(409, resp409.code())
        assertFalse(resp409.isSuccessful)

        val apiTimeout = crearMascotasApiSimulada(200, "[]", lanzarIoException = true)
        var capturada: IOException? = null
        try {
            apiTimeout.obtenerMascotas()
        } catch (e: IOException) {
            capturada = e
        }
        assertEquals(CategoriaErrorConexion.TIMEOUT_O_COLD_START, RetrofitClient.clasificarError(capturada!!))
        val mensaje = RetrofitClient.resolverMensajeErrorServidor(capturada)
        assertFalse(mensaje.contains("http", ignoreCase = true))
        assertFalse(mensaje.contains("SocketTimeoutException"))
    }
}
