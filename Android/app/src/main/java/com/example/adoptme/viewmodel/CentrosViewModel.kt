package com.example.adoptme.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.adoptme.api.RetrofitClient
import com.example.adoptme.model.CentroPublicoDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

sealed interface CentrosUiState {
    data object Cargando : CentrosUiState
    data class Exito(val centros: List<CentroPublicoDto>) : CentrosUiState
    data class Error(val mensaje: String) : CentrosUiState
}

class CentrosViewModel : ViewModel() {

    private val _uiState = MutableStateFlow<CentrosUiState>(CentrosUiState.Cargando)
    val uiState: StateFlow<CentrosUiState> = _uiState.asStateFlow()

    private var ultimoDistrito: String? = null
    private var ultimoQuery: String? = null

    init {
        cargarCentros()
    }

    fun cargarCentros(distrito: String? = null, q: String? = null) {
        ultimoDistrito = distrito
        ultimoQuery = q
        _uiState.value = CentrosUiState.Cargando

        viewModelScope.launch {
            try {
                val resultado = RetrofitClient.centrosApi.obtenerCentros(distrito, q)
                _uiState.value = CentrosUiState.Exito(resultado)
            } catch (e: IOException) {
                _uiState.value = CentrosUiState.Error(
                    RetrofitClient.resolverMensajeErrorServidor(e)
                )
            } catch (e: retrofit2.HttpException) {
                val mensaje = when (e.code()) {
                    404 -> "No se encontraron centros de adopción disponibles."
                    502, 503, 504 -> "El servidor está iniciando. Intenta nuevamente en unos segundos."
                    500 -> "El servicio de centros no está disponible temporalmente. Intente más tarde."
                    else -> "Error al consultar los centros de adopción (${e.code()})."
                }
                _uiState.value = CentrosUiState.Error(mensaje)
            } catch (e: Exception) {
                _uiState.value = CentrosUiState.Error(
                    e.localizedMessage ?: "Ocurrió un error inesperado al cargar los centros."
                )
            }
        }
    }

    fun reintentar() {
        cargarCentros(ultimoDistrito, ultimoQuery)
    }

    /**
     * Recarga los centros conservando el contenido actual mientras dura la petición.
     */
    suspend fun refrescarSuspend(): Boolean {
        val teniaContenido = _uiState.value is CentrosUiState.Exito
        if (!teniaContenido) {
            _uiState.value = CentrosUiState.Cargando
        }
        return try {
            val resultado = RetrofitClient.centrosApi.obtenerCentros(ultimoDistrito, ultimoQuery)
            _uiState.value = CentrosUiState.Exito(resultado)
            true
        } catch (e: IOException) {
            if (!teniaContenido) {
                _uiState.value = CentrosUiState.Error(RetrofitClient.resolverMensajeErrorServidor(e))
            }
            false
        } catch (e: retrofit2.HttpException) {
            if (!teniaContenido) {
                _uiState.value = CentrosUiState.Error("Error al consultar los centros de adopción (${e.code()}).")
            }
            false
        } catch (e: Exception) {
            if (!teniaContenido) {
                _uiState.value = CentrosUiState.Error(e.localizedMessage ?: "Ocurrió un error inesperado.")
            }
            false
        }
    }
}
