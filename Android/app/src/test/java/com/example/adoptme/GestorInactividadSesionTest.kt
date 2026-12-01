package com.example.adoptme

import android.content.SharedPreferences
import com.example.adoptme.api.CategoriaErrorConexion
import com.example.adoptme.api.RetrofitClient
import com.example.adoptme.preferences.Preferencias
import com.example.adoptme.session.GestorInactividadSesion
import com.example.adoptme.session.LIMITE_INACTIVIDAD_SESION_MS
import com.example.adoptme.session.MotivoCierreSesion
import com.example.adoptme.session.haExpiradoPorInactividad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class GestorInactividadSesionTest {

    private class FakeSharedPreferences : SharedPreferences {
        val data = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? MutableSet<String>) ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = FakeEditor(data)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        private class FakeEditor(private val data: MutableMap<String, Any?>) : SharedPreferences.Editor {
            private val ops = mutableListOf<() -> Unit>()
            override fun putString(key: String?, value: String?) = apply { if (key != null) ops.add { data[key] = value } }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) ops.add { data[key] = values } }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) ops.add { data[key] = value } }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) ops.add { data[key] = value } }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) ops.add { data[key] = value } }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) ops.add { data[key] = value } }
            override fun remove(key: String?) = apply { if (key != null) ops.add { data.remove(key) } }
            override fun clear() = apply { ops.add { data.clear() } }
            override fun commit(): Boolean { apply(); return true }
            override fun apply() { ops.forEach { it() }; ops.clear() }
        }
    }

    @Test
    fun test01_constanteLimiteEs10MinutosExactos() {
        assertEquals(600_000L, LIMITE_INACTIVIDAD_SESION_MS)
    }

    @Test
    fun test02_menosDe10Minutos_conservaLaSesion() {
        val inicio = 1_000_000L
        assertFalse(haExpiradoPorInactividad(inicio, inicio + 599_999L))
    }

    @Test
    fun test03_exactamente10Minutos_venceLaSesion() {
        val inicio = 1_000_000L
        assertTrue(haExpiradoPorInactividad(inicio, inicio + 600_000L))
    }

    @Test
    fun test04_masDe10Minutos_venceLaSesion() {
        val inicio = 1_000_000L
        assertTrue(haExpiradoPorInactividad(inicio, inicio + 900_000L))
    }

    @Test
    fun test05_interaccionRenuevaUltimaActividad() {
        var reloj = 1_000_000L
        val prefs = Preferencias(FakeSharedPreferences())
        prefs.guardarSesionActiva(token = "jwt", correo = "u@adoptme.com", rol = "Adoptante")
        val gestor = GestorInactividadSesion(prefs, ahoraProvider = { reloj })
        gestor.inicializarAlIniciarSesion()

        reloj += 500_000L // 8m20s
        gestor.registrarActividad()
        assertEquals(1_500_000L, gestor.obtenerUltimaActividadMs())

        reloj += 500_000L // otros 8m20s desde la última interacción (16m40s total, <10m sin actividad)
        assertFalse(gestor.verificarExpiracionActual())
    }

    @Test
    fun test06_reabrirAppAntesDelLimite_conservaLaSesion() {
        var reloj = 2_000_000L
        val fakePrefs = FakeSharedPreferences()
        val prefs = Preferencias(fakePrefs)
        prefs.guardarSesionActiva(token = "jwt", correo = "centro@adoptme.com", rol = "Centro")
        val gestor1 = GestorInactividadSesion(prefs, ahoraProvider = { reloj })
        gestor1.inicializarAlIniciarSesion()

        // Simular cierre y reapertura 5 minutos después
        reloj += 300_000L
        val gestor2 = GestorInactividadSesion(prefs, ahoraProvider = { reloj })
        assertFalse(gestor2.evaluarExpiracionAlRestaurar())
        assertEquals("jwt", prefs.obtenerTokenSesionActiva())
        assertEquals("Centro", prefs.obtenerRolSesionActiva())
    }

    @Test
    fun test07_reabrirAppDespuesDelLimite_limpiaLaSesionAntesDeEntrar() {
        var reloj = 2_000_000L
        val prefs = Preferencias(FakeSharedPreferences())
        prefs.guardarSesionActiva(token = "jwt", correo = "admin@adoptme.com", rol = "Admin")
        val gestor1 = GestorInactividadSesion(prefs, ahoraProvider = { reloj })
        gestor1.inicializarAlIniciarSesion()

        // Simular reapertura 15 minutos después
        reloj += 900_000L
        val gestor2 = GestorInactividadSesion(prefs, ahoraProvider = { reloj })
        assertTrue(gestor2.evaluarExpiracionAlRestaurar())
        assertNull(prefs.obtenerTokenSesionActiva())
        assertNull(prefs.obtenerRolSesionActiva())
        assertEquals(
            "Tu sesión se cerró por inactividad. Inicia sesión nuevamente.",
            gestor2.consumirAvisoCierre()
        )
    }

    @Test
    fun test08_regresarDesdeSegundoPlanoDespuesDelLimite_cierraSesion() {
        var reloj = 3_000_000L
        val prefs = Preferencias(FakeSharedPreferences())
        prefs.guardarSesionActiva(token = "jwt", correo = "u@adoptme.com", rol = "Adoptante")
        val gestor = GestorInactividadSesion(prefs, ahoraProvider = { reloj })
        gestor.inicializarAlIniciarSesion()

        reloj += 600_000L
        assertTrue(gestor.verificarExpiracionActual())
        assertTrue(gestor.registrarCierreSesion(MotivoCierreSesion.INACTIVIDAD))
        assertNull(prefs.obtenerTokenSesionActiva())
        assertEquals(
            "Tu sesión se cerró por inactividad. Inicia sesión nuevamente.",
            gestor.consumirAvisoCierre()
        )
    }

    @Test
    fun test09_loginCorrectoInicializaActividadYLimpiaAvisosPrevios() {
        var reloj = 4_000_000L
        val prefs = Preferencias(FakeSharedPreferences())
        val gestor = GestorInactividadSesion(prefs, ahoraProvider = { reloj })
        gestor.registrarCierreSesion(MotivoCierreSesion.INACTIVIDAD)
        gestor.finalizarCicloCierre()

        prefs.guardarSesionActiva(token = "nuevo_jwt", correo = "u@adoptme.com", rol = "Adoptante")
        gestor.inicializarAlIniciarSesion()

        assertEquals(4_000_000L, prefs.obtenerUltimaActividad())
        assertNull(gestor.consumirAvisoCierre())
    }

    @Test
    fun test10_logoutManualNoMuestraMensajeDeExpiracion() {
        val prefs = Preferencias(FakeSharedPreferences())
        prefs.guardarSesionActiva(token = "jwt", correo = "u@adoptme.com", rol = "Adoptante")
        val gestor = GestorInactividadSesion(prefs)
        gestor.inicializarAlIniciarSesion()

        assertTrue(gestor.registrarCierreSesion(MotivoCierreSesion.MANUAL))
        assertNull(prefs.obtenerTokenSesionActiva())
        assertNull(gestor.consumirAvisoCierre())
    }

    @Test
    fun test11_http401AutenticadoDisparaCierreGlobalYMensajeVencido() {
        assertTrue(
            RetrofitClient.debeDispararCierrePor401(
                codigoHttp = 401,
                rutaUrl = "/api/Solicitudes/centro",
                teniaTokenAutenticado = true
            )
        )

        val prefs = Preferencias(FakeSharedPreferences())
        prefs.guardarSesionActiva(token = "jwt", correo = "u@adoptme.com", rol = "Centro")
        val gestor = GestorInactividadSesion(prefs)
        gestor.registrarCierreSesion(MotivoCierreSesion.TOKEN_VENCIDO)

        assertEquals("Tu sesión venció. Inicia sesión nuevamente.", gestor.consumirAvisoCierre())
    }

    @Test
    fun test12_http401EnLoginIncorrectoNoActivaLogoutGlobal() {
        assertFalse(
            RetrofitClient.debeDispararCierrePor401(
                codigoHttp = 401,
                rutaUrl = "/api/Usuarios/login",
                teniaTokenAutenticado = false
            )
        )
        assertFalse(
            RetrofitClient.debeDispararCierrePor401(
                codigoHttp = 401,
                rutaUrl = "/api/Usuarios/login",
                teniaTokenAutenticado = true
            )
        )
    }

    @Test
    fun test13_http403_404_409_500NoCierranSesion() {
        listOf(403, 404, 409, 500, 503).forEach { codigo ->
            assertFalse(
                "Código $codigo no debe cerrar sesión",
                RetrofitClient.debeDispararCierrePor401(
                    codigoHttp = codigo,
                    rutaUrl = "/api/Mascotas",
                    teniaTokenAutenticado = true
                )
            )
        }
    }

    @Test
    fun test14_errorDeRedNoCierraSesion() {
        assertEquals(CategoriaErrorConexion.SIN_INTERNET, RetrofitClient.clasificarError(UnknownHostException()))
        assertEquals(CategoriaErrorConexion.TIMEOUT_O_COLD_START, RetrofitClient.clasificarError(SocketTimeoutException()))
    }

    @Test
    fun test15_avisoSeConsumeUnaSolaVezYEvitaDuplicados() {
        val prefs = Preferencias(FakeSharedPreferences())
        prefs.guardarSesionActiva(token = "jwt", correo = "u@adoptme.com", rol = "Adoptante")
        val gestor = GestorInactividadSesion(prefs)

        assertTrue(gestor.registrarCierreSesion(MotivoCierreSesion.INACTIVIDAD))
        assertFalse(gestor.registrarCierreSesion(MotivoCierreSesion.INACTIVIDAD))

        val primero = gestor.consumirAvisoCierre()
        val segundo = gestor.consumirAvisoCierre()
        assertNotNull(primero)
        assertNull(segundo)
    }

    @Test
    fun test16_limpiarSesionEliminaDatosPrivadosYConservaPreferenciasVisuales() {
        val prefs = Preferencias(FakeSharedPreferences())
        prefs.guardarTema("u@adoptme.com", Preferencias.TEMA_OSCURO)
        prefs.guardarColorPrincipal("u@adoptme.com", Preferencias.COLOR_AZUL)
        prefs.guardarTamanoTexto("u@adoptme.com", Preferencias.TEXTO_GRANDE)

        prefs.guardarSesionActiva(
            token = "jwt_privado",
            correo = "u@adoptme.com",
            rol = "Centro",
            centroId = 12,
            estadoCentro = "Aprobado",
            centroActivo = true
        )
        prefs.guardarUltimaActividad(9_999_999L)

        prefs.limpiarSesionActiva()

        assertNull(prefs.obtenerTokenSesionActiva())
        assertNull(prefs.obtenerCorreoSesionActiva())
        assertNull(prefs.obtenerRolSesionActiva())
        assertNull(prefs.obtenerCentroIdSesionActiva())
        assertNull(prefs.obtenerEstadoCentroSesionActiva())
        assertEquals(0L, prefs.obtenerUltimaActividad())

        // Preferencias visuales conservadas
        assertEquals(Preferencias.TEMA_OSCURO, prefs.obtenerTema("u@adoptme.com"))
        assertEquals(Preferencias.COLOR_AZUL, prefs.obtenerColorPrincipal("u@adoptme.com"))
        assertEquals(Preferencias.TEXTO_GRANDE, prefs.obtenerTamanoTexto("u@adoptme.com"))
    }

    @Test
    fun test17_throttlingControlaEscriturasEnPreferenciasSinPerderMarcaEnMemoria() {
        var reloj = 5_000_000L
        val prefs = Preferencias(FakeSharedPreferences())
        prefs.guardarSesionActiva(token = "jwt", correo = "u@adoptme.com", rol = "Adoptante")
        val gestor = GestorInactividadSesion(prefs, ahoraProvider = { reloj }, throttleMs = 5_000L)
        gestor.inicializarAlIniciarSesion()

        reloj += 1_000L // Dentro de la ventana de throttle (5s)
        gestor.registrarActividad()
        assertEquals(5_001_000L, gestor.obtenerUltimaActividadMs())
        assertEquals(5_000_000L, prefs.obtenerUltimaActividad())

        reloj += 5_000L // Supera la ventana de throttle
        gestor.registrarActividad()
        assertEquals(5_006_000L, prefs.obtenerUltimaActividad())
    }
}
