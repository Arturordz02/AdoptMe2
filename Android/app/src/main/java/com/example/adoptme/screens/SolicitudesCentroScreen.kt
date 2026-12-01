package com.example.adoptme.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.adoptme.R
import com.example.adoptme.components.ContenedorActualizacionDeslizante
import com.example.adoptme.components.ImagenMascotaRemota
import com.example.adoptme.components.InsigniaEstado
import com.example.adoptme.model.ActualizarEstadoSolicitudRequestDto
import com.example.adoptme.model.AdoptionRequest
import com.example.adoptme.model.Pet
import com.example.adoptme.ui.theme.AdoptGreenButton
import com.example.adoptme.ui.theme.AdoptTeal
import com.example.adoptme.ui.theme.adoptMeOutlinedTextFieldColors
import kotlinx.coroutines.launch

enum class FiltroSolicitudCentro(val etiqueta: String) {
    TODAS("Todas"),
    PENDIENTES("Pendientes"),
    APROBADAS("Aprobadas"),
    RECHAZADAS("Rechazadas")
}

fun esSolicitudTerminal(estado: String): Boolean {
    return estado.equals("Aprobada", ignoreCase = true) ||
        estado.equals("Rechazada", ignoreCase = true)
}

fun esSolicitudActivaCentro(estado: String): Boolean = !esSolicitudTerminal(estado)

fun contarSolicitudesActivasCentro(solicitudes: List<AdoptionRequest>): Int {
    return solicitudes.count { esSolicitudActivaCentro(it.status) }
}

fun filtrarSolicitudesCentro(
    solicitudes: List<AdoptionRequest>,
    filtro: FiltroSolicitudCentro
): List<AdoptionRequest> {
    return when (filtro) {
        FiltroSolicitudCentro.TODAS -> solicitudes
        FiltroSolicitudCentro.PENDIENTES -> solicitudes.filter { esSolicitudActivaCentro(it.status) }
        FiltroSolicitudCentro.APROBADAS -> solicitudes.filter { it.status.equals("Aprobada", ignoreCase = true) }
        FiltroSolicitudCentro.RECHAZADAS -> solicitudes.filter { it.status.equals("Rechazada", ignoreCase = true) }
    }
}

fun validarMotivoRechazoCentro(motivo: String): Pair<Boolean, String?> {
    val limpio = motivo.trim()
    return if (limpio.length < 5) {
        false to "El motivo es obligatorio y debe tener al menos 5 caracteres útiles."
    } else {
        true to null
    }
}

fun construirDtoAprobacionCentro(): ActualizarEstadoSolicitudRequestDto {
    return ActualizarEstadoSolicitudRequestDto(
        status = "Aprobada",
        observacion = null
    )
}

fun construirDtoRechazoCentro(motivo: String): ActualizarEstadoSolicitudRequestDto {
    return ActualizarEstadoSolicitudRequestDto(
        status = "Rechazada",
        observacion = motivo.trim()
    )
}

fun resolverMensajeErrorSolicitudCentro(codigoHttp: Int): String {
    return when (codigoHttp) {
        400 -> "La solicitud o el motivo ingresado no es válido."
        401 -> "Tu sesión expiró o no está autorizada. Inicia sesión nuevamente."
        403 -> "No tienes permiso para gestionar esta solicitud o tu centro está inactivo."
        404 -> "La solicitud ya no existe en el servidor."
        409 -> "La solicitud ya fue atendida o está en conflicto. Se actualizó la bandeja."
        else -> "Ocurrió un error en el servidor (código $codigoHttp). Intenta nuevamente."
    }
}

fun formatearFechaSolicitud(fechaIso: String): String {
    if (fechaIso.isBlank()) return "Fecha no disponible"
    val fechaParte = fechaIso.substringBefore("T").trim()
    val partes = fechaParte.split("-")
    return if (partes.size == 3) {
        "${partes[2]}/${partes[1]}/${partes[0]}"
    } else {
        fechaParte
    }
}

@Composable
fun SolicitudesCentroScreen(
    solicitudes: List<AdoptionRequest>,
    mascotasCentro: List<Pet>,
    cargando: Boolean,
    errorCarga: String?,
    procesandoSolicitudId: Int?,
    mensajeEvento: String?,
    onConsumirMensajeEvento: () -> Unit,
    onRecargar: () -> Unit,
    onActualizar: suspend () -> Boolean = { true },
    onAprobar: (AdoptionRequest) -> Unit,
    onRechazar: (AdoptionRequest, String) -> Unit,
    volver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var filtroSeleccionado by remember { mutableStateOf(FiltroSolicitudCentro.TODAS) }
    var solicitudParaAprobar by remember { mutableStateOf<AdoptionRequest?>(null) }
    var solicitudParaRechazar by remember { mutableStateOf<AdoptionRequest?>(null) }
    var motivoRechazo by remember { mutableStateOf("") }
    var errorMotivoRechazo by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(mensajeEvento) {
        if (!mensajeEvento.isNullOrBlank()) {
            scope.launch {
                snackbarHostState.showSnackbar(mensajeEvento)
                onConsumirMensajeEvento()
            }
        }
    }

    val solicitudesFiltradas = remember(solicitudes, filtroSeleccionado) {
        filtrarSolicitudesCentro(solicitudes, filtroSeleccionado)
    }

    // Diálogo de confirmación de aprobación
    if (solicitudParaAprobar != null) {
        val sol = solicitudParaAprobar!!
        val ocupada = procesandoSolicitudId != null
        AlertDialog(
            onDismissRequest = { if (!ocupada) solicitudParaAprobar = null },
            title = {
                Text(
                    text = "Confirmar aprobación",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "¿Deseas aprobar la solicitud de ${sol.applicantName.ifBlank { "este adoptante" }} para ${sol.petName}?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "• La solicitud pasará a estado Aprobada.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "• La mascota pasará a estado \"En proceso\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "• Las demás solicitudes activas de esta mascota serán rechazadas automáticamente.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        solicitudParaAprobar = null
                        onAprobar(sol)
                    },
                    enabled = !ocupada,
                    colors = ButtonDefaults.buttonColors(containerColor = AdoptGreenButton)
                ) {
                    Text("Aprobar solicitud", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { solicitudParaAprobar = null },
                    enabled = !ocupada
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Diálogo de rechazo con motivo obligatorio
    if (solicitudParaRechazar != null) {
        val sol = solicitudParaRechazar!!
        val ocupada = procesandoSolicitudId != null
        val (esValido, mensajeValidacion) = validarMotivoRechazoCentro(motivoRechazo)

        AlertDialog(
            onDismissRequest = {
                if (!ocupada) {
                    solicitudParaRechazar = null
                    motivoRechazo = ""
                    errorMotivoRechazo = null
                }
            },
            title = {
                Text(
                    text = "Rechazar solicitud",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Indica el motivo por el cual rechazas la solicitud de ${sol.applicantName.ifBlank { "el postulante" }} para ${sol.petName}:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = motivoRechazo,
                        onValueChange = {
                            motivoRechazo = it
                            errorMotivoRechazo = validarMotivoRechazoCentro(it).second
                        },
                        label = { Text("Motivo del rechazo *") },
                        placeholder = { Text("Mínimo 5 caracteres explicativos...") },
                        minLines = 3,
                        maxLines = 5,
                        isError = errorMotivoRechazo != null,
                        colors = adoptMeOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                        supportingText = {
                            val textoApoyo = errorMotivoRechazo
                                ?: "${motivoRechazo.trim().length} / 5 caracteres mín."
                            Text(
                                text = textoApoyo,
                                color = if (esValido) AdoptTeal else MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!esValido) {
                            errorMotivoRechazo = mensajeValidacion
                            return@Button
                        }
                        val motivoLimpio = motivoRechazo.trim()
                        solicitudParaRechazar = null
                        motivoRechazo = ""
                        errorMotivoRechazo = null
                        onRechazar(sol, motivoLimpio)
                    },
                    enabled = esValido && !ocupada,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Confirmar rechazo", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        solicitudParaRechazar = null
                        motivoRechazo = ""
                        errorMotivoRechazo = null
                    },
                    enabled = !ocupada
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) { paddingInterno ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingInterno)
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 16.dp)
        ) {
            // Cabecera
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = volver) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_arrow_back),
                            contentDescription = "Volver",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column {
                        Text(
                            text = "Solicitudes de adopción",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${contarSolicitudesActivasCentro(solicitudes)} activa(s) · ${solicitudes.size} total",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = onRecargar,
                    enabled = !cargando && procesandoSolicitudId == null
                ) {
                    Text("Actualizar", fontWeight = FontWeight.SemiBold)
                }
            }

            // Filtros por estado
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FiltroSolicitudCentro.entries.forEach { filtro ->
                    val cantidad = filtrarSolicitudesCentro(solicitudes, filtro).size
                    FilterChip(
                        selected = filtroSeleccionado == filtro,
                        onClick = { filtroSeleccionado = filtro },
                        label = { Text("${filtro.etiqueta} ($cantidad)") }
                    )
                }
            }

            // Contenido principal con actualización por deslizamiento
            ContenedorActualizacionDeslizante(
                onActualizar = onActualizar,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
            when {
                cargando && solicitudes.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Cargando solicitudes de tu centro...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                errorCarga != null && solicitudes.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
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
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "No se pudieron cargar las solicitudes",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = errorCarga,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(onClick = onRecargar) {
                                    Text("Reintentar", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                solicitudesFiltradas.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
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
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_search),
                                    contentDescription = null,
                                    modifier = Modifier.size(44.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (filtroSeleccionado == FiltroSolicitudCentro.TODAS) {
                                        "Aún no hay solicitudes para tus mascotas"
                                    } else {
                                        "No hay solicitudes en el filtro \"${filtroSeleccionado.etiqueta}\""
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(solicitudesFiltradas, key = { it.id }) { solicitud ->
                            val mascotaRelacionada = mascotasCentro.firstOrNull { it.id == solicitud.petId }
                            val estaProcesando = procesandoSolicitudId == solicitud.id
                            val hayOtraProcesando = procesandoSolicitudId != null

                            TarjetaSolicitudCentro(
                                solicitud = solicitud,
                                mascota = mascotaRelacionada,
                                estaProcesando = estaProcesando,
                                botonesHabilitados = !hayOtraProcesando,
                                onSolicitarAprobar = { solicitudParaAprobar = solicitud },
                                onSolicitarRechazar = {
                                    motivoRechazo = ""
                                    errorMotivoRechazo = null
                                    solicitudParaRechazar = solicitud
                                }
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun TarjetaSolicitudCentro(
    solicitud: AdoptionRequest,
    mascota: Pet?,
    estaProcesando: Boolean,
    botonesHabilitados: Boolean,
    onSolicitarAprobar: () -> Unit,
    onSolicitarRechazar: () -> Unit
) {
    val esTerminal = esSolicitudTerminal(solicitud.status)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Cabecera: Imagen, nombre de mascota y estado
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    val fallback = when {
                        solicitud.petSpecies.contains("gato", ignoreCase = true) -> R.drawable.gato_icono
                        solicitud.petSpecies.contains("conejo", ignoreCase = true) -> R.drawable.conejo_icono
                        else -> R.drawable.perro_icono
                    }
                    ImagenMascotaRemota(
                        imageUrl = mascota?.imageUrl,
                        photoBitmap = mascota?.photoBitmap,
                        fallbackDrawableRes = fallback,
                        contentDescription = solicitud.petName,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    val tituloMascota = if (solicitud.petSpecies.isNotBlank()) {
                        "${solicitud.petName} (${solicitud.petSpecies})"
                    } else {
                        solicitud.petName
                    }
                    Text(
                        text = tituloMascota,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Solicitada el ${formatearFechaSolicitud(solicitud.fechaSolicitud)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                InsigniaEstado(estado = solicitud.status)
            }

            // Datos del solicitante y evaluación
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Solicitante: ${solicitud.applicantName.ifBlank { "Sin nombre" }}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (solicitud.phone.isNotBlank()) {
                        Text(
                            text = "Teléfono: ${solicitud.phone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (solicitud.email.isNotBlank()) {
                        Text(
                            text = "Correo: ${solicitud.email}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (solicitud.address.isNotBlank()) {
                        Text(
                            text = "Dirección: ${solicitud.address}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (solicitud.housingType.isNotBlank()) {
                        Text(
                            text = "Vivienda: ${solicitud.housingType}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (solicitud.timeAvailability.isNotBlank()) {
                        Text(
                            text = "Disponibilidad: ${solicitud.timeAvailability}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (solicitud.previousExperience.isNotBlank()) {
                        Text(
                            text = "Experiencia previa: ${solicitud.previousExperience}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (solicitud.reason.isNotBlank()) {
                        Text(
                            text = "Motivación: ${solicitud.reason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Observación o motivo registrado
            if (!solicitud.observacion.isNullOrBlank()) {
                val esRechazo = solicitud.status.equals("Rechazada", ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (esRechazo) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (esRechazo) "Motivo del rechazo:" else "Observación:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (esRechazo) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = solicitud.observacion,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Botones de decisión (solo si no es terminal)
            if (!esTerminal) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onSolicitarAprobar,
                        enabled = botonesHabilitados,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AdoptGreenButton),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (estaProcesando) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Aprobar", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onSolicitarRechazar,
                        enabled = botonesHabilitados,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Rechazar", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
