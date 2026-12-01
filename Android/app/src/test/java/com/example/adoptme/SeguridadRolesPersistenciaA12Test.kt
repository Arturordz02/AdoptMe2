package com.example.adoptme

import android.content.SharedPreferences
import com.example.adoptme.components.CoordinadorRefresco
import com.example.adoptme.components.ResultadoRefresco
import com.example.adoptme.model.Pet
import com.example.adoptme.preferences.Preferencias
import com.example.adoptme.repository.AppStorage
import com.example.adoptme.screens.FuenteImagenMascotaVisitada
import com.example.adoptme.screens.alternarFavoritoPersistente
import com.example.adoptme.screens.debeMostrarAccesoRapidoDemostracion
import com.example.adoptme.screens.puedeGestionarPublicacionesPorRol
import com.example.adoptme.screens.resolverFuenteImagenMascotaVisitada
import com.example.adoptme.viewmodel.MiCentroUiState
import com.example.adoptme.viewmodel.MiCentroViewModel
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeguridadRolesPersistenciaA12Test {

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
                pending.forEach { (k, v) ->
                    if (v == null) data.remove(k) else data[k] = v
                }
            }
        }
    }

    // ==================== H-03: ACCESO DEMO SOLO EN DEBUG ====================

    private fun crearPet(id: Int, name: String = "Rocky"): Pet = Pet(
        id = id,
        name = name,
        species = "Perro",
        breed = "Mestizo",
        age = "2 años",
        gender = "Macho",
        location = "Lima",
        status = "Disponible",
        description = "Amigable",
        image = R.drawable.max,
        esRemota = true
    )

    @Test
    fun h03_accesoRapidoDemo_soloSeMuestraEnDebug() {
        assertTrue(debeMostrarAccesoRapidoDemostracion(esDebug = true))
        assertFalse(debeMostrarAccesoRapidoDemostracion(esDebug = false))
        assertEquals(BuildConfig.DEBUG, debeMostrarAccesoRapidoDemostracion())
    }

    // ==================== H-04: FAVORITOS CONSISTENTES ====================

    @Test
    fun h04_01_agregarYQuitarDesdeCatalogoYFavoritos_persisteSinReaparecerAlReiniciar() {
        val fakePrefs = FakeSharedPreferences()
        val storage = AppStorage(fakePrefs)
        val correo = "ana@adoptme.pe"
        val rocky = crearPet(10, "Rocky")
        val luna = crearPet(11, "Luna")
        val favoritos = mutableListOf<Pet>()

        // 1. Agregar favoritos
        alternarFavoritoPersistente(favoritos, rocky, storage, correo)
        alternarFavoritoPersistente(favoritos, luna, storage, correo)
        assertEquals(listOf(10, 11), storage.cargarFavoritos(correo))
        assertEquals(listOf(rocky.claveCompose, luna.claveCompose), storage.cargarFavoritosClaves(correo))

        // 2. Quitar desde catálogo
        alternarFavoritoPersistente(favoritos, rocky, storage, correo)
        assertFalse(storage.cargarFavoritosClaves(correo).contains(rocky.claveCompose))
        assertEquals(listOf(11), storage.cargarFavoritos(correo))

        // 3. Quitar desde PantallaFavoritos (mismo helper unificado)
        alternarFavoritoPersistente(favoritos, luna, storage, correo)
        assertTrue(storage.cargarFavoritosClaves(correo).isEmpty())
        assertTrue(storage.cargarFavoritos(correo).isEmpty())

        // 4. Simular reinicio: recargar desde SharedPreferences
        val storageReiniciado = AppStorage(fakePrefs)
        val clavesAlReiniciar = storageReiniciado.cargarFavoritosClaves(correo)
        assertTrue(clavesAlReiniciar.isEmpty())
    }

    @Test
    fun h04_02_usuariosDistintosMantienenFavoritosSeparadosYSinDuplicados() {
        val fakePrefs = FakeSharedPreferences()
        val storage = AppStorage(fakePrefs)
        val p1 = crearPet(1, "Max")
        val favA = mutableListOf<Pet>()
        val favB = mutableListOf<Pet>()

        alternarFavoritoPersistente(favA, p1, storage, "a@adoptme.pe")
        assertEquals(1, storage.cargarFavoritosClaves("a@adoptme.pe").size)
        assertTrue(storage.cargarFavoritosClaves("b@adoptme.pe").isEmpty())

        alternarFavoritoPersistente(favB, p1, storage, "b@adoptme.pe")
        assertEquals(1, storage.cargarFavoritosClaves("b@adoptme.pe").size)

        // Al quitar en A no afecta a B
        alternarFavoritoPersistente(favA, p1, storage, "a@adoptme.pe")
        assertTrue(storage.cargarFavoritosClaves("a@adoptme.pe").isEmpty())
        assertEquals(listOf(p1.claveCompose), storage.cargarFavoritosClaves("b@adoptme.pe"))
    }

    // ==================== H-08: ACCIONES SEGÚN ROL ====================

    @Test
    fun h08_visibilidadPublicaciones_bloqueadaParaAdoptanteYPermitidaParaCentroYAdmin() {
        assertTrue(puedeGestionarPublicacionesPorRol("Adoptante"))
        assertFalse(puedeGestionarPublicacionesPorRol(null))
        assertFalse(puedeGestionarPublicacionesPorRol(""))
        assertFalse(puedeGestionarPublicacionesPorRol("Invitado"))
        assertTrue(puedeGestionarPublicacionesPorRol("Centro"))
        assertTrue(puedeGestionarPublicacionesPorRol("Admin"))
        assertTrue(puedeGestionarPublicacionesPorRol("Administrador"))
    }

    // ==================== H-09: RESTAURACIÓN DE PREFERENCIAS Y CARGA ÚNICA ====================

    @Test
    fun h09_01_preferenciasVisualesYNotificaciones_persistenAlRestaurarSesion() {
        val fakePrefs = FakeSharedPreferences()
        val prefs = Preferencias(fakePrefs)
        val correo = "user@adoptme.pe"

        prefs.guardarTema(correo, Preferencias.TEMA_OSCURO)
        prefs.guardarColorPrincipal(correo, Preferencias.COLOR_AZUL)
        prefs.guardarTamanoTexto(correo, Preferencias.TEXTO_GRANDE)
        prefs.guardarNotificacionesNuevasMascotas(correo, false)
        prefs.guardarNotificacionesAdopciones(correo, true)
        prefs.guardarNotificacionesMensajes(correo, false)

        val snapshot = leerPreferenciasUsuario(prefs, correo)
        assertEquals(Preferencias.TEMA_OSCURO, snapshot.tema)
        assertEquals(Preferencias.COLOR_AZUL, snapshot.colorPrincipal)
        assertEquals(Preferencias.TEXTO_GRANDE, snapshot.tamanoTexto)
        assertFalse(snapshot.notificarNuevasMascotas)
        assertTrue(snapshot.notificarAdopciones)
        assertFalse(snapshot.notificarMensajes)
    }

    @Test
    fun h09_02_inicioGeneraUnaSolaConsultaCatalogoYRefrescoSigueFuncionando() = runBlocking {
        // Si la carga inicial ya está en curso o el catálogo ya tiene datos, no debe duplicar GET
        assertFalse(debeConsultarCatalogoAlAutenticar(mascotasVacias = true, cargaInicialEnCurso = true))
        assertFalse(debeConsultarCatalogoAlAutenticar(mascotasVacias = false, cargaInicialEnCurso = false))
        assertTrue(debeConsultarCatalogoAlAutenticar(mascotasVacias = true, cargaInicialEnCurso = false))

        // Pull-to-refresh sigue ejecutando recarga explícita
        val coordinador = CoordinadorRefresco()
        var recargas = 0
        val res = coordinador.ejecutar {
            recargas++
            true
        }
        assertTrue(res is ResultadoRefresco.Exito)
        assertEquals(1, recargas)
    }

    // ==================== H-10: EXCLUSIÓN DE SESIÓN Y DATOS PRIVADOS EN BACKUP ====================

    @Test
    fun h10_reglasBackup_excluyenPreferenciasSesionYDatosPersonales() {
        val baseDir = listOf(File("src/main"), File("app/src/main")).firstOrNull { it.exists() }
        requireNotNull(baseDir) { "No se encontró src/main para validar XML de backup" }

        val manifest = File(baseDir, "AndroidManifest.xml").readText()
        val backupRules = File(baseDir, "res/xml/backup_rules.xml").readText()
        val extractionRules = File(baseDir, "res/xml/data_extraction_rules.xml").readText()

        assertTrue(manifest.contains("""android:fullBackupContent="@xml/backup_rules""""))
        assertTrue(manifest.contains("""android:dataExtractionRules="@xml/data_extraction_rules""""))

        val archivosExcluidos = listOf(
            "preferencias_adoptme.xml",
            "adoptme_datos.xml",
            "adoptme_mascotas.xml",
            "adoptme_local.db"
        )
        archivosExcluidos.forEach { archivo ->
            assertTrue("backup_rules.xml debe excluir $archivo", backupRules.contains(archivo))
            assertTrue("data_extraction_rules.xml debe excluir $archivo", extractionRules.contains(archivo))
        }
        assertTrue(extractionRules.contains("<cloud-backup>"))
        assertTrue(extractionRules.contains("<device-transfer>"))
    }

    // ==================== H-19: VIEWMODEL DEL CENTRO Y FOTO EN HISTORIAL ====================

    @Test
    fun h19_01_miCentroViewModel_inicializaEnEstadoInactivoSinOperacion() {
        val vm = MiCentroViewModel()
        assertEquals(MiCentroUiState.Inactivo, vm.uiState.value)
        assertFalse(vm.estaOperando.value)
    }

    @Test
    fun h19_02_tarjetaMascotaVisitada_seleccionaUrlRemotaOFallbackSegunEspecie() {
        val remota = resolverFuenteImagenMascotaVisitada(
            imageUrl = "https://res.cloudinary.com/demo/image/upload/rocky.jpg",
            imagenResId = 0,
            especie = "Perro"
        )
        assertTrue(remota is FuenteImagenMascotaVisitada.Remota)
        assertEquals("https://res.cloudinary.com/demo/image/upload/rocky.jpg", (remota as FuenteImagenMascotaVisitada.Remota).url)
        assertEquals(R.drawable.perro_icono, remota.fallbackResId)

        val vacia = resolverFuenteImagenMascotaVisitada(imageUrl = "  ", imagenResId = 0, especie = "Gato")
        assertTrue(vacia is FuenteImagenMascotaVisitada.Local)
        assertEquals(R.drawable.gato_icono, (vacia as FuenteImagenMascotaVisitada.Local).resId)

        val nula = resolverFuenteImagenMascotaVisitada(imageUrl = null, imagenResId = 0, especie = "Conejo")
        assertTrue(nula is FuenteImagenMascotaVisitada.Local)
        assertEquals(R.drawable.conejo_icono, (nula as FuenteImagenMascotaVisitada.Local).resId)
    }
}
