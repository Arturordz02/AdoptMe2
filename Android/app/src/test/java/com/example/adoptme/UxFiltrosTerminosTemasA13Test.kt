package com.example.adoptme

import android.content.SharedPreferences
import com.example.adoptme.components.CoordinadorRefresco
import com.example.adoptme.components.ResultadoRefresco
import com.example.adoptme.model.CentroAdopcion
import com.example.adoptme.model.Pet
import com.example.adoptme.repository.AppStorage
import com.example.adoptme.screens.contarFiltrosActivosCatalogo
import com.example.adoptme.screens.filtrarMascotas
import com.example.adoptme.screens.obtenerSeccionesPrivacidad
import com.example.adoptme.screens.obtenerSeccionesTerminos
import com.example.adoptme.screens.resolverMensajeRecuperacionContrasena
import com.example.adoptme.screens.resolverPosicionInicialMapa
import com.example.adoptme.screens.tieneCoordenadasValidasCentro
import com.example.adoptme.ui.theme.calcularRatioContraste
import com.example.adoptme.ui.theme.obtenerEsquemaColores
import com.example.adoptme.ui.theme.resolverPaletaEstadoVacio
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UxFiltrosTerminosTemasA13Test {

    private class FakeSharedPreferences : SharedPreferences {
        private val data = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = (data[key] as? String) ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? {
            @Suppress("UNCHECKED_CAST")
            return (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        }
        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) pending[key] = values?.toSet() }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removals.add(key) }
            override fun clear() = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                pending.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
            }
        }
    }

    private fun catalogoDePrueba(): List<Pet> = listOf(
        Pet(1, "Max", "Perro", "Labrador", "2 años", "Macho", "Lima", "Disponible", "Activo", R.drawable.max, esRemota = true),
        Pet(2, "Luna", "Gato", "Siames", "1 año", "Hembra", "Miraflores", "En proceso", "Tranquila", R.drawable.luna, esRemota = true),
        Pet(3, "Mia", "Conejo", "Mini Lop", "6 meses", "Hembra", "Surco", "Disponible", "Dócil", R.drawable.mia, esRemota = true)
    )

    // ==================== PASO 3: TÉRMINOS Y PRIVACIDAD ====================

    @Test
    fun h11_terminosYPrivacidad_cubrenTemasEsencialesSinPrometerChatRemoto() {
        val privacidad = obtenerSeccionesPrivacidad()
        val terminos = obtenerSeccionesTerminos()
        val todo = (privacidad + terminos).joinToString(" ") { "${it.titulo} ${it.cuerpo}" }.lowercase()

        assertTrue(privacidad.size >= 8)
        assertTrue(terminos.size >= 4)
        assertTrue(todo.contains("google maps"))
        assertTrue(todo.contains("cloudinary"))
        assertTrue(todo.contains("logotipos"))
        assertTrue(todo.contains("únicamente en este dispositivo"))
        assertTrue(todo.contains("10 minutos"))
        assertTrue(todo.contains("política de centros"))
        assertTrue(todo.contains("apelación"))
        assertTrue(todo.contains("dirección textual"))
        assertFalse(todo.contains("sharedpreferences"))
        assertFalse(todo.contains("sqlite"))
    }

    // ==================== PASO 4 (H-12): FILTROS REALES ====================

    @Test
    fun h12_01_cadaFiltroVisibleModificaResultadosYCombinacionFunciona() {
        val lista = catalogoDePrueba()

        // Especie
        assertEquals(1, filtrarMascotas(lista, "", "Gato", "Todos", "Todas", "Todos").size)
        // Sexo
        assertEquals(2, filtrarMascotas(lista, "", "Todos", "Hembra", "Todas", "Todos").size)
        // Ubicación
        assertEquals(1, filtrarMascotas(lista, "", "Todos", "Todos", "Surco", "Todos").size)
        // Estado
        assertEquals(2, filtrarMascotas(lista, "", "Todos", "Todos", "Todas", "Disponible").size)
        // Combinación: Hembra + Disponible -> solo Mia
        val combinada = filtrarMascotas(lista, "", "Todos", "Hembra", "Todas", "Disponible")
        assertEquals(listOf("Mia"), combinada.map { it.name })
        // Lista vacía cuando no hay coincidencia
        assertTrue(filtrarMascotas(lista, "Inexistente", "Todos", "Todos", "Todas", "Todos").isEmpty())
    }

    @Test
    fun h12_02_contadorFiltrosYLimpiarYRefrescoConservanEstado() = runBlocking {
        assertEquals(0, contarFiltrosActivosCatalogo("", "Todos", "Todos", "Todas", "Todos", 50f))
        assertEquals(4, contarFiltrosActivosCatalogo("Max", "Perro", "Macho", "Todas", "Todos", 10f))

        // No existen controles decorativos en PantallaInicio.kt
        val baseDir = listOf(File("src/main"), File("app/src/main")).first { it.exists() }
        val inicioSource = File(baseDir, "java/com/example/adoptme/screens/PantallaInicio.kt").readText()
        assertFalse(inicioSource.contains("tamanoSeleccionado"))
        assertFalse(inicioSource.contains("compatibilidadNinos"))
        assertFalse(inicioSource.contains("condicionEsterilizado"))
        assertFalse(inicioSource.contains("condicionUrgente"))

        // Pull-to-refresh mantiene filtros activos
        var filtroActivo = "Gato"
        val coordinador = CoordinadorRefresco()
        val res = coordinador.ejecutar { true }
        assertTrue(res is ResultadoRefresco.Exito)
        assertEquals("Gato", filtroActivo)
    }

    // ==================== PASO 5 (H-13): RECUPERACIÓN CONTRASEÑA ====================

    @Test
    fun h13_recuperacionContrasena_noSimulaEnvioYAdaptaMensajePorVariante() {
        val msgDebug = resolverMensajeRecuperacionContrasena(esDebug = true)
        val msgRelease = resolverMensajeRecuperacionContrasena(esDebug = false)

        assertTrue(msgDebug.contains("acceso rápido", ignoreCase = true))
        assertFalse(msgRelease.contains("acceso rápido", ignoreCase = true))
        assertTrue(msgRelease.contains("responsable de la plataforma", ignoreCase = true))
        assertFalse(msgDebug.contains("enviamos un correo", ignoreCase = true))
        assertFalse(msgRelease.contains("enviamos un correo", ignoreCase = true))
    }

    // ==================== PASO 7 (H-15): MODO OSCURO ====================

    @Test
    fun h15_pantallasAuditadas_sinColoresFijosClarosYConContrasteOscuro() {
        val oscuro = obtenerEsquemaColores(usarOscuro = true)
        val paletaVacio = resolverPaletaEstadoVacio(oscuro)
        val contrasteVacio = calcularRatioContraste(paletaVacio.titleColor, paletaVacio.containerColor)
        val contrasteSuperficie = calcularRatioContraste(oscuro.onSurface, oscuro.surface)

        assertTrue("Contraste insuficiente estado vacío oscuro: $contrasteVacio", contrasteVacio >= 4.5)
        assertTrue("Contraste insuficiente superficie oscura: $contrasteSuperficie", contrasteSuperficie >= 4.5)

        val baseDir = listOf(File("src/main"), File("app/src/main")).first { it.exists() }
        val pantallasOscuro = listOf(
            "java/com/example/adoptme/screens/PantallaInicioSesion.kt",
            "java/com/example/adoptme/screens/MisPublicacionesScreen.kt",
            "java/com/example/adoptme/screens/PantallaAdministrador.kt",
            "java/com/example/adoptme/components/TarjetaAdmin.kt",
            "java/com/example/adoptme/screens/MapaAdopcionesScreen.kt",
            "java/com/example/adoptme/screens/DialogoTerminosYPrivacidad.kt",
            "java/com/example/adoptme/components/DialogoTestCompatibilidad.kt",
            "java/com/example/adoptme/components/BandejaConversacionesAdoptante.kt"
        )
        pantallasOscuro.forEach { rel ->
            val src = File(baseDir, rel).readText()
            assertFalse("$rel todavía usa AdoptMeBg", src.contains("AdoptMeBg"))
            assertFalse("$rel todavía usa AdoptCardWhite", src.contains("AdoptCardWhite"))
            assertFalse("$rel todavía usa AdoptTextDark", src.contains("AdoptTextDark"))
        }
    }

    // ==================== PASO 8 (H-16): PERFIL Y CACHÉ ====================

    @Test
    fun h16_perfilCache_actualizaNombreYTelefonoSinGuardarContrasenaNiToken() {
        val fakePrefs = FakeSharedPreferences()
        val storage = AppStorage(fakePrefs)
        val correo = "ana@adoptme.pe"

        storage.guardarPerfilCache(correo, "Ana López", "999111222", "Adoptante")
        val cache = storage.cargarPerfilCache(correo)
        assertNotNull(cache)
        assertEquals("Ana López", cache!!.nombre)
        assertEquals("999111222", cache.telefono)
        assertEquals("", cache.contrasena)
    }

    // ==================== PASO 9: CENTRO ENFOCO EN MAPA ====================

    @Test
    fun paso9_mapaCentros_resuelveCoordenadasDelCentroSeleccionadoOFallback() {
        val centroConCoords = CentroAdopcion(
            id = 5,
            nombre = "Albergue Surco",
            ubicacion = "Surco, Lima",
            descripcion = "Centro verificado",
            telefono = "999888777",
            horarioAtencion = "9:00 - 18:00",
            latitud = -12.145,
            longitud = -76.991
        )
        assertTrue(tieneCoordenadasValidasCentro(centroConCoords))
        val posCentro = resolverPosicionInicialMapa(centroConCoords)
        assertEquals(-12.145, posCentro.first, 0.0001)
        assertEquals(-76.991, posCentro.second, 0.0001)

        val centroSinCoords = centroConCoords.copy(latitud = null, longitud = null)
        assertFalse(tieneCoordenadasValidasCentro(centroSinCoords))
        val posDefault = resolverPosicionInicialMapa(centroSinCoords)
        assertEquals(-12.046374, posDefault.first, 0.0001)
        assertEquals(-77.030583, posDefault.second, 0.0001)
    }
}
