package com.example.adoptme.screens

import com.example.adoptme.components.DialogoSelectorMapa
import com.example.adoptme.utils.formatearEdadCanonica

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.adoptme.R
import com.example.adoptme.components.ContenedorActualizacionDeslizante
import com.example.adoptme.components.InsigniaEstado
import com.example.adoptme.model.Pet
import com.example.adoptme.ui.theme.AdoptOrange
import com.example.adoptme.ui.theme.AdoptTeal
import com.example.adoptme.ui.theme.AdoptTealDark
import com.example.adoptme.ui.theme.AdoptTealLight
import com.example.adoptme.ui.theme.adoptMeOutlinedTextFieldColors

fun resolverMensajeErrorEdicionMascota(codigoHttp: Int): String {
    return when (codigoHttp) {
        400 -> "Los datos ingresados no son válidos. Revisa los campos."
        401 -> "Tu sesión venció. Inicia sesión nuevamente."
        403 -> "No tienes permiso para editar esta publicación o tu centro está suspendido."
        404 -> "La publicación ya no existe en el servidor."
        409 -> "No se pudo actualizar por un conflicto de estado."
        else -> "Error del servidor al guardar los cambios (código $codigoHttp). Intenta nuevamente."
    }
}

fun resolverMensajeErrorEliminacionMascota(codigoHttp: Int): String {
    return when (codigoHttp) {
        401 -> "Tu sesión venció. Inicia sesión nuevamente."
        403 -> "No tienes permiso para eliminar esta publicación o tu centro está suspendido."
        404 -> "La publicación ya no existe en el servidor."
        409 -> "No puedes eliminar una mascota que ya tiene solicitudes asociadas."
        else -> "Error del servidor al eliminar la publicación (código $codigoHttp). Intenta nuevamente."
    }
}

@Composable
fun MisPublicacionesScreen(
    publicaciones: List<Pet>,
    volver: () -> Unit,
    eliminar: (Pet) -> Unit,
    editar: ((Pet, (Boolean) -> Unit) -> Unit)? = null,
    editarRemoto: ((Pet, (Boolean, String?) -> Unit) -> Unit)? = null,
    eliminarRemoto: ((Pet, (Boolean, String?) -> Unit) -> Unit)? = null,
    correoActual: String = "",
    esModoSoloLectura: Boolean = false,
    onActualizar: suspend () -> Boolean = { true },
    modifier: Modifier = Modifier
) {
    val publicacionesPropias = remember(publicaciones, correoActual) {
        val lista = if (correoActual.isBlank()) {
            publicaciones
        } else {
            publicaciones.filter {
                it.creadoPorCorreo.isBlank() || it.creadoPorCorreo.equals(correoActual, ignoreCase = true)
            }
        }
        lista.distinctBy { it.claveCompose }
    }

    var mascotaAEliminar by remember {
        mutableStateOf<Pet?>(null)
    }

    var mascotaAEditar by remember {
        mutableStateOf<Pet?>(null)
    }

    var mensajeExito by remember {
        mutableStateOf<String?>(null)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Botón Volver con recurso de navegación unificado
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = volver) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.flecha_izquierda),
                        contentDescription = "Volver",
                        modifier = Modifier.padding(end = 6.dp).size(20.dp)
                    )
                    Text(
                        text = "Volver",
                        color = AdoptTeal,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Encabezado
        Text(
            text = "🐾 Mis publicaciones",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Text(
            text = "Mascotas que has puesto en adopción responsable.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
        )

        // Banner informativo si el centro está en modo solo lectura por suspensión
        if (esModoSoloLectura) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⚠️", fontSize = 22.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Funciones de publicación temporalmente deshabilitadas por suspensión. La información se muestra en modo solo lectura.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        // Banner informativo tras eliminar
        if (mensajeExito != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = mensajeExito!!,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { mensajeExito = null }) {
                        Text("OK", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        ContenedorActualizacionDeslizante(
            onActualizar = onActualizar,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
        if (publicacionesPropias.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🐾", fontSize = 40.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Todavía no has publicado ninguna mascota.",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Puedes publicar mascotas desde la opción 'Publicar una mascota' en tu perfil.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            }
        } else {
            LazyColumn(
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
                items(
                    items = publicacionesPropias,
                    key = { mascota -> mascota.claveCompose }
                ) { mascota ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column {
                            // Fotografía o imagen con soporte de Coil para URLs remotas (Fase A / B2.1)
                            com.example.adoptme.components.ImagenMascotaRemota(
                                imageUrl = mascota.imageUrl,
                                photoBitmap = mascota.photoBitmap,
                                fallbackDrawableRes = com.example.adoptme.components.resolverImagenPlaceholderPorEspecie(mascota.species),
                                contentDescription = "Foto de ${mascota.name}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp),
                                contentScale = ContentScale.Crop,
                                especie = mascota.species
                            )

                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mascota.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${mascota.species} • ${mascota.breed}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    InsigniaEstado(estado = mascota.status)
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = AdoptTealLight
                                ) {
                                    Text(
                                        text = "📢 Tu publicación",
                                        color = AdoptTealDark,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Consulta de datos completa
                                Text(
                                    text = "Edad: ${mascota.age} • Sexo: ${mascota.gender}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )

                                Text(
                                    text = "📍 ${mascota.location}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                                )

                                if (mascota.description.isNotBlank()) {
                                    Text(
                                        text = "Descripción: ${mascota.description}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }

                                if (!esModoSoloLectura) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { mascotaAEditar = mascota },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = AdoptTeal
                                            ),
                                            border = BorderStroke(1.dp, AdoptTeal)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_edit),
                                                    contentDescription = null,
                                                    modifier = Modifier.padding(end = 6.dp).size(18.dp),
                                                    tint = AdoptTeal
                                                )
                                                Text(
                                                    text = "Editar",
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = { mascotaAEliminar = mascota },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            ),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_delete),
                                                    contentDescription = null,
                                                    modifier = Modifier.padding(end = 6.dp).size(18.dp),
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                                Text(
                                                    text = "Eliminar",
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "🔒 Edición y retiro no disponibles por suspensión administrativa.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(8.dp),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (mascotaAEditar != null) {
        DialogoEditarMascota(
            mascota = mascotaAEditar!!,
            onDismiss = {
                mascotaAEditar = null
            },
            onGuardar = { mascotaActualizada, onResultado ->
                when {
                    editarRemoto != null -> {
                        editarRemoto(mascotaActualizada) { exito, errorMsg ->
                            onResultado(exito, errorMsg)
                            if (exito) {
                                mensajeExito = "Publicación actualizada correctamente."
                                mascotaAEditar = null
                            }
                        }
                    }
                    editar != null -> {
                        editar(mascotaActualizada) { exito ->
                            onResultado(exito, if (exito) null else "No se pudieron guardar los cambios en el servidor.")
                            if (exito) {
                                mensajeExito = "Publicación actualizada correctamente."
                                mascotaAEditar = null
                            }
                        }
                    }
                    else -> {
                        onResultado(false, "No hay conexión configurada con el servidor para guardar la edición.")
                    }
                }
            }
        )
    }

    if (mascotaAEliminar != null) {
        var eliminando by remember(mascotaAEliminar) { mutableStateOf(false) }
        var errorEliminacion by remember(mascotaAEliminar) { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = {
                if (!eliminando) mascotaAEliminar = null
            },
            title = {
                Text(
                    text = "Eliminar publicación",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "¿Seguro que deseas eliminar la publicación de ${mascotaAEliminar!!.name}? Se retirará del catálogo y de la lista de adopción."
                    )
                    if (errorEliminacion != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = errorEliminacion!!,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (eliminando) return@Button
                        val objetivo = mascotaAEliminar!!
                        if (eliminarRemoto != null) {
                            eliminando = true
                            errorEliminacion = null
                            eliminarRemoto(objetivo) { exito, errorMsg ->
                                eliminando = false
                                if (exito) {
                                    mensajeExito = "Publicación eliminada correctamente."
                                    mascotaAEliminar = null
                                } else {
                                    errorEliminacion = errorMsg ?: "No se pudo eliminar la publicación."
                                }
                            }
                        } else {
                            eliminar(objetivo)
                            mascotaAEliminar = null
                        }
                    },
                    enabled = !eliminando,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    if (eliminando) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = MaterialTheme.colorScheme.onError,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Eliminando...")
                    } else {
                        Text("Eliminar")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!eliminando) mascotaAEliminar = null },
                    enabled = !eliminando
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

/**
 * Diálogo modal para editar una publicación de mascota.
 * Precarga los datos existentes y no permite alterar el ID ni CreadoPorCorreo.
 */
@Composable
fun DialogoEditarMascota(
    mascota: Pet,
    onDismiss: () -> Unit,
    onGuardar: (Pet, (Boolean, String?) -> Unit) -> Unit
) {
    var nombre by remember { mutableStateOf(mascota.name) }
    var especie by remember { mutableStateOf(mascota.species) }
    var raza by remember { mutableStateOf(mascota.breed) }
    var edad by remember { mutableStateOf(mascota.age) }
    var genero by remember { mutableStateOf(mascota.gender) }
    var estado by remember { mutableStateOf(mascota.status) }
    var ubicacion by remember { mutableStateOf(mascota.location) }
    var descripcion by remember { mutableStateOf(mascota.description) }
    var latitud by remember { mutableStateOf(mascota.latitud) }
    var longitud by remember { mutableStateOf(mascota.longitud) }
    var mostrarSelectorMapa by remember { mutableStateOf(false) }

    var guardando by remember { mutableStateOf(false) }
    var errorMensaje by remember { mutableStateOf<String?>(null) }

    if (mostrarSelectorMapa) {
        DialogoSelectorMapa(
            latitudInicial = latitud,
            longitudInicial = longitud,
            alConfirmarDetallado = { lat, lon, res ->
                latitud = lat
                longitud = lon
                if (res.direccionCompleta.isNotBlank() && !res.direccionCompleta.startsWith("Coordenadas:")) {
                    ubicacion = res.direccionCompleta
                } else if (res.distrito.isNotBlank()) {
                    ubicacion = res.distrito
                }
                mostrarSelectorMapa = false
            },
            alConfirmar = { lat, lon, dist ->
                latitud = lat
                longitud = lon
                if (!dist.isNullOrBlank() && ubicacion.isBlank()) {
                    ubicacion = dist
                }
                mostrarSelectorMapa = false
            },
            alDescartar = { mostrarSelectorMapa = false }
        )
    }

    AlertDialog(
        modifier = Modifier.widthIn(max = 520.dp),
        onDismissRequest = {
            if (!guardando) onDismiss()
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_edit),
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp).size(22.dp),
                    tint = AdoptTeal
                )
                Text(
                    text = "Editar publicación",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
            ) {
                if (errorMensaje != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Text(
                            text = errorMensaje!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // 1. Nombre
                Text("Nombre *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = nombre,
                    onValueChange = {
                        nombre = it
                        errorMensaje = null
                    },
                    placeholder = { Text("Ej: Bobby, Michi") },
                    singleLine = true,
                    enabled = !guardando,
                    shape = RoundedCornerShape(10.dp),
                    colors = adoptMeOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 2. Especie (RN-02)
                Text("Especie * (Perro, Gato o Conejo)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Perro", "Gato", "Conejo").forEach { opcion ->
                        val seleccionada = especie.equals(opcion, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (seleccionada) AdoptOrange else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, if (seleccionada) AdoptOrange else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = !guardando) {
                                    especie = opcion
                                    errorMensaje = null
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = opcion,
                                    color = if (seleccionada) Color.White else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (seleccionada) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 3. Raza
                Text("Raza *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = raza,
                    onValueChange = {
                        raza = it
                        errorMensaje = null
                    },
                    placeholder = { Text("Ej: Mestizo, Siamés") },
                    singleLine = true,
                    enabled = !guardando,
                    shape = RoundedCornerShape(10.dp),
                    colors = adoptMeOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 4. Edad
                Text("Edad * (Ej: 2 años y 6 meses, 1 año o Menos de 1 mes)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = edad,
                    onValueChange = {
                        edad = it
                        errorMensaje = null
                    },
                    placeholder = { Text("Ej: 2 años y 6 meses") },
                    singleLine = true,
                    enabled = !guardando,
                    shape = RoundedCornerShape(10.dp),
                    colors = adoptMeOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 5. Sexo
                Text("Sexo *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Macho", "Hembra").forEach { opcion ->
                        val seleccionada = genero.equals(opcion, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (seleccionada) AdoptTeal else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, if (seleccionada) AdoptTeal else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = !guardando) {
                                    genero = opcion
                                    errorMensaje = null
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (opcion == "Macho") "♂ Macho" else "♀ Hembra",
                                    color = if (seleccionada) Color.White else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (seleccionada) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 6. Estado de publicación
                Text("Estado *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Disponible", "En proceso", "Adoptado").forEach { opcion ->
                        val seleccionada = estado.equals(opcion, ignoreCase = true) ||
                                (opcion == "Adoptado" && estado.equals("Adoptada", ignoreCase = true))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (seleccionada) AdoptTealDark else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, if (seleccionada) AdoptTealDark else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable(
                                    enabled = !guardando,
                                    role = androidx.compose.ui.semantics.Role.RadioButton
                                ) {
                                    estado = opcion
                                    errorMensaje = null
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = formatearEstadoMascotaVisual(opcion),
                                    color = if (seleccionada) Color.White else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (seleccionada) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 7. Ubicación
                Text("Ubicación o distrito *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = ubicacion,
                    onValueChange = {
                        ubicacion = it
                        errorMensaje = null
                    },
                    placeholder = { Text("Ej: Surco, Lima") },
                    singleLine = true,
                    enabled = !guardando,
                    shape = RoundedCornerShape(10.dp),
                    colors = adoptMeOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (latitud != null && longitud != null) {
                        Text(
                            text = String.format(java.util.Locale.US, "📍 Lat: %.4f, Lon: %.4f", latitud, longitud),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    TextButton(
                        onClick = { mostrarSelectorMapa = true },
                        enabled = !guardando
                    ) {
                        Text(
                            text = if (latitud != null) "Cambiar en mapa" else "📍 Fijar en mapa",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 8. Descripción
                Text("Descripción *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = descripcion,
                    onValueChange = {
                        descripcion = it
                        errorMensaje = null
                    },
                    placeholder = { Text("Describe el comportamiento y cuidados de la mascota...") },
                    minLines = 3,
                    maxLines = 5,
                    enabled = !guardando,
                    shape = RoundedCornerShape(10.dp),
                    colors = adoptMeOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rev = revisarPublicacion(
                        nombre = nombre,
                        especie = especie,
                        raza = raza,
                        edad = edad,
                        genero = genero,
                        ubicacion = ubicacion,
                        descripcion = descripcion
                    )
                    if (!rev.esValido) {
                        errorMensaje = rev.errorNombre
                            ?: rev.errorEspecie
                            ?: rev.errorRaza
                            ?: rev.errorEdad
                            ?: rev.errorGenero
                            ?: rev.errorUbicacion
                            ?: rev.errorDescripcion
                            ?: "Por favor verifica los campos obligatorios."
                        return@Button
                    }

                    guardando = true
                    val mascotaActualizada = mascota.copy(
                        name = nombre.trim(),
                        species = especie.trim(),
                        breed = raza.trim(),
                        age = formatearEdadCanonica(edad),
                        gender = genero.trim(),
                        status = estado.trim(),
                        location = ubicacion.trim(),
                        description = descripcion.trim(),
                        latitud = latitud,
                        longitud = longitud
                    )

                    onGuardar(mascotaActualizada) { exito, errorMsg ->
                        guardando = false
                        if (!exito) {
                            errorMensaje = errorMsg ?: "No se pudieron guardar los cambios en el servidor. Intenta nuevamente."
                        }
                    }
                },
                enabled = !guardando,
                colors = ButtonDefaults.buttonColors(containerColor = AdoptTeal)
            ) {
                if (guardando) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Guardando...")
                } else {
                    Text("Guardar cambios", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !guardando
            ) {
                Text("Cancelar")
            }
        }
    )
}
