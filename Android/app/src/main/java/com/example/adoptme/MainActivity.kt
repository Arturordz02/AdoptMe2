package com.example.adoptme

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.adoptme.session.GestorInactividadSesion
import com.example.adoptme.session.MotivoCierreSesion
import kotlinx.coroutines.delay
import com.example.adoptme.api.RetrofitClient
import com.example.adoptme.database.AdoptMeDatabase
import com.example.adoptme.datastore.CatalogoDataStore
import com.example.adoptme.entity.MascotaVisitadaEntity
import com.example.adoptme.mapper.toDomain
import com.example.adoptme.mapper.toDto
import com.example.adoptme.mapper.toPet
import com.example.adoptme.model.ActualizarEstadoSolicitudRequestDto
import com.example.adoptme.model.AdoptionRequest
import com.example.adoptme.model.MensajeChat
import com.example.adoptme.model.NotificationItem
import com.example.adoptme.model.Pet
import com.example.adoptme.rules.localizarMascotaParaAprobacion
import com.example.adoptme.rules.puedeAprobarSolicitud
import com.example.adoptme.preferences.Preferencias
import com.example.adoptme.repository.AppStorage
import com.example.adoptme.repository.MascotaStorage
import com.example.adoptme.repository.normalizarCorreoUsuario
import com.example.adoptme.repository.sincronizarPublicacionesUsuario
import com.example.adoptme.screens.MisPublicacionesScreen
import com.example.adoptme.screens.PantallaAdministrador
import com.example.adoptme.screens.PantallaCentro
import com.example.adoptme.screens.PantallaChat
import com.example.adoptme.screens.PantallaEstadoCentro
import com.example.adoptme.screens.PantallaInicioSesion
import com.example.adoptme.screens.PantallaPrincipalAdoptante
import com.example.adoptme.screens.PantallaPublicarMascota
import com.example.adoptme.screens.PantallaRegistro
import com.example.adoptme.screens.SolicitudesCentroScreen
import com.example.adoptme.screens.construirDtoAprobacionCentro
import com.example.adoptme.screens.construirDtoRechazoCentro
import com.example.adoptme.screens.contarSolicitudesActivasCentro
import com.example.adoptme.screens.resolverMensajeErrorEdicionMascota
import com.example.adoptme.screens.resolverMensajeErrorEliminacionMascota
import com.example.adoptme.screens.resolverMensajeErrorSolicitudCentro
import com.example.adoptme.viewmodel.MiCentroViewModel
import com.example.adoptme.viewmodel.AdminCentrosViewModel
import com.example.adoptme.model.UsuarioRegistrado
import com.example.adoptme.ui.theme.AdoptMeTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

data class PreferenciasUsuarioSnapshot(
    val tema: String = Preferencias.TEMA_SISTEMA,
    val colorPrincipal: String = Preferencias.COLOR_VERDE,
    val tamanoTexto: String = Preferencias.TEXTO_NORMAL,
    val notificarNuevasMascotas: Boolean = true,
    val notificarAdopciones: Boolean = true,
    val notificarMensajes: Boolean = true
)

fun leerPreferenciasUsuario(preferencias: Preferencias, correo: String): PreferenciasUsuarioSnapshot {
    if (correo.isBlank()) return PreferenciasUsuarioSnapshot()
    return PreferenciasUsuarioSnapshot(
        tema = preferencias.obtenerTema(correo),
        colorPrincipal = preferencias.obtenerColorPrincipal(correo),
        tamanoTexto = preferencias.obtenerTamanoTexto(correo),
        notificarNuevasMascotas = preferencias.obtenerNotificacionesNuevasMascotas(correo),
        notificarAdopciones = preferencias.obtenerNotificacionesAdopciones(correo),
        notificarMensajes = preferencias.obtenerNotificacionesMensajes(correo)
    )
}

fun debeConsultarCatalogoAlAutenticar(mascotasVacias: Boolean, cargaInicialEnCurso: Boolean): Boolean =
    mascotasVacias && !cargaInicialEnCurso

class MainActivity : ComponentActivity() {

    private var gestorInactividadRef: GestorInactividadSesion? = null
    private val miCentroViewModel: MiCentroViewModel by viewModels()

    override fun onUserInteraction() {
        super.onUserInteraction()
        gestorInactividadRef?.registrarActividad()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Inicialización de persistencia local
        val almacenamientoMascotas = MascotaStorage(applicationContext)
        val almacenamientoApp = AppStorage(applicationContext)
        val preferencias = Preferencias(applicationContext)
        val catalogoDataStore = CatalogoDataStore.obtenerInstancia(applicationContext)
        val gestorInactividad = GestorInactividadSesion(preferencias)
        gestorInactividadRef = gestorInactividad

        // Conectar Retrofit con SharedPreferences para usar el Token JWT
        // La URL base es establecida determinísticamente por BuildConfig.BASE_URL (Render por defecto)
        RetrofitClient.preferencias = preferencias

        // Migración idempotente de claves globales antiguas
        almacenamientoApp.migrarDatosAntiguosSiExisten()
        preferencias.migrarPreferenciasAntiguasSiExisten()

        // Evaluar inactividad ANTES de restaurar la sesión para no exponer pantallas privadas
        gestorInactividad.evaluarExpiracionAlRestaurar()

        setContent {
            val coroutineScope = rememberCoroutineScope()
            // 2. Estados globales de sesión (con persistencia segura)
            var avisoExpiracionSesion by remember { mutableStateOf(gestorInactividad.consumirAvisoCierre()) }
            var tokenSesion by remember { mutableStateOf<String?>(preferencias.obtenerTokenSesionActiva()) }
            var correoSesionActiva by remember { mutableStateOf(preferencias.obtenerCorreoSesionActiva() ?: "") }
            var rolUsuario by remember { mutableStateOf<String?>(preferencias.obtenerRolSesionActiva()) }
            var idCentroActivo by remember { mutableStateOf<Int?>(preferencias.obtenerCentroIdSesionActiva()) }
            var estadoCentroActivo by remember { mutableStateOf<String?>(preferencias.obtenerEstadoCentroSesionActiva()) }
            var centroActivoFlag by remember { mutableStateOf(preferencias.esCentroActivoSesionActiva()) }
            var centroDemostrativoFlag by remember { mutableStateOf(preferencias.esCentroDemostrativoSesionActiva()) }
            var mostrarPublicarMascotaCentro by remember { mutableStateOf(false) }
            var mostrarMisPublicacionesCentro by remember { mutableStateOf(false) }
            var mostrarSolicitudesCentro by remember { mutableStateOf(false) }
            var cargandoSolicitudesCentro by remember { mutableStateOf(false) }
            var errorSolicitudesCentro by remember { mutableStateOf<String?>(null) }
            var procesandoSolicitudCentroId by remember { mutableStateOf<Int?>(null) }
            var mensajeEventoSolicitudesCentro by remember { mutableStateOf<String?>(null) }

            val usuariosRegistrados = remember { mutableStateListOf<UsuarioRegistrado>() }
            var usuarioActualSesion by remember { mutableStateOf<UsuarioRegistrado?>(null) }
            var mostrarRegistro by remember { mutableStateOf(false) }
            var mensajeExitoRegistro by remember { mutableStateOf<String?>(null) }
            var correoRegistrado by remember { mutableStateOf("") }

            // 3. Preferencias de apariencia y tema (restauradas desde el primer frame si hay sesión activa)
            val prefsIniciales = remember(correoSesionActiva) {
                leerPreferenciasUsuario(preferencias, correoSesionActiva)
            }
            var temaSeleccionado by remember { mutableStateOf(prefsIniciales.tema) }
            var colorSeleccionado by remember { mutableStateOf(prefsIniciales.colorPrincipal) }
            var tamanoTextoSeleccionado by remember { mutableStateOf(prefsIniciales.tamanoTexto) }

            // 4. Preferencias de filtros y notificaciones (aisladas por usuario)
            var mascotaPreferida by remember { mutableStateOf(Preferencias.MASCOTA_TODAS) }
            var ubicacionPreferida by remember { mutableStateOf(Preferencias.UBICACION_TODAS) }
            var ordenPredeterminado by remember { mutableStateOf(Preferencias.ORDEN_RECIENTES) }
            var soloDisponibles by remember { mutableStateOf(false) }
            var notificarNuevasMascotas by remember { mutableStateOf(prefsIniciales.notificarNuevasMascotas) }
            var notificarAdopciones by remember { mutableStateOf(prefsIniciales.notificarAdopciones) }
            var notificarMensajes by remember { mutableStateOf(prefsIniciales.notificarMensajes) }


            AdoptMeTheme(
                tema = temaSeleccionado,
                colorPrincipal = colorSeleccionado,
                tamanoTexto = tamanoTextoSeleccionado
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial)
                                    gestorInactividad.registrarActividad()
                                }
                            }
                        }
                ) {
                Surface {
                    // 5. Listas reactivas principales (fuente única de verdad)
                    val mascotasPublicadas = remember {
                        mutableStateListOf<Pet>().apply {
                            addAll(almacenamientoMascotas.cargarMascotas().filter { it.esRemota && it.creadoPorCorreo.isNotBlank() })
                        }
                    }

                    // Catálogo de producción: únicamente mascotas remotas reales de Neon
                    val mascotas = remember { mutableStateListOf<Pet>() }
                    val mascotasFavoritas = remember { mutableStateListOf<Pet>() }
                    val mascotasVisitadas = remember { mutableStateListOf<MascotaVisitadaEntity>() }
                    val notificaciones = remember { mutableStateListOf<NotificationItem>() }
                    val solicitudesAdopcion = remember { mutableStateListOf<AdoptionRequest>() }

                    // Estados de carga y error del catálogo remoto
                    var cargandoCatalogo by remember { mutableStateOf(true) }
                    var errorCatalogo by remember { mutableStateOf<String?>(null) }
                    var recargarCatalogoTrigger by remember { mutableStateOf(0) }
                    var recargarSolicitudesTrigger by remember { mutableStateOf(0) }
                    val procesandoSolicitudIds = remember { mutableStateListOf<Int>() }
                    val procesandoMascotaIds = remember { mutableStateListOf<Int>() }

                    val recargarCatalogoSuspend: suspend (Boolean) -> Boolean = { silencioso ->
                        try {
                            if (!silencioso && mascotas.isEmpty()) {
                                cargandoCatalogo = true
                            }
                            errorCatalogo = null
                            val mascotasRemotas = RetrofitClient.mascotasApi.obtenerMascotas().map { it.toPet() }

                            Log.d(
                                "ADOPTME_RETROFIT",
                                "Consulta exitosa. Mascotas recibidas: ${mascotasRemotas.size}"
                            )

                            mascotas.clear()
                            mascotas.addAll(mascotasRemotas)
                            cargandoCatalogo = false

                            if (correoSesionActiva.isNotBlank()) {
                                val sincronizadas = sincronizarPublicacionesUsuario(
                                    correoUsuario = correoSesionActiva,
                                    mascotasRemotas = mascotasRemotas,
                                    publicacionesLocales = mascotasPublicadas
                                )
                                mascotasPublicadas.clear()
                                mascotasPublicadas.addAll(sincronizadas)
                                almacenamientoMascotas.guardarMascotas(mascotasPublicadas)

                                val clavesFavoritas = almacenamientoApp.cargarFavoritosClaves(correoSesionActiva)
                                val favoritosCatalogo = mascotas.filter { pet ->
                                    pet.esRemota && clavesFavoritas.contains(pet.claveCompose)
                                }
                                mascotasFavoritas.clear()
                                mascotasFavoritas.addAll(
                                    com.example.adoptme.repository.reconciliarFavoritosConCatalogo(
                                        favoritos = favoritosCatalogo,
                                        catalogo = mascotas
                                    )
                                )
                            }
                            true
                        } catch (e: Exception) {
                            cargandoCatalogo = false
                            if (!silencioso || mascotas.isEmpty()) {
                                errorCatalogo = e.localizedMessage ?: "Error al conectar con el servidor"
                            }
                            Log.e("ADOPTME_RETROFIT", "Error consultando Neon", e)
                            false
                        }
                    }

                    val recargarSolicitudesSuspend: suspend (Boolean) -> Boolean = { silencioso ->
                        if (correoSesionActiva.isBlank()) {
                            false
                        } else when (rolUsuario) {
                            "Admin", "Administrador" -> {
                                try {
                                    val respuesta = RetrofitClient.solicitudesApi.obtenerSolicitudesAdmin()
                                    if (respuesta.isSuccessful && respuesta.body() != null) {
                                        val remotas = respuesta.body()!!.map { it.toDomain() }
                                        solicitudesAdopcion.clear()
                                        solicitudesAdopcion.addAll(remotas.distinctBy { it.id })
                                        true
                                    } else {
                                        if (!silencioso) {
                                            val errorMsg = when (respuesta.code()) {
                                                401 -> "Sesión expirada o no autorizada."
                                                403 -> "Acceso denegado: se requieren permisos de Administrador."
                                                else -> "Error en el servidor al obtener solicitudes (${respuesta.code()})."
                                            }
                                            Toast.makeText(applicationContext, errorMsg, Toast.LENGTH_LONG).show()
                                        }
                                        false
                                    }
                                } catch (e: Exception) {
                                    Log.e("ADOPTME_SOLICITUDES", "Error de red consultando solicitudes admin", e)
                                    if (!silencioso) {
                                        Toast.makeText(applicationContext, "Error de conexión al cargar solicitudes del servidor.", Toast.LENGTH_LONG).show()
                                    }
                                    false
                                }
                            }
                            "Adoptante" -> {
                                try {
                                    val respuesta = RetrofitClient.solicitudesApi.obtenerMisSolicitudes()
                                    if (respuesta.isSuccessful && respuesta.body() != null) {
                                        val remotas = respuesta.body()!!.map { it.toDomain() }
                                        solicitudesAdopcion.clear()
                                        solicitudesAdopcion.addAll(remotas.distinctBy { it.id })
                                        true
                                    } else {
                                        false
                                    }
                                } catch (e: Exception) {
                                    Log.e("ADOPTME_SOLICITUDES", "Error al consultar mis solicitudes", e)
                                    false
                                }
                            }
                            "Centro" -> {
                                if (!silencioso && solicitudesAdopcion.isEmpty()) {
                                    cargandoSolicitudesCentro = true
                                }
                                errorSolicitudesCentro = null
                                try {
                                    val respuesta = RetrofitClient.solicitudesApi.obtenerSolicitudesCentro()
                                    if (respuesta.isSuccessful && respuesta.body() != null) {
                                        val remotas = respuesta.body()!!.map { it.toDomain() }
                                        solicitudesAdopcion.clear()
                                        solicitudesAdopcion.addAll(remotas.distinctBy { it.id })
                                        true
                                    } else {
                                        if (!silencioso || solicitudesAdopcion.isEmpty()) {
                                            errorSolicitudesCentro = resolverMensajeErrorSolicitudCentro(respuesta.code())
                                        }
                                        false
                                    }
                                } catch (e: Exception) {
                                    Log.e("ADOPTME_SOLICITUDES", "Error al consultar solicitudes del centro", e)
                                    if (!silencioso || solicitudesAdopcion.isEmpty()) {
                                        errorSolicitudesCentro = "No se pudo conectar con el servidor para cargar tus solicitudes."
                                    }
                                    false
                                } finally {
                                    cargandoSolicitudesCentro = false
                                }
                            }
                            else -> false
                        }
                    }

                    LaunchedEffect(recargarCatalogoTrigger) {
                        recargarCatalogoSuspend(false)
                    }

                    // Sincronización real de solicitudes de adopción con el backend ASP.NET Core y Neon
                    LaunchedEffect(correoSesionActiva, rolUsuario, recargarSolicitudesTrigger) {
                        recargarSolicitudesSuspend(false)
                    }

                    // Sincronizar publicaciones y favoritos del usuario autenticado en cuanto inicia sesión
                    LaunchedEffect(correoSesionActiva) {
                        if (correoSesionActiva.isNotBlank()) {
                            // 0. Restaurar preferencias visuales y de notificaciones del usuario
                            val prefsUsuario = leerPreferenciasUsuario(preferencias, correoSesionActiva)
                            temaSeleccionado = prefsUsuario.tema
                            colorSeleccionado = prefsUsuario.colorPrincipal
                            tamanoTextoSeleccionado = prefsUsuario.tamanoTexto
                            notificarNuevasMascotas = prefsUsuario.notificarNuevasMascotas
                            notificarAdopciones = prefsUsuario.notificarAdopciones
                            notificarMensajes = prefsUsuario.notificarMensajes
                            // 1. Migración idempotente de catálogo desde SharedPreferences hacia Preferences DataStore
                            try {
                                catalogoDataStore.migrarDesdeSharedPreferencesSiEsNecesario(
                                    correo = correoSesionActiva,
                                    sharedPreferences = preferencias.obtenerSharedPreferencesInterno()
                                )
                            } catch (e: Exception) {
                                Log.e("DATASTORE_CATALOGO", "Error durante migración de catálogo a DataStore", e)
                            }

                            // 2. Colectar Preferences DataStore reactivamente sin bloquear el hilo principal
                            launch {
                                catalogoDataStore.obtenerPreferencias(correoSesionActiva).collect { prefs ->
                                    mascotaPreferida = prefs.mascotaPreferida
                                    ubicacionPreferida = prefs.ubicacionPreferida
                                    ordenPredeterminado = prefs.ordenPredeterminado
                                    soloDisponibles = prefs.soloDisponibles
                                    Log.d("DATASTORE_CATALOGO", "Preferencias DataStore actualizadas: mascota=${prefs.mascotaPreferida}, ubicacion=${prefs.ubicacionPreferida}, orden=${prefs.ordenPredeterminado}, disponibles=${prefs.soloDisponibles}")
                                }
                            }

                            // Cargar perfil desde cache si aún es nulo
                            if (usuarioActualSesion == null) {
                                usuarioActualSesion = almacenamientoApp.cargarPerfilCache(correoSesionActiva)
                            }

                            // Consultar perfil remoto desde Neon Web API con JWT
                            try {
                                val respPerfil = RetrofitClient.usuariosApi.obtenerPerfil()
                                if (respPerfil.isSuccessful) {
                                    val perfilRemoto = respPerfil.body()
                                    if (perfilRemoto != null) {
                                        val usuarioActualizado = UsuarioRegistrado(
                                            nombre = perfilRemoto.nombre,
                                            correo = normalizarCorreoUsuario(perfilRemoto.correo),
                                            contrasena = "",
                                            telefono = perfilRemoto.telefono,
                                            rol = perfilRemoto.rol
                                        )
                                        usuarioActualSesion = usuarioActualizado
                                        almacenamientoApp.guardarPerfilCache(
                                            correo = correoSesionActiva,
                                            nombre = perfilRemoto.nombre,
                                            telefono = perfilRemoto.telefono,
                                            rol = perfilRemoto.rol,
                                            id = perfilRemoto.id
                                        )
                                        Log.d("ADOPTME_PERFIL", "Perfil de Neon sincronizado: ${perfilRemoto.nombre} (${perfilRemoto.rol})")
                                    }
                                } else {
                                    Log.w("ADOPTME_PERFIL", "No se pudo obtener perfil de Neon. Código: ${respPerfil.code()}")
                                }
                            } catch (e: Exception) {
                                Log.e("ADOPTME_PERFIL", "Error consultando perfil en Neon", e)
                            }

                            if (debeConsultarCatalogoAlAutenticar(mascotas.isEmpty(), cargandoCatalogo)) {
                                recargarCatalogoSuspend(false)
                            } else {
                                val sincronizadas = sincronizarPublicacionesUsuario(
                                    correoUsuario = correoSesionActiva,
                                    mascotasRemotas = mascotas.toList(),
                                    publicacionesLocales = mascotasPublicadas
                                )
                                mascotasPublicadas.clear()
                                mascotasPublicadas.addAll(sincronizadas)
                                almacenamientoMascotas.guardarMascotas(mascotasPublicadas)

                                val clavesFavoritas = almacenamientoApp.cargarFavoritosClaves(correoSesionActiva)
                                val favoritosCatalogo = mascotas.filter { pet ->
                                    pet.esRemota && clavesFavoritas.contains(pet.claveCompose)
                                }
                                mascotasFavoritas.clear()
                                mascotasFavoritas.addAll(
                                    com.example.adoptme.repository.reconciliarFavoritosConCatalogo(
                                        favoritos = favoritosCatalogo,
                                        catalogo = mascotas
                                    )
                                )
                            }

                            almacenamientoApp.limpiarNotificacionesPrueba(correoSesionActiva)
                            notificaciones.clear()
                            notificaciones.addAll(almacenamientoApp.cargarNotificaciones(correoSesionActiva))
                        }
                    }

                    // Observar historial de mascotas visitadas con Room (SQLite) aislado por usuario
                    LaunchedEffect(correoSesionActiva) {
                        if (correoSesionActiva.isNotBlank()) {
                            val correoNorm = normalizarCorreoUsuario(correoSesionActiva)
                            try {
                                AdoptMeDatabase.obtenerInstancia(applicationContext)
                                    .mascotaVisitadaDao()
                                    .observarMascotasVisitadas(correoNorm, 10)
                                    .collect { lista ->
                                        mascotasVisitadas.clear()
                                        mascotasVisitadas.addAll(lista)
                                    }
                            } catch (e: Exception) {
                                Log.e("ROOM_SQLITE", "Error observando mascotas visitadas en SQLite", e)
                            }
                        } else {
                            mascotasVisitadas.clear()
                        }
                    }

                    // Estados de navegación para detalle y adopción
                    var mascotaSeleccionada by remember { mutableStateOf<Pet?>(null) }
                    var mostrarPantallaAdopcion by remember { mutableStateOf(false) }

                    // Estados para el chat local entre Adoptante y Centro
                    var idCentroSeleccionado by remember { mutableStateOf(preferencias.obtenerCentroIdSesionActiva() ?: 0) }
                    var nombreCentroSeleccionado by remember { mutableStateOf("") }
                    var correoCentroSeleccionado by remember { mutableStateOf("") }
                    var correoAdoptanteSeleccionado by remember { mutableStateOf("") }
                    var chatAbiertoCentro by remember { mutableStateOf(false) }
                    val mensajesChatActuales = remember { mutableStateListOf<MensajeChat>() }

                    // 6. Comunicación entre Activities mediante Intent y ActivityResultLauncher
                    val launcherDetalle = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.StartActivityForResult()
                    ) { resultado ->
                        if (resultado.resultCode == Activity.RESULT_OK) {
                            val petId = resultado.data?.getIntExtra("petId", resultado.data?.getIntExtra("id", 0) ?: 0) ?: 0
                            val mascotaEncontrada = if (petId > 0) {
                                mascotas.find { it.id == petId }
                            } else {
                                val nombre = resultado.data?.getStringExtra("nombre") ?: ""
                                mascotas.find { it.name.equals(nombre, ignoreCase = true) }
                            }
                            if (mascotaEncontrada != null) {
                                mascotaSeleccionada = mascotaEncontrada
                                mostrarPantallaAdopcion = true
                            }
                        }
                    }

                    val abrirDetalleActivity: (Pet) -> Unit = { pet ->
                        if (correoSesionActiva.isNotBlank() && pet.id > 0) {
                            coroutineScope.launch {
                                try {
                                    AdoptMeDatabase.obtenerInstancia(applicationContext)
                                        .mascotaVisitadaDao()
                                        .registrarVisita(
                                            MascotaVisitadaEntity(
                                                correoUsuario = normalizarCorreoUsuario(correoSesionActiva),
                                                mascotaId = pet.id,
                                                nombre = pet.name,
                                                especie = pet.species,
                                                raza = pet.breed,
                                                edad = pet.age,
                                                genero = pet.gender,
                                                ubicacion = pet.location,
                                                estado = pet.status,
                                                descripcion = pet.description,
                                                imagenResId = com.example.adoptme.components.resolverImagenPlaceholderPorEspecie(pet.species),
                                                imageUrl = com.example.adoptme.components.resolverUrlImagenMascota(pet.imageUrl),
                                                creadoPorCorreo = pet.creadoPorCorreo,
                                                fechaUltimaVisita = System.currentTimeMillis()
                                            )
                                        )
                                } catch (e: Exception) {
                                    Log.e("ROOM_SQLITE", "Error registrando visita en SQLite desde MainActivity", e)
                                }
                            }
                        }
                        val intent = Intent(this@MainActivity, DetalleMascotaActivity::class.java).apply {
                            putExtra("petId", pet.id)
                            putExtra("id", pet.id)
                            putExtra("correoUsuarioActual", correoSesionActiva)
                            putExtra("name", pet.name)
                            putExtra("nombre", pet.name)
                            putExtra("species", pet.species)
                            putExtra("breed", pet.breed)
                            putExtra("age", pet.age)
                            putExtra("gender", pet.gender)
                            putExtra("location", pet.location)
                            putExtra("status", pet.status)
                            putExtra("description", pet.description)
                            putExtra("image", com.example.adoptme.components.resolverImagenPlaceholderPorEspecie(pet.species))
                            putExtra("imageUrl", com.example.adoptme.components.resolverUrlImagenMascota(pet.imageUrl))
                            putExtra("creadoPorCorreo", pet.creadoPorCorreo)
                            putExtra("esRemota", pet.esRemota)
                        }
                        launcherDetalle.launch(intent)
                    }

                    // 7. Handlers de administración sincronizados con ASP.NET Core y Neon
                    val manejarAprobar: (AdoptionRequest) -> Pair<Boolean, String> = { solicitud ->
                        if (solicitud.id > 0) {
                            if (procesandoSolicitudIds.contains(solicitud.id)) {
                                Pair(false, "Operación en curso, por favor espere.")
                            } else {
                                procesandoSolicitudIds.add(solicitud.id)
                                coroutineScope.launch {
                                    try {
                                        val reqDto = ActualizarEstadoSolicitudRequestDto(
                                            status = "Aprobada",
                                            observacion = "Solicitud aprobada por el administrador."
                                        )
                                        val respuesta = RetrofitClient.solicitudesApi.actualizarEstadoSolicitud(solicitud.id, reqDto)
                                        if (respuesta.isSuccessful && respuesta.body() != null) {
                                            val solicitudActualizada = respuesta.body()!!.toDomain()
                                            val indice = solicitudesAdopcion.indexOfFirst { it.id == solicitud.id }
                                            if (indice != -1) {
                                                solicitudesAdopcion[indice] = solicitudActualizada
                                            }
                                            // Actualizar también en caché local por congruencia
                                            almacenamientoApp.actualizarEstadoSolicitud(solicitudActualizada)

                                            // Refrescar lista administrativa completa desde Neon
                                            recargarSolicitudesTrigger++
                                            // Refrescar catálogo de mascotas (pasa a "En proceso")
                                            recargarCatalogoTrigger++

                                            Toast.makeText(applicationContext, "Solicitud aprobada en el servidor. Mascota en proceso.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val errorMsg = when (respuesta.code()) {
                                                400 -> "Solicitud no válida o la mascota no está disponible."
                                                401 -> "Sesión expirada o no autorizada."
                                                403 -> "Acceso denegado: se requieren permisos de Administrador."
                                                404 -> "La solicitud o mascota no fue encontrada en el servidor."
                                                409 -> "Conflicto: La mascota ya se encuentra en otro proceso de adopción."
                                                else -> "Error en el servidor al aprobar solicitud (${respuesta.code()})."
                                            }
                                            Toast.makeText(applicationContext, errorMsg, Toast.LENGTH_LONG).show()
                                        }
                                    } catch (e: Exception) {
                                        Toast.makeText(applicationContext, "Error de red al conectar con el servidor.", Toast.LENGTH_LONG).show()
                                    } finally {
                                        procesandoSolicitudIds.remove(solicitud.id)
                                    }
                                }
                                Pair(true, "Enviando aprobación al servidor...")
                            }
                        } else {
                            val mascotaAsociada = localizarMascotaParaAprobacion(
                                mascotas = mascotas,
                                petId = solicitud.petId,
                                nombreMascota = solicitud.petName
                            )
                            val (puedeAprobar, mensajeValidacion) = puedeAprobarSolicitud(mascotaAsociada)

                            if (!puedeAprobar || mascotaAsociada == null) {
                                Pair(false, mensajeValidacion)
                            } else {
                                val indice = solicitudesAdopcion.indexOf(solicitud)
                                val solicitudAprobada = solicitud.copy(status = "Aprobada")
                                if (indice != -1) {
                                    solicitudesAdopcion[indice] = solicitudAprobada
                                }
                                almacenamientoApp.actualizarEstadoSolicitud(solicitudAprobada)

                                val mascotaActualizada = mascotaAsociada.copy(status = "En proceso")
                                val indiceMascota = mascotas.indexOfFirst { it.id == mascotaActualizada.id }
                                if (indiceMascota != -1) {
                                    mascotas[indiceMascota] = mascotaActualizada
                                }

                                val indicePub = mascotasPublicadas.indexOfFirst { it.id == mascotaActualizada.id }
                                if (indicePub != -1) {
                                    mascotasPublicadas[indicePub] = mascotaActualizada
                                    almacenamientoMascotas.guardarMascotas(mascotasPublicadas)
                                }

                                if (mascotaSeleccionada?.id == mascotaActualizada.id) {
                                    mascotaSeleccionada = mascotaActualizada
                                }

                                val indiceFavorito = mascotasFavoritas.indexOfFirst { it.id == mascotaActualizada.id }
                                if (indiceFavorito != -1) {
                                    mascotasFavoritas[indiceFavorito] = mascotaActualizada
                                }

                                if (solicitud.email.isNotBlank()) {
                                    almacenamientoApp.agregarNotificacion(
                                        solicitud.email,
                                        NotificationItem(
                                            title = "Solicitud aprobada 🎉",
                                            message = "Tu solicitud para adoptar a ${solicitud.petName} fue aprobada."
                                        )
                                    )
                                }

                                val notifAdmin = NotificationItem(
                                    title = "Solicitud aprobada",
                                    message = "Aprobaste la adopción de ${solicitud.petName} para ${solicitud.applicantName.ifBlank { solicitud.email }}."
                                )
                                notificaciones.add(0, notifAdmin)
                                almacenamientoApp.guardarNotificaciones("admin@adoptme.com", notificaciones)

                                Pair(true, "Solicitud aprobada correctamente.")
                            }
                        }
                    }

                    val manejarPonerEnRevision: (AdoptionRequest) -> Unit = { solicitud ->
                        if (solicitud.id > 0) {
                            if (procesandoSolicitudIds.contains(solicitud.id)) {
                                Toast.makeText(applicationContext, "Operación en curso, por favor espere.", Toast.LENGTH_SHORT).show()
                            } else {
                                procesandoSolicitudIds.add(solicitud.id)
                                coroutineScope.launch {
                                    try {
                                        val reqDto = ActualizarEstadoSolicitudRequestDto(
                                            status = "En revisión",
                                            observacion = "Solicitud en evaluación por el administrador."
                                        )
                                        val respuesta = RetrofitClient.solicitudesApi.actualizarEstadoSolicitud(solicitud.id, reqDto)
                                        if (respuesta.isSuccessful && respuesta.body() != null) {
                                            val solicitudActualizada = respuesta.body()!!.toDomain()
                                            val indice = solicitudesAdopcion.indexOfFirst { it.id == solicitud.id }
                                            if (indice != -1) {
                                                solicitudesAdopcion[indice] = solicitudActualizada
                                            }
                                            almacenamientoApp.actualizarEstadoSolicitud(solicitudActualizada)
                                            recargarSolicitudesTrigger++
                                            Toast.makeText(applicationContext, "Solicitud puesta en revisión en el servidor.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val errorMsg = when (respuesta.code()) {
                                                400 -> "Solicitud no válida."
                                                401 -> "Sesión expirada o no autorizada."
                                                403 -> "Acceso denegado: se requieren permisos de Administrador."
                                                404 -> "La solicitud no fue encontrada en el servidor."
                                                409 -> "Conflicto con el estado actual en el servidor."
                                                else -> "Error en el servidor al poner en revisión (${respuesta.code()})."
                                            }
                                            Toast.makeText(applicationContext, errorMsg, Toast.LENGTH_LONG).show()
                                        }
                                    } catch (e: Exception) {
                                        Toast.makeText(applicationContext, "Error de red al conectar con el servidor.", Toast.LENGTH_LONG).show()
                                    } finally {
                                        procesandoSolicitudIds.remove(solicitud.id)
                                    }
                                }
                            }
                        } else {
                            val indice = solicitudesAdopcion.indexOf(solicitud)
                            val solicitudEnRevision = solicitud.copy(status = "En revisión")
                            if (indice != -1) {
                                solicitudesAdopcion[indice] = solicitudEnRevision
                            }
                            almacenamientoApp.actualizarEstadoSolicitud(solicitudEnRevision)

                            if (solicitud.email.isNotBlank()) {
                                almacenamientoApp.agregarNotificacion(
                                    solicitud.email,
                                    NotificationItem(
                                        title = "Solicitud en revisión 🔍",
                                        message = "Tu solicitud para adoptar a ${solicitud.petName} está siendo evaluada."
                                    )
                                )
                            }

                            val notifAdmin = NotificationItem(
                                title = "Solicitud en revisión",
                                message = "Pusiste en revisión la solicitud para ${solicitud.petName}."
                            )
                            notificaciones.add(0, notifAdmin)
                            almacenamientoApp.guardarNotificaciones("admin@adoptme.com", notificaciones)
                        }
                    }

                    val manejarCambiarEstadoMascotaRemoto: (Pet, String, (Boolean, String?) -> Unit) -> Unit = { mascota, nuevoEstado, onResultado ->
                        fun aplicarCambioEstadoLocal() {
                            val indice = mascotas.indexOfFirst { it.id == mascota.id && it.esRemota == mascota.esRemota }
                            if (indice != -1) {
                                val mascotaActualizada = mascotas[indice].copy(status = nuevoEstado)
                                mascotas[indice] = mascotaActualizada

                                val indicePub = mascotasPublicadas.indexOfFirst { it.id == mascota.id && it.esRemota == mascota.esRemota }
                                if (indicePub != -1) {
                                    mascotasPublicadas[indicePub] = mascotaActualizada
                                    almacenamientoMascotas.guardarMascotas(mascotasPublicadas)
                                }

                                val indiceFav = mascotasFavoritas.indexOfFirst { it.id == mascota.id && it.esRemota == mascota.esRemota }
                                if (indiceFav != -1) {
                                    mascotasFavoritas[indiceFav] = mascotaActualizada
                                }

                                if (mascotaSeleccionada?.id == mascota.id && mascotaSeleccionada?.esRemota == mascota.esRemota) {
                                    mascotaSeleccionada = mascotaActualizada
                                }
                            }
                        }

                        if (!mascota.esRemota || mascota.id <= 0) {
                            aplicarCambioEstadoLocal()
                            onResultado(true, "Estado de ${mascota.name} actualizado a '$nuevoEstado'.")
                        } else if (procesandoMascotaIds.contains(mascota.id)) {
                            onResultado(false, "Operación en curso, espera un momento.")
                        } else {
                            procesandoMascotaIds.add(mascota.id)
                            coroutineScope.launch {
                                try {
                                    val dto = mascota.toDto().copy(status = nuevoEstado)
                                    val respuesta = RetrofitClient.mascotasApi.actualizarMascota(mascota.id, dto)
                                    if (respuesta.isSuccessful) {
                                        aplicarCambioEstadoLocal()
                                        recargarCatalogoTrigger++
                                        onResultado(true, "Estado de ${mascota.name} actualizado a '$nuevoEstado'.")
                                    } else if (respuesta.code() == 401) {
                                        RetrofitClient.onSesionExpirada401?.invoke()
                                        onResultado(false, "Tu sesión venció. Inicia sesión nuevamente.")
                                    } else {
                                        val errorMsg = when (respuesta.code()) {
                                            403 -> "No tienes autorización para modificar esta mascota."
                                            404 -> {
                                                recargarCatalogoTrigger++
                                                "La mascota no fue encontrada en el servidor."
                                            }
                                            else -> "Error en el servidor al actualizar estado (${respuesta.code()})."
                                        }
                                        onResultado(false, errorMsg)
                                    }
                                } catch (e: Exception) {
                                    onResultado(false, "Error de conexión al actualizar estado.")
                                } finally {
                                    procesandoMascotaIds.remove(mascota.id)
                                }
                            }
                        }
                    }

                    val manejarCambiarEstadoMascota: (Pet, String) -> Unit = { mascota, nuevoEstado ->
                        manejarCambiarEstadoMascotaRemoto(mascota, nuevoEstado) { _, msg ->
                            if (!msg.isNullOrBlank()) {
                                Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }

                    val manejarEliminarMascotaAdminRemoto: (Pet, (Boolean, String?) -> Unit) -> Unit = { mascota, onResultado ->
                        fun aplicarEliminarMascotaLocal() {
                            mascotasPublicadas.removeAll { it.id == mascota.id && it.esRemota == mascota.esRemota }
                            mascotas.removeAll { it.id == mascota.id && it.esRemota == mascota.esRemota }
                            mascotasFavoritas.removeAll { it.id == mascota.id && it.esRemota == mascota.esRemota }
                            if (mascotaSeleccionada?.id == mascota.id && mascotaSeleccionada?.esRemota == mascota.esRemota) {
                                mascotaSeleccionada = null
                            }
                            almacenamientoMascotas.eliminarMascota(
                                mascota = mascota,
                                mascotasRestantes = mascotasPublicadas
                            )
                            almacenamientoApp.eliminarFavorito(correoSesionActiva.ifBlank { "admin@adoptme.com" }, mascota.id)
                        }

                        if (!mascota.esRemota || mascota.id <= 0) {
                            aplicarEliminarMascotaLocal()
                            onResultado(true, "La publicación de ${mascota.name} fue eliminada correctamente.")
                        } else if (procesandoMascotaIds.contains(mascota.id)) {
                            onResultado(false, "Operación en curso, espera un momento.")
                        } else {
                            procesandoMascotaIds.add(mascota.id)
                            coroutineScope.launch {
                                try {
                                    val respuesta = RetrofitClient.mascotasApi.eliminarMascota(mascota.id)
                                    if (respuesta.isSuccessful) {
                                        aplicarEliminarMascotaLocal()
                                        recargarCatalogoTrigger++
                                        onResultado(true, "La publicación de ${mascota.name} fue eliminada correctamente.")
                                    } else if (respuesta.code() == 401) {
                                        RetrofitClient.onSesionExpirada401?.invoke()
                                        onResultado(false, "Tu sesión venció. Inicia sesión nuevamente.")
                                    } else {
                                        val errorMsg = when (respuesta.code()) {
                                            403 -> "No tienes autorización para eliminar esta publicación."
                                            404 -> {
                                                recargarCatalogoTrigger++
                                                "La publicación ya no existe en el servidor."
                                            }
                                            409 -> "No puedes eliminar esta mascota porque posee solicitudes asociadas."
                                            else -> "No se pudo eliminar en el servidor (Código: ${respuesta.code()})."
                                        }
                                        onResultado(false, errorMsg)
                                    }
                                } catch (e: Exception) {
                                    onResultado(false, "Error de conexión al eliminar publicación.")
                                } finally {
                                    procesandoMascotaIds.remove(mascota.id)
                                }
                            }
                        }
                    }

                    val manejarEliminarMascotaAdmin: (Pet) -> Unit = { mascota ->
                        manejarEliminarMascotaAdminRemoto(mascota) { _, msg ->
                            if (!msg.isNullOrBlank()) {
                                Toast.makeText(applicationContext, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                    }

                    val manejarEditarMascotaCentro: (Pet, (Boolean, String?) -> Unit) -> Unit = { mascotaEditada, onResultado ->
                        if (mascotaEditada.id <= 0 || !mascotaEditada.esRemota) {
                            onResultado(false, "La publicación no está sincronizada con el servidor.")
                        } else if (procesandoMascotaIds.contains(mascotaEditada.id)) {
                            onResultado(false, "Operación en curso, espera un momento.")
                        } else {
                            procesandoMascotaIds.add(mascotaEditada.id)
                            coroutineScope.launch {
                                try {
                                    val dto = mascotaEditada.toDto()
                                    val respuesta = RetrofitClient.mascotasApi.actualizarMascota(mascotaEditada.id, dto)
                                    if (respuesta.isSuccessful) {
                                        val finalPet = respuesta.body()?.toPet() ?: mascotaEditada
                                        mascotaSeleccionada = com.example.adoptme.repository.sincronizarMascotaEnColecciones(
                                            mascotaActualizada = finalPet,
                                            mascotas = mascotas,
                                            mascotasPublicadas = mascotasPublicadas,
                                            mascotasFavoritas = mascotasFavoritas,
                                            mascotaSeleccionadaActual = mascotaSeleccionada
                                        )
                                        almacenamientoMascotas.guardarMascotas(mascotasPublicadas)
                                        recargarCatalogoTrigger++
                                        Toast.makeText(applicationContext, "Publicación actualizada correctamente.", Toast.LENGTH_SHORT).show()
                                        onResultado(true, null)
                                    } else {
                                        val msg = resolverMensajeErrorEdicionMascota(respuesta.code())
                                        onResultado(false, msg)
                                    }
                                } catch (e: Exception) {
                                    onResultado(false, "No se pudo conectar con el servidor. Revisa tu conexión e inténtalo nuevamente.")
                                } finally {
                                    procesandoMascotaIds.remove(mascotaEditada.id)
                                }
                            }
                        }
                    }

                    val manejarEliminarMascotaCentro: (Pet, (Boolean, String?) -> Unit) -> Unit = { mascota, onResultado ->
                        if (mascota.id <= 0 || !mascota.esRemota) {
                            onResultado(false, "La publicación no está sincronizada con el servidor.")
                        } else if (procesandoMascotaIds.contains(mascota.id)) {
                            onResultado(false, "Operación en curso, espera un momento.")
                        } else {
                            procesandoMascotaIds.add(mascota.id)
                            coroutineScope.launch {
                                try {
                                    val respuesta = RetrofitClient.mascotasApi.eliminarMascota(mascota.id)
                                    if (respuesta.isSuccessful) {
                                        mascotasPublicadas.removeAll { it.id == mascota.id && it.esRemota }
                                        mascotas.removeAll { it.id == mascota.id && it.esRemota }
                                        mascotasFavoritas.removeAll { it.id == mascota.id && it.esRemota }
                                        if (mascotaSeleccionada?.id == mascota.id && mascotaSeleccionada?.esRemota == true) {
                                            mascotaSeleccionada = null
                                        }
                                        almacenamientoMascotas.eliminarMascota(
                                            mascota = mascota,
                                            mascotasRestantes = mascotasPublicadas
                                        )
                                        recargarCatalogoTrigger++
                                        Toast.makeText(applicationContext, "Publicación eliminada correctamente.", Toast.LENGTH_SHORT).show()
                                        onResultado(true, null)
                                    } else {
                                        val msg = resolverMensajeErrorEliminacionMascota(respuesta.code())
                                        onResultado(false, msg)
                                    }
                                } catch (e: Exception) {
                                    onResultado(false, "Error de conexión al eliminar la publicación. Inténtalo nuevamente.")
                                } finally {
                                    procesandoMascotaIds.remove(mascota.id)
                                }
                            }
                        }
                    }

                    val manejarRechazar: (AdoptionRequest, String) -> Unit = { solicitud, motivo ->
                        if (solicitud.id > 0) {
                            if (procesandoSolicitudIds.contains(solicitud.id)) {
                                Toast.makeText(applicationContext, "Operación en curso, por favor espere.", Toast.LENGTH_SHORT).show()
                            } else {
                                procesandoSolicitudIds.add(solicitud.id)
                                coroutineScope.launch {
                                    try {
                                        val reqDto = ActualizarEstadoSolicitudRequestDto(
                                            status = "Rechazada",
                                            observacion = motivo
                                        )
                                        val respuesta = RetrofitClient.solicitudesApi.actualizarEstadoSolicitud(solicitud.id, reqDto)
                                        if (respuesta.isSuccessful && respuesta.body() != null) {
                                            val solicitudActualizada = respuesta.body()!!.toDomain()
                                            val indice = solicitudesAdopcion.indexOfFirst { it.id == solicitud.id }
                                            if (indice != -1) {
                                                solicitudesAdopcion[indice] = solicitudActualizada
                                            }
                                            almacenamientoApp.actualizarEstadoSolicitud(solicitudActualizada)
                                            recargarSolicitudesTrigger++
                                            Toast.makeText(applicationContext, "Solicitud rechazada en el servidor.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val errorMsg = when (respuesta.code()) {
                                                400 -> "El motivo de rechazo debe contener al menos 5 caracteres."
                                                401 -> "Sesión expirada o no autorizada."
                                                403 -> "Acceso denegado: se requieren permisos de Administrador."
                                                404 -> "La solicitud no fue encontrada en el servidor."
                                                409 -> "La solicitud ya está en estado terminal y no puede modificarse."
                                                else -> "Error en el servidor al rechazar (${respuesta.code()})."
                                            }
                                            Toast.makeText(applicationContext, errorMsg, Toast.LENGTH_LONG).show()
                                        }
                                    } catch (e: Exception) {
                                        Toast.makeText(applicationContext, "Error de red al conectar con el servidor.", Toast.LENGTH_LONG).show()
                                    } finally {
                                        procesandoSolicitudIds.remove(solicitud.id)
                                    }
                                }
                            }
                        } else {
                            val indice = solicitudesAdopcion.indexOf(solicitud)
                            val solicitudRechazada = solicitud.copy(status = "Rechazada", observacion = motivo)
                            if (indice != -1) {
                                solicitudesAdopcion[indice] = solicitudRechazada
                            }
                            almacenamientoApp.actualizarEstadoSolicitud(solicitudRechazada)

                            if (solicitud.email.isNotBlank()) {
                                almacenamientoApp.agregarNotificacion(
                                    solicitud.email,
                                    NotificationItem(
                                        title = "Solicitud rechazada",
                                        message = "Tu solicitud para adoptar a ${solicitud.petName} fue rechazada. Motivo: $motivo"
                                    )
                                )
                            }

                            val notifAdmin = NotificationItem(
                                title = "Solicitud rechazada",
                                message = "Rechazaste la solicitud para adoptar a ${solicitud.petName}. Motivo: $motivo"
                            )
                            notificaciones.add(0, notifAdmin)
                            almacenamientoApp.guardarNotificaciones("admin@adoptme.com", notificaciones)
                        }
                    }

                    // 8. Handler de envío de mensajes de chat
                    val manejarEnviarMensaje: (String) -> Unit = { textoLimpio ->
                        val fechaActual = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())
                        val esCentro = rolUsuario == "Centro"
                        val correoEmisor = if (esCentro) correoCentroSeleccionado else correoSesionActiva
                        val correoReceptor = if (esCentro) correoAdoptanteSeleccionado else correoCentroSeleccionado
                        val correoAdoptante = if (esCentro) correoAdoptanteSeleccionado else correoSesionActiva

                        val nuevoMensaje = MensajeChat(
                            id = System.currentTimeMillis(),
                            idCentro = idCentroSeleccionado,
                            remitente = correoEmisor,
                            receptor = correoReceptor,
                            texto = textoLimpio,
                            nombreCentro = nombreCentroSeleccionado,
                            fecha = fechaActual,
                            esDelCentro = esCentro
                        )

                        mensajesChatActuales.add(nuevoMensaje)
                        almacenamientoApp.guardarMensajesChat(
                            correoAdoptante = correoAdoptante,
                            idCentro = idCentroSeleccionado,
                            mensajes = mensajesChatActuales
                        )
                        almacenamientoApp.registrarConversacionCentro(
                            correoCentro = correoCentroSeleccionado,
                            idCentro = idCentroSeleccionado,
                            correoAdoptante = correoAdoptante,
                            nombreCentro = nombreCentroSeleccionado,
                            ultimoTexto = textoLimpio,
                            fecha = fechaActual
                        )
                        almacenamientoApp.registrarConversacionAdoptante(
                            correoAdoptante = correoAdoptante,
                            idCentro = idCentroSeleccionado,
                            nombreCentro = nombreCentroSeleccionado,
                            correoCentro = correoCentroSeleccionado,
                            ultimoTexto = textoLimpio,
                            fecha = fechaActual
                        )

                        // Respuesta simulada automática del centro: solo si emisor es adoptante y no existe aún respuesta del centro
                        if (!esCentro && mensajesChatActuales.none { it.esDelCentro }) {
                            val respuestaCentro = MensajeChat(
                                id = System.currentTimeMillis() + 1,
                                idCentro = idCentroSeleccionado,
                                remitente = correoCentroSeleccionado,
                                receptor = correoAdoptante,
                                texto = "[Respuesta automática de demostración] Gracias por escribirnos. Esta mensajería es local en tu dispositivo.",
                                nombreCentro = nombreCentroSeleccionado,
                                fecha = fechaActual,
                                esDelCentro = true
                            )
                            mensajesChatActuales.add(respuestaCentro)
                            almacenamientoApp.guardarMensajesChat(
                                correoAdoptante = correoAdoptante,
                                idCentro = idCentroSeleccionado,
                                mensajes = mensajesChatActuales
                            )
                            almacenamientoApp.registrarConversacionCentro(
                                correoCentro = correoCentroSeleccionado,
                                idCentro = idCentroSeleccionado,
                                correoAdoptante = correoAdoptante,
                                nombreCentro = nombreCentroSeleccionado,
                                ultimoTexto = respuestaCentro.texto,
                                fecha = fechaActual
                            )
                            almacenamientoApp.registrarConversacionAdoptante(
                                correoAdoptante = correoAdoptante,
                                idCentro = idCentroSeleccionado,
                                nombreCentro = nombreCentroSeleccionado,
                                correoCentro = correoCentroSeleccionado,
                                ultimoTexto = respuestaCentro.texto,
                                fecha = fechaActual
                            )
                        }
                    }

                    // 9. Cierre de sesión centralizado (manual, inactividad o HTTP 401)
                    val ejecutarCierreSesionCentral: (MotivoCierreSesion) -> Unit = { motivo ->
                        if (gestorInactividad.registrarCierreSesion(motivo)) {
                            avisoExpiracionSesion = gestorInactividad.consumirAvisoCierre()

                            mascotasFavoritas.clear()
                            mascotasVisitadas.clear()
                            notificaciones.clear()
                            solicitudesAdopcion.clear()
                            mensajesChatActuales.clear()
                            tokenSesion = null
                            correoSesionActiva = ""
                            rolUsuario = null
                            idCentroActivo = null
                            estadoCentroActivo = null
                            centroActivoFlag = false
                            centroDemostrativoFlag = false
                            mostrarPublicarMascotaCentro = false
                            mostrarMisPublicacionesCentro = false
                            mostrarSolicitudesCentro = false
                            errorSolicitudesCentro = null
                            procesandoSolicitudCentroId = null
                            mensajeEventoSolicitudesCentro = null
                            usuarioActualSesion = null
                            mascotaSeleccionada = null
                            mostrarPantallaAdopcion = false
                            idCentroSeleccionado = 0
                            nombreCentroSeleccionado = ""
                            correoCentroSeleccionado = ""
                            correoAdoptanteSeleccionado = ""
                            chatAbiertoCentro = false

                            temaSeleccionado = Preferencias.TEMA_SISTEMA
                            colorSeleccionado = Preferencias.COLOR_VERDE
                            tamanoTextoSeleccionado = Preferencias.TEXTO_NORMAL
                            mascotaPreferida = Preferencias.MASCOTA_TODAS
                            ubicacionPreferida = Preferencias.UBICACION_TODAS
                            ordenPredeterminado = Preferencias.ORDEN_RECIENTES
                            soloDisponibles = false
                            notificarNuevasMascotas = true
                            notificarAdopciones = true
                            notificarMensajes = true

                            gestorInactividad.finalizarCicloCierre()
                        }
                    }

                    val manejarCerrarSesion: () -> Unit = {
                        ejecutarCierreSesionCentral(MotivoCierreSesion.MANUAL)
                    }

                    // Conectar interceptor HTTP 401 global hacia el cierre centralizado
                    DisposableEffect(Unit) {
                        RetrofitClient.onSesionExpirada401 = {
                            runOnUiThread {
                                ejecutarCierreSesionCentral(MotivoCierreSesion.TOKEN_VENCIDO)
                            }
                        }
                        onDispose {
                            RetrofitClient.onSesionExpirada401 = null
                        }
                    }

                    // Verificar inactividad al regresar de segundo plano o desbloquear el teléfono
                    val lifecycleOwner = LocalLifecycleOwner.current
                    DisposableEffect(lifecycleOwner, rolUsuario) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_RESUME && rolUsuario != null) {
                                if (gestorInactividad.verificarExpiracionActual()) {
                                    ejecutarCierreSesionCentral(MotivoCierreSesion.INACTIVIDAD)
                                }
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                        }
                    }

                    // Temporizador único mientras exista sesión activa (Adoptante, Centro o Admin)
                    LaunchedEffect(rolUsuario) {
                        while (rolUsuario != null) {
                            if (gestorInactividad.verificarExpiracionActual()) {
                                ejecutarCierreSesionCentral(MotivoCierreSesion.INACTIVIDAD)
                                break
                            }
                            val esperaMs = gestorInactividad.tiempoRestanteMs().coerceAtLeast(1000L)
                            delay(esperaMs)
                        }
                    }

                    // 10. Navegación principal por roles
                    when (rolUsuario) {
                        null -> {
                            if (mostrarRegistro) {
                                PantallaRegistro(
                                    registrarUsuario = { nuevoUsuario ->
                                        usuariosRegistrados.add(nuevoUsuario)
                                        mensajeExitoRegistro = "¡Cuenta creada con éxito! Ya puedes iniciar sesión."
                                        correoRegistrado = nuevoUsuario.correo
                                        mostrarRegistro = false
                                    },
                                    volverAlLogin = {
                                        mostrarRegistro = false
                                    },
                                    usuariosExistentes = usuariosRegistrados
                                )
                            } else {
                                PantallaInicioSesion(
                                    iniciarSesion = { rol, correoLogueado, token, nombreLogueado, telefonoLogueado, centroId, estadoCentro, centroActivo, esDemostrativo ->
                                        tokenSesion = token
                                        preferencias.guardarSesionActiva(
                                            token = token,
                                            correo = correoLogueado,
                                            rol = rol,
                                            centroId = centroId,
                                            estadoCentro = estadoCentro,
                                            centroActivo = centroActivo,
                                            esDemostrativo = esDemostrativo
                                        )
                                        gestorInactividad.inicializarAlIniciarSesion()
                                        avisoExpiracionSesion = null
                                        idCentroActivo = centroId
                                        estadoCentroActivo = estadoCentro
                                        centroActivoFlag = centroActivo
                                        centroDemostrativoFlag = esDemostrativo
                                        if (centroId != null && centroId > 0) {
                                            idCentroSeleccionado = centroId
                                        }

                                        mascotasFavoritas.clear()
                                        notificaciones.clear()
                                        solicitudesAdopcion.clear()

                                        val correoNorm = normalizarCorreoUsuario(correoLogueado)
                                        correoSesionActiva = correoNorm
                                        rolUsuario = rol
                                        val usuarioAutenticado = UsuarioRegistrado(
                                            nombre = nombreLogueado,
                                            correo = correoNorm,
                                            contrasena = "",
                                            telefono = telefonoLogueado,
                                            rol = rol
                                        )
                                        usuarioActualSesion = usuarioAutenticado
                                        almacenamientoApp.guardarPerfilCache(
                                            correo = correoNorm,
                                            nombre = nombreLogueado,
                                            telefono = telefonoLogueado,
                                            rol = rol
                                        )

                                        // Cargar preferencias del usuario (apariencia y notificaciones en SharedPreferences; catálogo en DataStore)
                                        temaSeleccionado = preferencias.obtenerTema(correoNorm)
                                        colorSeleccionado = preferencias.obtenerColorPrincipal(correoNorm)
                                        tamanoTextoSeleccionado = preferencias.obtenerTamanoTexto(correoNorm)
                                        notificarNuevasMascotas = preferencias.obtenerNotificacionesNuevasMascotas(correoNorm)
                                        notificarAdopciones = preferencias.obtenerNotificacionesAdopciones(correoNorm)
                                        notificarMensajes = preferencias.obtenerNotificacionesMensajes(correoNorm)

                                        // Cargar datos aislados (favoritos con identificadores unívocos para mascotas remotas)
                                        val clavesFavoritas = almacenamientoApp.cargarFavoritosClaves(correoNorm)
                                        mascotasFavoritas.clear()
                                        mascotasFavoritas.addAll(
                                            mascotas.filter { pet ->
                                                pet.esRemota && clavesFavoritas.contains(pet.claveCompose)
                                            }
                                        )
                                        almacenamientoApp.limpiarNotificacionesPrueba(correoNorm)
                                        notificaciones.clear()
                                        notificaciones.addAll(almacenamientoApp.cargarNotificaciones(correoNorm))

                                        // Sincronización autoritativa remota: la lista visible se alimenta exclusivamente de Neon
                                        solicitudesAdopcion.clear()
                                        recargarSolicitudesTrigger++
                                    },
                                    irARegistro = {
                                        mostrarRegistro = true
                                        mensajeExitoRegistro = null
                                    },
                                    usuariosRegistrados = usuariosRegistrados,
                                    mensajeExitoInicial = mensajeExitoRegistro,
                                    mensajeAvisoInicial = avisoExpiracionSesion,
                                    correoInicial = correoRegistrado
                                )
                            }
                        }

                        "Admin", "Administrador" -> {
                            PantallaAdministrador(
                                solicitudes = solicitudesAdopcion,
                                aprobar = manejarAprobar,
                                rechazar = manejarRechazar,
                                cerrarSesion = manejarCerrarSesion,
                                mascotas = mascotas,
                                publicaciones = mascotasPublicadas,
                                ponerEnRevision = manejarPonerEnRevision,
                                cambiarEstado = manejarCambiarEstadoMascota,
                                eliminarMascota = manejarEliminarMascotaAdmin,
                                cambiarEstadoRemoto = manejarCambiarEstadoMascotaRemoto,
                                eliminarMascotaRemota = manejarEliminarMascotaAdminRemoto,
                                procesandoMascotaIds = procesandoMascotaIds.toSet(),
                                onActualizarSolicitudes = { recargarSolicitudesSuspend(true) },
                                onActualizarCatalogo = { recargarCatalogoSuspend(true) }
                            )
                        }

                        "Centro" -> {

                            LaunchedEffect(tokenSesion) {
                                if (!tokenSesion.isNullOrBlank()) {
                                    try {
                                        val resp = RetrofitClient.centrosApi.obtenerMiCentro()
                                        if (resp.isSuccessful && resp.body() != null) {
                                            val dto = resp.body()!!
                                            estadoCentroActivo = dto.estado
                                            centroActivoFlag = dto.activo
                                            idCentroActivo = dto.id
                                            preferencias.actualizarEstadoCentro(dto.estado, dto.activo)
                                            preferencias.actualizarCentroId(dto.id)
                                        } else if (resp.code() == 401) {
                                            manejarCerrarSesion()
                                        }
                                    } catch (e: Exception) {
                                        Log.w("CENTRO_SESSION", "No se pudo sincronizar estado del centro", e)
                                    }
                                }
                            }

                            if (mostrarPublicarMascotaCentro) {
                                PantallaPublicarMascota(
                                    correoActual = correoSesionActiva,
                                    publicar = { nuevaMascota ->
                                        mascotasPublicadas.add(0, nuevaMascota)
                                        mascotas.add(0, nuevaMascota)
                                        almacenamientoMascotas.guardarMascotas(mascotasPublicadas)
                                        recargarCatalogoTrigger++
                                        mostrarPublicarMascotaCentro = false
                        mostrarMisPublicacionesCentro = false
                        mostrarSolicitudesCentro = false
                        errorSolicitudesCentro = null
                        procesandoSolicitudCentroId = null
                        mensajeEventoSolicitudesCentro = null
                                    },
                                    volver = {
                                        mostrarPublicarMascotaCentro = false
                        mostrarMisPublicacionesCentro = false
                        mostrarSolicitudesCentro = false
                        errorSolicitudesCentro = null
                        procesandoSolicitudCentroId = null
                        mensajeEventoSolicitudesCentro = null
                                        estadoCentroActivo = preferencias.obtenerEstadoCentroSesionActiva()
                                        centroActivoFlag = preferencias.esCentroActivoSesionActiva()
                                    }
                                )
                            } else if (mostrarMisPublicacionesCentro) {
                                val idCentroReal = idCentroActivo ?: idCentroSeleccionado
                                val esSuspendido = !centroActivoFlag || estadoCentroActivo.equals("Suspendido", ignoreCase = true)
                                val mascotasDelCentro = mascotas.filter {
                                    it.centroId != null && it.centroId == idCentroReal
                                }
                                MisPublicacionesScreen(
                                    publicaciones = mascotasDelCentro,
                                    volver = { mostrarMisPublicacionesCentro = false },
                                    eliminar = manejarEliminarMascotaAdmin,
                                    editarRemoto = manejarEditarMascotaCentro,
                                    eliminarRemoto = manejarEliminarMascotaCentro,
                                    correoActual = correoSesionActiva,
                                    esModoSoloLectura = esSuspendido,
                                    onActualizar = { recargarCatalogoSuspend(true) }
                                )
                            } else if (mostrarSolicitudesCentro) {
                                val idCentroReal = idCentroActivo ?: idCentroSeleccionado
                                val mascotasDelCentro = mascotas.filter {
                                    it.centroId != null && it.centroId == idCentroReal
                                }
                                SolicitudesCentroScreen(
                                    solicitudes = solicitudesAdopcion,
                                    mascotasCentro = mascotasDelCentro,
                                    cargando = cargandoSolicitudesCentro,
                                    errorCarga = errorSolicitudesCentro,
                                    procesandoSolicitudId = procesandoSolicitudCentroId,
                                    mensajeEvento = mensajeEventoSolicitudesCentro,
                                    onConsumirMensajeEvento = { mensajeEventoSolicitudesCentro = null },
                                    onRecargar = { recargarSolicitudesTrigger++ },
                                    onActualizar = { recargarSolicitudesSuspend(true) },
                                    onAprobar = { solicitud ->
                                        if (procesandoSolicitudCentroId == null) {
                                            procesandoSolicitudCentroId = solicitud.id
                                            coroutineScope.launch {
                                                try {
                                                    val resp = RetrofitClient.solicitudesApi.actualizarEstadoSolicitudCentro(
                                                        solicitud.id,
                                                        construirDtoAprobacionCentro()
                                                    )
                                                    if (resp.isSuccessful && resp.body() != null) {
                                                        val actualizada = resp.body()!!.toDomain()
                                                        val idx = solicitudesAdopcion.indexOfFirst { it.id == solicitud.id }
                                                        if (idx != -1) solicitudesAdopcion[idx] = actualizada
                                                        recargarSolicitudesTrigger++
                                                        recargarCatalogoTrigger++
                                                        mensajeEventoSolicitudesCentro = "Solicitud aprobada. La mascota pasó a \"En proceso\"."
                                                    } else if (resp.code() == 401) {
                                                        manejarCerrarSesion()
                                                    } else {
                                                        mensajeEventoSolicitudesCentro = resolverMensajeErrorSolicitudCentro(resp.code())
                                                        if (resp.code() == 409) {
                                                            recargarSolicitudesTrigger++
                                                        }
                                                    }
                                                } catch (e: Exception) {
                                                    mensajeEventoSolicitudesCentro = "Error de red al aprobar la solicitud. Intenta nuevamente."
                                                } finally {
                                                    procesandoSolicitudCentroId = null
                                                }
                                            }
                                        }
                                    },
                                    onRechazar = { solicitud, motivo ->
                                        if (procesandoSolicitudCentroId == null) {
                                            procesandoSolicitudCentroId = solicitud.id
                                            coroutineScope.launch {
                                                try {
                                                    val resp = RetrofitClient.solicitudesApi.actualizarEstadoSolicitudCentro(
                                                        solicitud.id,
                                                        construirDtoRechazoCentro(motivo)
                                                    )
                                                    if (resp.isSuccessful && resp.body() != null) {
                                                        val actualizada = resp.body()!!.toDomain()
                                                        val idx = solicitudesAdopcion.indexOfFirst { it.id == solicitud.id }
                                                        if (idx != -1) solicitudesAdopcion[idx] = actualizada
                                                        recargarSolicitudesTrigger++
                                                        mensajeEventoSolicitudesCentro = "Solicitud rechazada y motivo registrado."
                                                    } else if (resp.code() == 401) {
                                                        manejarCerrarSesion()
                                                    } else {
                                                        mensajeEventoSolicitudesCentro = resolverMensajeErrorSolicitudCentro(resp.code())
                                                        if (resp.code() == 409) {
                                                            recargarSolicitudesTrigger++
                                                        }
                                                    }
                                                } catch (e: Exception) {
                                                    mensajeEventoSolicitudesCentro = "Error de red al rechazar la solicitud. Intenta nuevamente."
                                                } finally {
                                                    procesandoSolicitudCentroId = null
                                                }
                                            }
                                        }
                                    },
                                    volver = { mostrarSolicitudesCentro = false }
                                )
                            } else if (chatAbiertoCentro) {
                                PantallaChat(
                                    idCentro = idCentroSeleccionado,
                                    nombreCentro = nombreCentroSeleccionado,
                                    correoCentro = correoCentroSeleccionado,
                                    correoUsuarioActual = correoSesionActiva,
                                    rolUsuario = "Centro",
                                    correoAdoptante = correoAdoptanteSeleccionado,
                                    mensajes = mensajesChatActuales,
                                    enviarMensaje = manejarEnviarMensaje,
                                    volver = {
                                        chatAbiertoCentro = false
                                    }
                                )
                            } else if (estadoCentroActivo.equals("Aprobado", ignoreCase = true) && centroActivoFlag) {
                                val conversacionesCentro = almacenamientoApp.cargarConversacionesCentro(correoSesionActiva)
                                PantallaCentro(
                                    conversaciones = conversacionesCentro,
                                    idCentroActualInicial = idCentroActivo ?: idCentroSeleccionado,
                                    abrirConversacion = { idCentro, correoAdoptante, nombreCentro ->
                                        idCentroSeleccionado = idCentro
                                        correoAdoptanteSeleccionado = correoAdoptante
                                        nombreCentroSeleccionado = nombreCentro
                                        correoCentroSeleccionado = correoSesionActiva
                                        // Marcar como leídos los mensajes recibidos del adoptante
                                        almacenamientoApp.marcarMensajesComoLeidos(correoAdoptante, idCentro, "Centro")
                                        mensajesChatActuales.clear()
                                        mensajesChatActuales.addAll(
                                            almacenamientoApp.cargarMensajesChat(correoAdoptante, idCentro)
                                        )
                                        chatAbiertoCentro = true
                                    },
                                    cerrarSesion = manejarCerrarSesion,
                                    onPublicarMascota = {
                                        mostrarPublicarMascotaCentro = true
                                    },
                                    onVerPublicaciones = {
                                        mostrarMisPublicacionesCentro = true
                                    },
                                    onVerSolicitudes = {
                                        mostrarSolicitudesCentro = true
                                    },
                                    cantidadSolicitudesPendientes = contarSolicitudesActivasCentro(solicitudesAdopcion),
                                    onVerEstadoPendiente = {
                                        estadoCentroActivo = "Pendiente"
                                    },
                                    mascotasTotales = mascotas,
                                    onActualizarDatos = {
                                        val okCentro = miCentroViewModel.refrescarMiCentroSuspend(silencioso = true)
                                        val okCat = recargarCatalogoSuspend(true)
                                        val okSol = recargarSolicitudesSuspend(true)
                                        okCentro && okCat && okSol
                                    },
                                    viewModel = miCentroViewModel
                                )
                            } else {
                                PantallaEstadoCentro(
                                    viewModel = miCentroViewModel,
                                    onNavegarAPanelCentro = {
                                        estadoCentroActivo = "Aprobado"
                                        centroActivoFlag = true
                                        preferencias.actualizarEstadoCentro("Aprobado", true)
                                    },
                                    onCerrarSesion = manejarCerrarSesion
                                )
                            }
                        }

                        else -> {
                            val correoUsuarioActivo = normalizarCorreoUsuario(
                                correoSesionActiva.ifBlank {
                                    usuarioActualSesion?.correo ?: ""
                                }
                            )

                            PantallaPrincipalAdoptante(
                                correoUsuarioActivo = correoUsuarioActivo,
                                usuarioActualSesion = usuarioActualSesion,
                                usuariosRegistrados = usuariosRegistrados,
                                actualizarUsuarioSesion = {
                                    usuarioActualSesion = it
                                    almacenamientoApp.guardarPerfilCache(
                                        correo = it.correo,
                                        nombre = it.nombre,
                                        telefono = it.telefono,
                                        rol = it.rol
                                    )
                                },
                                mascotas = mascotas,
                                mascotasPublicadas = mascotasPublicadas,
                                mascotasFavoritas = mascotasFavoritas,
                                notificaciones = notificaciones,
                                solicitudesAdopcion = solicitudesAdopcion,
                                mensajesChatActuales = mensajesChatActuales,
                                almacenamientoApp = almacenamientoApp,
                                almacenamientoMascotas = almacenamientoMascotas,
                                preferencias = preferencias,
                                temaSeleccionado = temaSeleccionado,
                                cambiarTema = { temaSeleccionado = it },
                                colorSeleccionado = colorSeleccionado,
                                cambiarColor = { colorSeleccionado = it },
                                tamanoTextoSeleccionado = tamanoTextoSeleccionado,
                                cambiarTamanoTexto = { tamanoTextoSeleccionado = it },
                                mascotaPreferida = mascotaPreferida,
                                cambiarMascotaPreferida = { mascotaPreferida = it },
                                ubicacionPreferida = ubicacionPreferida,
                                cambiarUbicacionPreferida = { ubicacionPreferida = it },
                                ordenPredeterminado = ordenPredeterminado,
                                cambiarOrdenPredeterminado = { ordenPredeterminado = it },
                                soloDisponibles = soloDisponibles,
                                cambiarSoloDisponibles = { soloDisponibles = it },
                                notificarNuevasMascotas = notificarNuevasMascotas,
                                cambiarNotificarNuevasMascotas = { notificarNuevasMascotas = it },
                                notificarAdopciones = notificarAdopciones,
                                cambiarNotificarAdopciones = { notificarAdopciones = it },
                                notificarMensajes = notificarMensajes,
                                cambiarNotificarMensajes = { notificarMensajes = it },
                                restablecerPreferencias = {
                                    temaSeleccionado = Preferencias.TEMA_SISTEMA
                                    tamanoTextoSeleccionado = Preferencias.TEXTO_NORMAL
                                    colorSeleccionado = Preferencias.COLOR_VERDE
                                    mascotaPreferida = Preferencias.MASCOTA_TODAS
                                    ubicacionPreferida = Preferencias.UBICACION_TODAS
                                    ordenPredeterminado = Preferencias.ORDEN_RECIENTES
                                    soloDisponibles = false
                                    notificarNuevasMascotas = true
                                    notificarAdopciones = true
                                    notificarMensajes = true
                                },
                                idCentroSeleccionado = idCentroSeleccionado,
                                cambiarIdCentro = { idCentroSeleccionado = it },
                                nombreCentroSeleccionado = nombreCentroSeleccionado,
                                cambiarNombreCentro = { nombreCentroSeleccionado = it },
                                correoCentroSeleccionado = correoCentroSeleccionado,
                                cambiarCorreoCentro = { correoCentroSeleccionado = it },
                                correoAdoptanteSeleccionado = correoAdoptanteSeleccionado,
                                cambiarCorreoAdoptante = { correoAdoptanteSeleccionado = it },
                                enviarMensajeChat = manejarEnviarMensaje,
                                mascotaSeleccionada = mascotaSeleccionada,
                                cambiarMascotaSeleccionada = { mascotaSeleccionada = it },
                                mostrarPantallaAdopcion = mostrarPantallaAdopcion,
                                cambiarMostrarPantallaAdopcion = { mostrarPantallaAdopcion = it },
                                abrirDetalleActivity = abrirDetalleActivity,
                                cerrarSesion = manejarCerrarSesion,
                                cargandoCatalogo = cargandoCatalogo,
                                errorCatalogo = errorCatalogo,
                                reintentarCargaCatalogo = { recargarCatalogoTrigger++ },
                                onActualizarCatalogo = { recargarCatalogoSuspend(true) },
                                onActualizarSolicitudes = { recargarSolicitudesSuspend(true) },
                                mascotasVisitadas = mascotasVisitadas,
                                catalogoDataStore = catalogoDataStore
                            )
                        }
                    }
                }
                }
            }
        }
    }
}