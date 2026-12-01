package com.example.adoptme.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.adoptme.R
import com.example.adoptme.components.ContenedorActualizacionDeslizante
import com.example.adoptme.components.DialogoExplicacionUbicacion
import com.example.adoptme.components.DialogoTestCompatibilidad
import com.example.adoptme.components.ImagenMascotaRemota
import com.example.adoptme.components.TarjetaMascota
import com.example.adoptme.entity.MascotaVisitadaEntity
import com.example.adoptme.location.LocationHelper
import com.example.adoptme.mapper.toPet
import com.example.adoptme.model.Pet
import com.example.adoptme.ui.theme.adoptMeOutlinedTextFieldColors
import com.example.adoptme.ui.theme.resolverPaletaEstadoVacio
import com.example.adoptme.utils.HaversineUtil
import android.Manifest
import android.location.Location
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import java.text.Normalizer

fun normalizarTexto(texto: String): String {
    val textoLimpio = texto.trim().lowercase()
    if (textoLimpio.isEmpty()) return ""
    val protegido = textoLimpio.replace("ñ", "___enie___")
    val descompuesto = Normalizer.normalize(protegido, Normalizer.Form.NFD)
    val sinAcentos = descompuesto.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    return sinAcentos.replace("___enie___", "ñ")
}

fun esFiltroLibre(valorFiltro: String): Boolean {
    val normalizado = normalizarTexto(valorFiltro)
    return normalizado.isEmpty() ||
            normalizado == "todos" ||
            normalizado == "todas" ||
            normalizado == "todas las mascotas" ||
            normalizado == "cualquier sexo" ||
            normalizado == "macho o hembra" ||
            normalizado == "todas las zonas" ||
            normalizado == "todas las ubicaciones / ciudades" ||
            normalizado == "cualquier estado"
}

fun esFiltroComodin(valorFiltro: String): Boolean = esFiltroLibre(valorFiltro)

fun coincideBusqueda(mascota: Pet, consulta: String): Boolean {
    val consultaNormalizada = normalizarTexto(consulta)
    if (consultaNormalizada.isEmpty()) return true
    return normalizarTexto(mascota.name).contains(consultaNormalizada) ||
            normalizarTexto(mascota.species).contains(consultaNormalizada) ||
            normalizarTexto(mascota.breed).contains(consultaNormalizada) ||
            normalizarTexto(mascota.location).contains(consultaNormalizada)
}

fun filtrarEspecie(mascota: Pet, especie: String): Boolean {
    if (esFiltroLibre(especie)) return true
    return normalizarTexto(mascota.species) == normalizarTexto(especie)
}

fun coincideEspecie(mascota: Pet, especie: String): Boolean = filtrarEspecie(mascota, especie)

fun filtrarSexo(mascota: Pet, sexo: String): Boolean {
    if (esFiltroLibre(sexo)) return true
    return normalizarTexto(mascota.gender) == normalizarTexto(sexo)
}

fun coincideSexo(mascota: Pet, sexo: String): Boolean = filtrarSexo(mascota, sexo)
fun filtrarGenero(mascota: Pet, genero: String): Boolean = filtrarSexo(mascota, genero)
fun coincideGenero(mascota: Pet, genero: String): Boolean = filtrarSexo(mascota, genero)

fun filtrarUbicacion(mascota: Pet, ubicacion: String): Boolean {
    if (esFiltroLibre(ubicacion)) return true
    return normalizarTexto(mascota.location) == normalizarTexto(ubicacion)
}

fun coincideUbicacion(mascota: Pet, ubicacion: String): Boolean = filtrarUbicacion(mascota, ubicacion)

fun filtrarEstado(mascota: Pet, estado: String): Boolean {
    if (esFiltroLibre(estado)) return true
    return normalizarTexto(mascota.status) == normalizarTexto(estado)
}

fun coincideEstado(mascota: Pet, estado: String): Boolean = filtrarEstado(mascota, estado)

fun filtrarMascotas(
    mascotas: List<Pet>,
    textoBusqueda: String,
    especieSeleccionada: String,
    sexoSeleccionado: String,
    ubicacionSeleccionada: String,
    estadoSeleccionado: String
): List<Pet> {
    return mascotas.filter { mascota ->
        coincideBusqueda(mascota, textoBusqueda) &&
                filtrarEspecie(mascota, especieSeleccionada) &&
                filtrarSexo(mascota, sexoSeleccionado) &&
                filtrarUbicacion(mascota, ubicacionSeleccionada) &&
                filtrarEstado(mascota, estadoSeleccionado)
    }
}

/**
 * Campo desplegable estilizado para los filtros de catálogo.
 */
@Composable
private fun CampoDesplegableFiltro(
    titulo: String,
    valorSeleccionado: String,
    opciones: List<Pair<String, String>>,
    seleccionarOpcion: (String) -> Unit,
    esTituloMayuscula: Boolean = true
) {
    var expandido by remember { mutableStateOf(false) }

    val etiquetaMostrar = opciones.find {
        normalizarTexto(it.first) == normalizarTexto(valorSeleccionado)
    }?.second ?: valorSeleccionado

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (esTituloMayuscula) titulo.uppercase() else titulo,
            style = if (esTituloMayuscula) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = if (esTituloMayuscula) 0.8.sp else 0.sp,
            modifier = Modifier.padding(bottom = 6.dp)
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = { expandido = true },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = etiquetaMostrar,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "▼",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            DropdownMenu(
                expanded = expandido,
                onDismissRequest = { expandido = false }
            ) {
                opciones.forEach { (clave, etiqueta) ->
                    val estaSeleccionado = normalizarTexto(valorSeleccionado) == normalizarTexto(clave)
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = etiqueta,
                                fontWeight = if (estaSeleccionado) FontWeight.Bold else FontWeight.Normal,
                                color = if (estaSeleccionado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            seleccionarOpcion(clave)
                            expandido = false
                        }
                    )
                }
            }
        }
    }
}

/**
 * Chip para la sección de Compatibilidad y Condiciones Especiales.
 */
@Composable
private fun PildoraCompatibilidad(
    etiqueta: String,
    estaSeleccionado: Boolean,
    alternar: () -> Unit,
    esEspecial: Boolean = false
) {
    val fondo = when {
        esEspecial -> MaterialTheme.colorScheme.errorContainer
        estaSeleccionado -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }

    val borde = when {
        esEspecial -> MaterialTheme.colorScheme.error
        estaSeleccionado -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }

    val colorTexto = when {
        esEspecial -> MaterialTheme.colorScheme.onErrorContainer
        estaSeleccionado -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = alternar,
        shape = RoundedCornerShape(20.dp),
        color = fondo,
        border = BorderStroke(1.dp, borde),
        modifier = Modifier.height(34.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Text(
                text = etiqueta,
                color = colorTexto,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (esEspecial || estaSeleccionado) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

/**
 * Sección horizontal compacta para mostrar el historial local de mascotas visitadas (Room SQLite).
 */
@Composable
fun SeccionMascotasVisitadas(
    mascotasVisitadas: List<MascotaVisitadaEntity>,
    onMascotaClick: (MascotaVisitadaEntity) -> Unit,
    imagenesPorMascotaId: Map<Int, String?> = emptyMap(),
    modifier: Modifier = Modifier
) {
    if (mascotasVisitadas.isEmpty()) return

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "🕒",
                        fontSize = 18.sp,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Column {
                        Text(
                            text = "Vistas recientemente",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Historial local en este dispositivo (Room SQLite)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp)
            ) {
                items(mascotasVisitadas, key = { "${it.correoUsuario}_${it.mascotaId}" }) { item ->
                    TarjetaMascotaVisitada(
                        item = item,
                        imageUrl = imagenesPorMascotaId[item.mascotaId],
                        onClick = { onMascotaClick(item) }
                    )
                }
            }
        }
    }
}

sealed class FuenteImagenMascotaVisitada {
    data class Remota(val url: String, val fallbackResId: Int) : FuenteImagenMascotaVisitada()
    data class Local(val resId: Int) : FuenteImagenMascotaVisitada()
}

fun resolverFuenteImagenMascotaVisitada(
    imageUrl: String?,
    imagenResId: Int,
    especie: String
): FuenteImagenMascotaVisitada {
    val fallback = if (imagenResId != 0) {
        imagenResId
    } else {
        when (especie.trim().lowercase()) {
            "gato" -> R.drawable.luna
            "conejo" -> R.drawable.mia
            else -> R.drawable.max
        }
    }
    val urlLimpia = imageUrl?.trim()
    return if (!urlLimpia.isNullOrEmpty() &&
        (urlLimpia.startsWith("http://", ignoreCase = true) || urlLimpia.startsWith("https://", ignoreCase = true))
    ) {
        FuenteImagenMascotaVisitada.Remota(urlLimpia, fallback)
    } else {
        FuenteImagenMascotaVisitada.Local(fallback)
    }
}

@Composable
fun TarjetaMascotaVisitada(
    item: MascotaVisitadaEntity,
    imageUrl: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.width(135.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column {
            val fuenteImagen = resolverFuenteImagenMascotaVisitada(
                imageUrl = imageUrl,
                imagenResId = item.imagenResId,
                especie = item.especie
            )
            val fallbackRes = when (fuenteImagen) {
                is FuenteImagenMascotaVisitada.Remota -> fuenteImagen.fallbackResId
                is FuenteImagenMascotaVisitada.Local -> fuenteImagen.resId
            }

            ImagenMascotaRemota(
                imageUrl = (fuenteImagen as? FuenteImagenMascotaVisitada.Remota)?.url,
                photoBitmap = null,
                fallbackDrawableRes = fallbackRes,
                contentDescription = item.nombre,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)),
                contentScale = ContentScale.Crop
            )

            Column(modifier = Modifier.padding(8.dp)) {
                Text(
                    text = item.nombre,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (item.raza.isNotBlank()) "${item.especie} · ${item.raza}" else item.especie,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.ubicacion.isNotBlank()) {
                    Text(
                        text = "📍 ${item.ubicacion}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun PantallaInicio(
    mascotas: List<Pet>,
    favoritos: List<Pet>,
    mascotasVisitadas: List<MascotaVisitadaEntity> = emptyList(),
    mascotaPreferida: String = "Todas",
    ubicacionPreferida: String = "Todas",
    ordenPredeterminado: String = "Más recientes",
    soloDisponibles: Boolean = false,
    seleccionarMascota: (Pet) -> Unit,
    cambiarFavorito: (Pet) -> Unit,
    abrirFavoritos: () -> Unit,
    correoActual: String = "",
    solicitarAdopcionDesdeTest: ((Pet) -> Unit)? = null,
    abrirConsumoResponsable: (() -> Unit)? = null,
    cargando: Boolean = false,
    errorConexion: String? = null,
    reintentarCarga: (() -> Unit)? = null,
    onActualizarCatalogo: suspend () -> Boolean = { true },
    abrirMapa: () -> Unit = {}
) {
    val contexto = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var distanciaKm by remember { mutableFloatStateOf(50f) }
    var ubicacionUsuario by remember { mutableStateOf<com.example.adoptme.location.CoordenadaGps?>(null) }
    var mostrarExplicacionPermisoDistancia by remember { mutableStateOf(false) }
    var mensajePermisoDistancia by remember { mutableStateOf<String?>(null) }

    val lanzadorPermisoUbicacion = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permisos ->
        val concedido = permisos[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permisos[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (concedido) {
            mensajePermisoDistancia = null
            coroutineScope.launch {
                val loc = LocationHelper.obtenerUbicacionActual(contexto)
                ubicacionUsuario = loc
            }
        } else {
            mensajePermisoDistancia = "Activa el permiso de ubicación para filtrar por distancia."
            distanciaKm = 50f
        }
    }

    LaunchedEffect(Unit) {
        if (LocationHelper.tienePermisoUbicacion(contexto)) {
            val loc = LocationHelper.obtenerUbicacionActual(contexto)
            ubicacionUsuario = loc
        }
    }

    val especieInicial = when (normalizarTexto(mascotaPreferida)) {
        "perros", "perro" -> "Perro"
        "gatos", "gato" -> "Gato"
        "conejos", "conejo" -> "Conejo"
        else -> "Todos"
    }

    val ubicacionInicial = if (ubicacionPreferida.equals("Todas", ignoreCase = true)) "Todas" else ubicacionPreferida
    val estadoInicial = if (soloDisponibles) "Disponible" else "Todos"
    val ordenInicial = if (ordenPredeterminado.equals("Nombre A-Z", ignoreCase = true)) "az" else "recientes"

    var textoBusqueda by rememberSaveable { mutableStateOf("") }
    var especieSeleccionada by rememberSaveable(mascotaPreferida) { mutableStateOf(especieInicial) }
    var sexoSeleccionado by rememberSaveable { mutableStateOf("Todos") }
    var ubicacionSeleccionada by rememberSaveable(ubicacionPreferida) { mutableStateOf(ubicacionInicial) }
    var estadoSeleccionado by rememberSaveable(soloDisponibles) { mutableStateOf(estadoInicial) }
    var panelFiltrosVisible by rememberSaveable { mutableStateOf(false) }
    var ubicacionSuperiorExpandida by remember { mutableStateOf(false) }
    var mostrarTestCompatibilidad by rememberSaveable { mutableStateOf(false) }

    var ordenSeleccionado by remember(ordenPredeterminado) { mutableStateOf(ordenInicial) }
    var tamanoSeleccionado by remember { mutableStateOf("todos") }
    var compatibilidadNinos by remember { mutableStateOf(false) }
    var compatibilidadPerros by remember { mutableStateOf(false) }
    var compatibilidadGatos by remember { mutableStateOf(false) }
    var condicionEsterilizado by remember { mutableStateOf(false) }
    var condicionUrgente by remember { mutableStateOf(true) }

    val ubicaciones = remember(mascotas) {
        listOf("Todas") + mascotas.map { it.location }.distinct()
    }

    fun reiniciarFiltros() {
        textoBusqueda = ""
        especieSeleccionada = especieInicial
        sexoSeleccionado = "Todos"
        ubicacionSeleccionada = ubicacionInicial
        estadoSeleccionado = estadoInicial
        ordenSeleccionado = ordenInicial
        tamanoSeleccionado = "todos"
        distanciaKm = 50f
        compatibilidadNinos = false
        compatibilidadPerros = false
        compatibilidadGatos = false
        condicionEsterilizado = false
        condicionUrgente = true
    }

    val tieneFiltrosActivos = textoBusqueda.isNotBlank() ||
            !esFiltroComodin(especieSeleccionada) ||
            !esFiltroComodin(sexoSeleccionado) ||
            !esFiltroComodin(ubicacionSeleccionada) ||
            !esFiltroComodin(estadoSeleccionado) ||
            distanciaKm < 50f

    val resumenFiltrosActivos = remember(textoBusqueda, especieSeleccionada, sexoSeleccionado, ubicacionSeleccionada, estadoSeleccionado, distanciaKm) {
        val lista = mutableListOf<String>()
        if (textoBusqueda.isNotBlank()) lista.add("\"$textoBusqueda\"")
        if (!esFiltroComodin(especieSeleccionada)) {
            lista.add(when (especieSeleccionada.lowercase()) {
                "perro" -> "Perros"
                "gato" -> "Gatos"
                "conejo" -> "Conejos"
                else -> especieSeleccionada
            })
        }
        if (!esFiltroComodin(sexoSeleccionado)) lista.add(sexoSeleccionado)
        if (!esFiltroComodin(ubicacionSeleccionada)) lista.add(ubicacionSeleccionada)
        if (!esFiltroComodin(estadoSeleccionado)) lista.add(estadoSeleccionado)
        if (distanciaKm < 50f) lista.add("< ${distanciaKm.toInt()} km")
        lista.joinToString(" · ")
    }

    val mascotasFiltradas = remember(
        mascotas,
        textoBusqueda,
        especieSeleccionada,
        sexoSeleccionado,
        ubicacionSeleccionada,
        estadoSeleccionado,
        ordenSeleccionado,
        distanciaKm,
        ubicacionUsuario
    ) {
        val resultado = filtrarMascotas(
            mascotas = mascotas,
            textoBusqueda = textoBusqueda,
            especieSeleccionada = especieSeleccionada,
            sexoSeleccionado = sexoSeleccionado,
            ubicacionSeleccionada = ubicacionSeleccionada,
            estadoSeleccionado = estadoSeleccionado
        ).distinctBy { it.claveCompose }

        val filtradoDistancia = if (distanciaKm < 50f && ubicacionUsuario != null) {
            resultado.filter { pet ->
                if (pet.latitud != null && pet.longitud != null) {
                    val dist = HaversineUtil.calcularDistanciaKm(
                        ubicacionUsuario!!.latitude,
                        ubicacionUsuario!!.longitude,
                        pet.latitud,
                        pet.longitud
                    )
                    dist != null && dist <= distanciaKm.toDouble()
                } else {
                    false
                }
            }
        } else {
            resultado
        }

        when (ordenSeleccionado) {
            "az" -> filtradoDistancia.sortedBy { normalizarTexto(it.name) }
            else -> filtradoDistancia
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        // Encabezado superior fijo
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.adoptme_logo_original),
                        contentDescription = "Logo de AdoptMe",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "AdoptMe",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Encuentra a tu nuevo compañero",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = abrirFavoritos,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.height(40.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(id = if (favoritos.isNotEmpty()) R.drawable.ic_favorite else R.drawable.ic_favorite_border),
                        contentDescription = "Favoritos",
                        modifier = Modifier.padding(end = 4.dp).size(18.dp),
                        tint = if (favoritos.isNotEmpty()) Color(0xFFE53935) else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (favoritos.isNotEmpty()) "${favoritos.size}" else "Favoritos",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Desplazamiento vertical fluido con actualización por deslizamiento
        ContenedorActualizacionDeslizante(
            onActualizar = onActualizarCatalogo,
            modifier = Modifier.fillMaxSize()
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Banner Promocional ODS 12 y Test de Compatibilidad
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xFFE85012), Color(0xFF1B6B5C))
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "✨  Adopción responsable de mascotas",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }

                            Text(
                                text = "Dale una segunda oportunidad a quien más amor tiene para dar",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                                color = Color.White
                            )

                            Text(
                                text = "Filtra por raza, edad exacta y distancia para encontrar al compañero ideal. Contacta directamente a los refugios y postula en pocos minutos.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.92f)
                            )

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { mostrarTestCompatibilidad = true },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF00D4B2),
                                        contentColor = Color(0xFF0D3830)
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "✨",
                                            fontSize = 16.sp,
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                        Text(
                                            text = "Test de compatibilidad",
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color(0xFF0D3830)
                                        )
                                    }
                                }

                                if (abrirConsumoResponsable != null) {
                                    OutlinedButton(
                                        onClick = abrirConsumoResponsable,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color.White.copy(alpha = 0.2f),
                                            contentColor = Color.White
                                        ),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "🌱",
                                                fontSize = 16.sp,
                                                modifier = Modifier.padding(end = 8.dp)
                                            )
                                            Text(
                                                text = "Consumo responsable",
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sección «Vistas recientemente» (Room SQLite - Fase 2F)
            if (mascotasVisitadas.isNotEmpty()) {
                item {
                    val imagenesPorId = remember(mascotas.toList()) {
                        mascotas.associate { it.id to it.imageUrl }
                    }
                    SeccionMascotasVisitadas(
                        mascotasVisitadas = mascotasVisitadas,
                        imagenesPorMascotaId = imagenesPorId,
                        onMascotaClick = { visitada ->
                            val petReal = mascotas.find { it.id == visitada.mascotaId } ?: visitada.toPet()
                            seleccionarMascota(petReal)
                        }
                    )
                }
            }

            // Tarjeta de filtros
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 1. Buscador
                        OutlinedTextField(
                            value = textoBusqueda,
                            onValueChange = { textoBusqueda = it },
                            placeholder = {
                                Text(
                                    text = "Buscar por nombre, raza o albergue...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_search),
                                    contentDescription = "Buscar",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = {
                                if (textoBusqueda.isNotEmpty()) {
                                    IconButton(onClick = { textoBusqueda = "" }) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_close),
                                            contentDescription = "Borrar búsqueda",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = adoptMeOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        )

                        // 2. Selector de ubicaciones
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                onClick = { ubicacionSuperiorExpandida = true },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f, fill = false)
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_location),
                                            contentDescription = null,
                                            modifier = Modifier.padding(end = 8.dp).size(20.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = if (ubicacionSeleccionada == "Todas") "Todas las Ubicaciones / Ciudades" else ubicacionSeleccionada,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(text = "▼", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }

                            DropdownMenu(
                                expanded = ubicacionSuperiorExpandida,
                                onDismissRequest = { ubicacionSuperiorExpandida = false }
                            ) {
                                ubicaciones.forEach { loc ->
                                    val isSelected = normalizarTexto(ubicacionSeleccionada) == normalizarTexto(loc)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (loc == "Todas") "Todas las Ubicaciones / Ciudades" else "📍 $loc",
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            ubicacionSeleccionada = loc
                                            ubicacionSuperiorExpandida = false
                                        }
                                    )
                                }
                            }
                        }

                        // 3. Botón para alternar panel de filtros
                        val colorFondoFiltros = if (panelFiltrosVisible) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        }
                        val colorContenidoFiltros = if (panelFiltrosVisible) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        val colorBordeFiltros = if (panelFiltrosVisible) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                onClick = { panelFiltrosVisible = !panelFiltrosVisible },
                                shape = RoundedCornerShape(14.dp),
                                color = colorFondoFiltros,
                                border = BorderStroke(1.dp, colorBordeFiltros),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_filter),
                                        contentDescription = null,
                                        modifier = Modifier.padding(end = 6.dp).size(18.dp),
                                        tint = colorContenidoFiltros
                                    )
                                    Text(
                                        text = if (panelFiltrosVisible) "Filtros ▲" else "Filtros ▼",
                                        fontWeight = FontWeight.Bold,
                                        color = colorContenidoFiltros,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }

                            Surface(
                                onClick = abrirMapa,
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_location),
                                        contentDescription = null,
                                        modifier = Modifier.padding(end = 6.dp).size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "🗺️ Ver mapa",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }

                        // Resumen de filtros activos
                        if (tieneFiltrosActivos && resumenFiltrosActivos.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = resumenFiltrosActivos,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                TextButton(
                                    onClick = { reiniciarFiltros() },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_close),
                                            contentDescription = "Limpiar",
                                            modifier = Modifier.padding(end = 4.dp).size(14.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "Limpiar",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Panel de filtros detallados
                        if (panelFiltrosVisible) {
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.surfaceVariant))

                            CampoDesplegableFiltro(
                                titulo = "Especie de Mascota",
                                valorSeleccionado = especieSeleccionada,
                                opciones = listOf(
                                    "Todos" to "Todas las Mascotas",
                                    "Perro" to "🐶 Perros",
                                    "Gato" to "🐱 Gatos",
                                    "Conejo" to "🐰 Conejos"
                                ),
                                seleccionarOpcion = { especieSeleccionada = it }
                            )

                            CampoDesplegableFiltro(
                                titulo = "Estado de la Mascota",
                                valorSeleccionado = estadoSeleccionado,
                                opciones = listOf(
                                    "Todos" to "Cualquier estado",
                                    "Disponible" to "🟢 Disponible",
                                    "En proceso" to "⏳ En proceso",
                                    "Adoptada" to "🏠 Adoptada"
                                ),
                                seleccionarOpcion = { estadoSeleccionado = it }
                            )

                            CampoDesplegableFiltro(
                                titulo = "Ordenar Resultados",
                                valorSeleccionado = ordenSeleccionado,
                                opciones = listOf(
                                    "recientes" to "Más Recientes primero",
                                    "az" to "Nombre (A-Z)"
                                ),
                                seleccionarOpcion = { ordenSeleccionado = it }
                            )

                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.surfaceVariant))

                            CampoDesplegableFiltro(
                                titulo = "Tamaño del animal",
                                valorSeleccionado = tamanoSeleccionado,
                                opciones = listOf(
                                    "todos" to "Todos los tamaños",
                                    "pequeño" to "Pequeño",
                                    "mediano" to "Mediano",
                                    "grande" to "Grande"
                                ),
                                seleccionarOpcion = { tamanoSeleccionado = it },
                                esTituloMayuscula = false
                            )

                            CampoDesplegableFiltro(
                                titulo = "Sexo",
                                valorSeleccionado = sexoSeleccionado,
                                opciones = listOf(
                                    "Todos" to "Macho o Hembra",
                                    "Macho" to "Macho",
                                    "Hembra" to "Hembra"
                                ),
                                seleccionarOpcion = { sexoSeleccionado = it },
                                esTituloMayuscula = false
                            )

                            // Control de distancia y cercanía geográfica (FASE 6)
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Radio de distancia (Cercanía)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (distanciaKm >= 50f) "Todas (Sin límite)" else "< ${distanciaKm.toInt()} km",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Chips de acceso rápido por distancia
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        50f to "Todas",
                                        5f to "< 5 km",
                                        10f to "< 10 km",
                                        20f to "< 20 km"
                                    ).forEach { (valor, etiqueta) ->
                                        val seleccionado = if (valor >= 50f) distanciaKm >= 50f else (distanciaKm.toInt() == valor.toInt())
                                        Surface(
                                            onClick = {
                                                if (valor < 50f && !LocationHelper.tienePermisoUbicacion(contexto)) {
                                                    mostrarExplicacionPermisoDistancia = true
                                                } else {
                                                    distanciaKm = valor
                                                    if (valor < 50f && ubicacionUsuario == null) {
                                                        coroutineScope.launch {
                                                            ubicacionUsuario = LocationHelper.obtenerUbicacionActual(contexto)
                                                        }
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (seleccionado) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, if (seleccionado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                                            modifier = Modifier.weight(1f).height(32.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = etiqueta,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (seleccionado) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (seleccionado) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Slider(
                                    value = distanciaKm,
                                    onValueChange = { nuevaDistancia ->
                                        if (nuevaDistancia < 50f && !LocationHelper.tienePermisoUbicacion(contexto)) {
                                            mostrarExplicacionPermisoDistancia = true
                                        } else {
                                            distanciaKm = nuevaDistancia
                                            if (nuevaDistancia < 50f && ubicacionUsuario == null) {
                                                coroutineScope.launch {
                                                    ubicacionUsuario = LocationHelper.obtenerUbicacionActual(contexto)
                                                }
                                            }
                                        }
                                    },
                                    valueRange = 5f..50f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                        inactiveTrackColor = MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (mensajePermisoDistancia != null) {
                                    Text(
                                        text = "ℹ️ $mensajePermisoDistancia",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                } else if (distanciaKm < 50f && ubicacionUsuario != null) {
                                    Text(
                                        text = "✓ Filtrando mascotas a menos de ${distanciaKm.toInt()} km de tu posición actual.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }

                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.surfaceVariant))

                            // Compatibilidad y Condiciones Especiales
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Compatibilidad y Condiciones Especiales",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PildoraCompatibilidad(
                                        etiqueta = "Bueno con Niños",
                                        estaSeleccionado = compatibilidadNinos,
                                        alternar = { compatibilidadNinos = !compatibilidadNinos }
                                    )
                                    PildoraCompatibilidad(
                                        etiqueta = "Sociable con Perros",
                                        estaSeleccionado = compatibilidadPerros,
                                        alternar = { compatibilidadPerros = !compatibilidadPerros }
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PildoraCompatibilidad(
                                        etiqueta = "Sociable con Gatos",
                                        estaSeleccionado = compatibilidadGatos,
                                        alternar = { compatibilidadGatos = !compatibilidadGatos }
                                    )
                                    PildoraCompatibilidad(
                                        etiqueta = "Esterilizado",
                                        estaSeleccionado = condicionEsterilizado,
                                        alternar = { condicionEsterilizado = !condicionEsterilizado }
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                PildoraCompatibilidad(
                                    etiqueta = "🎉 Urgente / En Acogida",
                                    estaSeleccionado = condicionUrgente,
                                    alternar = { condicionUrgente = !condicionUrgente },
                                    esEspecial = true
                                )
                            }

                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.surfaceVariant))

                            // Pie del panel
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${mascotasFiltradas.size} mascotas encontradas",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                if (tieneFiltrosActivos) {
                                    TextButton(
                                        onClick = { reiniciarFiltros() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "Restablecer filtros",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Lista de resultados, estados de carga, error y catálogo vacío
            if (cargando && mascotas.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Cargando catálogo de mascotas...",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            } else if (errorConexion != null && mascotas.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_close),
                                contentDescription = null,
                                modifier = Modifier.size(36.dp),
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Error de conexión con el servidor",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = errorConexion,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center
                            )
                            if (reintentarCarga != null) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = reintentarCarga,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    )
                                ) {
                                    Text(text = "Reintentar", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else if (mascotas.isEmpty()) {
                item {
                    val paletaVacio = resolverPaletaEstadoVacio(MaterialTheme.colorScheme)
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = paletaVacio.containerColor),
                        border = BorderStroke(1.dp, paletaVacio.borderColor),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_search),
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = paletaVacio.iconTint
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No hay mascotas disponibles en el catálogo en este momento.",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = paletaVacio.titleColor,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else if (mascotasFiltradas.isEmpty()) {
                item {
                    val paletaVacio = resolverPaletaEstadoVacio(MaterialTheme.colorScheme)
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = paletaVacio.containerColor),
                        border = BorderStroke(1.dp, paletaVacio.borderColor),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_search),
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = paletaVacio.iconTint
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No se encontraron mascotas con estos criterios",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = paletaVacio.titleColor,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(bottom = 16.dp)
                            )

                            Button(
                                onClick = { reiniciarFiltros() },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = paletaVacio.buttonContainerColor,
                                    contentColor = paletaVacio.buttonContentColor
                                )
                            ) {
                                Text(text = "Restablecer filtros", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                items(mascotasFiltradas, key = { it.claveCompose }) { mascota ->
                    val esPropia = mascota.creadoPorCorreo.isNotBlank() &&
                            mascota.creadoPorCorreo.equals(correoActual, ignoreCase = true)
                    val distanciaCalculada = if (ubicacionUsuario != null && mascota.latitud != null && mascota.longitud != null) {
                        HaversineUtil.calcularDistanciaKm(
                            ubicacionUsuario!!.latitude,
                            ubicacionUsuario!!.longitude,
                            mascota.latitud,
                            mascota.longitud
                        )
                    } else null

                    TarjetaMascota(
                        mascota = mascota,
                        esFavorito = favoritos.any { it.claveCompose == mascota.claveCompose },
                        cambiarFavorito = { cambiarFavorito(mascota) },
                        verDetalle = { seleccionarMascota(mascota) },
                        esPublicacionPropia = esPropia,
                        distanciaTexto = distanciaCalculada?.let { HaversineUtil.formatearDistancia(it) }
                    )
                }
            }
        }
        }

        if (mostrarTestCompatibilidad) {
            DialogoTestCompatibilidad(
                mascotas = mascotas,
                cerrar = { mostrarTestCompatibilidad = false },
                seleccionarMascota = seleccionarMascota,
                correoActual = correoActual,
                solicitarAdopcion = solicitarAdopcionDesdeTest
            )
        }

        if (mostrarExplicacionPermisoDistancia) {
            DialogoExplicacionUbicacion(
                alAceptar = {
                    mostrarExplicacionPermisoDistancia = false
                    lanzadorPermisoUbicacion.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                },
                alRechazar = {
                    mostrarExplicacionPermisoDistancia = false
                    mensajePermisoDistancia = "Activa el permiso de ubicación para filtrar por distancia."
                    distanciaKm = 50f
                }
            )
        }
    }
}