package com.example.adoptme.components

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.adoptme.ui.theme.AdoptMeGreen
import com.example.adoptme.ui.theme.AdoptTealDark
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

sealed class ResultadoRefresco {
    data class Exito(val mensaje: String = "Información actualizada") : ResultadoRefresco()
    data class Error(val mensaje: String = "No se pudo actualizar. Inténtalo nuevamente.") : ResultadoRefresco()
    data object Omitido : ResultadoRefresco()
}

data class PaletaIndicadorRefresco(
    val containerColor: Color,
    val indicatorColor: Color
)

/**
 * Resuelve colores semánticos legibles para el indicador de actualización en claro y oscuro.
 */
fun resolverPaletaIndicadorRefresco(colorScheme: ColorScheme): PaletaIndicadorRefresco {
    val indicador = if (colorScheme.primary == AdoptMeGreen) AdoptTealDark else colorScheme.primary
    return PaletaIndicadorRefresco(
        containerColor = colorScheme.surface,
        indicatorColor = indicador
    )
}

/**
 * Coordinador puro y testeable que impide recargas simultáneas y garantiza el cierre del estado.
 */
class CoordinadorRefresco(
    private val onCambioEstado: (Boolean) -> Unit = {}
) {
    @Volatile
    var estaActualizando: Boolean = false
        private set

    suspend fun ejecutar(accion: suspend () -> Boolean): ResultadoRefresco {
        if (estaActualizando) {
            return ResultadoRefresco.Omitido
        }
        estaActualizando = true
        onCambioEstado(true)
        return try {
            val ok = accion()
            if (ok) {
                ResultadoRefresco.Exito()
            } else {
                ResultadoRefresco.Error()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            ResultadoRefresco.Error()
        } finally {
            estaActualizando = false
            onCambioEstado(false)
        }
    }
}

/**
 * Contenedor reutilizable de Material 3 Pull-to-Refresh para pantallas dinámicas de AdoptMe.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContenedorActualizacionDeslizante(
    onActualizar: suspend () -> Boolean,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
    mostrarAvisoExito: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val contexto = LocalContext.current
    val scope = rememberCoroutineScope()
    var estaActualizando by remember { mutableStateOf(false) }
    val coordinador = remember {
        CoordinadorRefresco(onCambioEstado = { activo -> estaActualizando = activo })
    }
    val pullState = rememberPullToRefreshState()
    val paleta = resolverPaletaIndicadorRefresco(MaterialTheme.colorScheme)

    PullToRefreshBox(
        isRefreshing = estaActualizando,
        onRefresh = {
            if (!habilitado) return@PullToRefreshBox
            scope.launch {
                when (val resultado = coordinador.ejecutar(onActualizar)) {
                    is ResultadoRefresco.Exito -> {
                        if (mostrarAvisoExito) {
                            Toast.makeText(contexto, resultado.mensaje, Toast.LENGTH_SHORT).show()
                        }
                    }
                    is ResultadoRefresco.Error -> {
                        Toast.makeText(contexto, resultado.mensaje, Toast.LENGTH_SHORT).show()
                    }
                    ResultadoRefresco.Omitido -> Unit
                }
            }
        },
        state = pullState,
        modifier = modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = estaActualizando,
                containerColor = paleta.containerColor,
                color = paleta.indicatorColor,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .semantics { contentDescription = "Indicador de actualización" }
            )
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}
