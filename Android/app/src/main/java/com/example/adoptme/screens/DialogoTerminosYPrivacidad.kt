package com.example.adoptme.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class SeccionLegal(
    val titulo: String,
    val cuerpo: String
)

fun obtenerSeccionesPrivacidad(): List<SeccionLegal> = listOf(
    SeccionLegal(
        titulo = "1. Identidad y finalidad de AdoptMe",
        cuerpo = "AdoptMe es una plataforma académica sin fines de lucro orientada a conectar a personas interesadas en adoptar (Adoptantes) con Centros de adopción verificados, promoviendo la adopción responsable de mascotas."
    ),
    SeccionLegal(
        titulo = "2. Datos personales recopilados",
        cuerpo = "Al registrarte, editar tu perfil o enviar una solicitud de adopción se recopilan, según la acción que realices: nombre, correo electrónico, número de teléfono, dirección o distrito de residencia, tipo de vivienda, disponibilidad, experiencia previa y motivación para adoptar."
    ),
    SeccionLegal(
        titulo = "3. Ubicación y Google Maps",
        cuerpo = "El permiso de ubicación es opcional y se utiliza únicamente bajo tu acción directa para mostrar mapas interactivos mediante Google Maps, calcular distancias aproximadas y completar direcciones mediante geocodificación. AdoptMe no realiza seguimiento de ubicación en segundo plano. En las solicitudes de adopción puedes elegir un punto en el mapa para autocompletar la dirección, pero solo se envía al servidor la dirección textual que confirmes."
    ),
    SeccionLegal(
        titulo = "4. Cámara, galería y almacenamiento de imágenes",
        cuerpo = "La cámara y la selección de imágenes de tu galería se activan únicamente cuando decides adjuntar una fotografía. AdoptMe no explora toda tu galería ni toma fotos en segundo plano. Tanto las fotografías de las mascotas como los logotipos institucionales de los Centros se almacenan en el servicio en la nube Cloudinary y su enlace se asocia en nuestra base de datos."
    ),
    SeccionLegal(
        titulo = "5. Historial, favoritos y preferencias en el dispositivo",
        cuerpo = "Tu historial de mascotas visitadas, tu lista de favoritos y tus preferencias de apariencia y catálogo se guardan localmente en tu propio dispositivo para mejorar tu experiencia. Estos datos locales no se sincronizan entre distintos dispositivos."
    ),
    SeccionLegal(
        titulo = "6. Chat y notificaciones locales",
        cuerpo = "La mensajería y los avisos dentro de la aplicación tienen alcance demostrativo y se guardan únicamente en este dispositivo, sin sincronización remota entre dispositivos. Las respuestas automáticas iniciales mostradas en el chat forman parte de la demostración y no representan mensajes reales enviados por un Centro."
    ),
    SeccionLegal(
        titulo = "7. Roles y visibilidad de la información",
        cuerpo = "Los Adoptantes ven el catálogo público de mascotas de Centros activos y el estado de sus propias solicitudes. Los Centros reciben los datos de las solicitudes enviadas a sus mascotas para poder evaluarlas. Los Administradores pueden revisar cuentas de Centros, apelaciones, publicaciones y solicitudes para moderar la plataforma."
    ),
    SeccionLegal(
        titulo = "8. Sesión y cierre por inactividad",
        cuerpo = "Al iniciar sesión se utiliza un token de sesión autenticado. Por seguridad, tu sesión se cierra automáticamente después de 10 minutos reales de inactividad o cuando el servidor indica que la sesión ha vencido."
    ),
    SeccionLegal(
        titulo = "9. Conservación histórica y eliminación",
        cuerpo = "Los Centros o Administradores pueden editar o eliminar publicaciones que no tengan solicitudes vinculadas. Cuando una mascota ya cuenta con solicitudes de adopción registradas, el sistema impide eliminarla para conservar el historial y la trazabilidad."
    )
)

fun obtenerSeccionesTerminos(): List<SeccionLegal> = listOf(
    SeccionLegal(
        titulo = "1. Compromiso de adopción responsable",
        cuerpo = "AdoptMe promueve el bienestar animal en el marco de la Ley N.º 30407. Queda prohibida la venta, comercialización o explotación de animales dentro de la plataforma."
    ),
    SeccionLegal(
        titulo = "2. Registro de Adoptantes",
        cuerpo = "El Adoptante se compromete a proporcionar información veraz al registrarse y al completar formularios de adopción. Enviar una solicitud no garantiza la aprobación automática, ya que cada Centro evalúa la idoneidad del hogar."
    ),
    SeccionLegal(
        titulo = "3. Registro y Política de Centros",
        cuerpo = "Todo Centro de adopción debe brindar datos institucionales verídicos, usar de forma responsable y confidencial los datos de los postulantes recibidos en cada solicitud, realizar publicaciones legítimas de animales bajo su cuidado y responder de manera oportuna y fundamentada a las solicitudes."
    ),
    SeccionLegal(
        titulo = "4. Revisión, suspensión y apelación de Centros",
        cuerpo = "Los Centros nuevos o que modifiquen datos sensibles quedan sujetos a revisión administrativa antes de aparecer en el catálogo público. Un Administrador puede suspender temporalmente un Centro ante incidencias, y el Centro puede presentar una apelación formal desde la aplicación para su revisión."
    ),
    SeccionLegal(
        titulo = "5. Limitaciones de la versión académica",
        cuerpo = "Esta aplicación corresponde a una versión académica y demostrativa. Algunas funciones complementarias como la mensajería y los avisos locales operan únicamente en el dispositivo, mientras que el catálogo, usuarios, Centros y solicitudes de adopción se gestionan de forma remota."
    )
)

@Composable
fun DialogoTerminosYPrivacidad(
    pestanaInicial: Int = 0, // 0 = Privacidad, 1 = Términos
    yaAceptado: Boolean = false,
    fechaAceptacion: String? = null,
    modoSoloLectura: Boolean = false,
    alAceptar: () -> Unit = {},
    alCerrar: () -> Unit = {},
    onAceptar: () -> Unit = alAceptar,
    onCerrar: () -> Unit = alCerrar
) {
    var pestanaSeleccionada by remember { mutableIntStateOf(pestanaInicial) }
    val seccionesPrivacidad = remember { obtenerSeccionesPrivacidad() }
    val seccionesTerminos = remember { obtenerSeccionesTerminos() }

    Dialog(
        onDismissRequest = onCerrar,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (pestanaSeleccionada == 0) "🛡️ Política de Privacidad" else "📜 Términos y Condiciones",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                TabRow(
                    selectedTabIndex = pestanaSeleccionada,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Tab(
                        selected = pestanaSeleccionada == 0,
                        onClick = { pestanaSeleccionada = 0 },
                        text = { Text("Privacidad", fontWeight = FontWeight.SemiBold) }
                    )
                    Tab(
                        selected = pestanaSeleccionada == 1,
                        onClick = { pestanaSeleccionada = 1 },
                        text = { Text("Términos", fontWeight = FontWeight.SemiBold) }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val lista = if (pestanaSeleccionada == 0) seccionesPrivacidad else seccionesTerminos
                    lista.forEach { seccion ->
                        ParrafoInformativo(titulo = seccion.titulo, cuerpo = seccion.cuerpo)
                    }

                    if (yaAceptado && fechaAceptacion != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "✅ Aceptaste estos términos y políticas el $fechaAceptacion",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onCerrar,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cerrar")
                    }

                    if (!yaAceptado && !modoSoloLectura) {
                        Spacer(modifier = Modifier.size(10.dp))
                        Button(
                            onClick = {
                                onAceptar()
                                onCerrar()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Aceptar y Continuar", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParrafoInformativo(titulo: String, cuerpo: String) {
    Column {
        Text(
            text = titulo,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = cuerpo,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 19.sp
        )
    }
}
