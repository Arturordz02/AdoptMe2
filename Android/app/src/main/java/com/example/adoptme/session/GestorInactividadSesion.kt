package com.example.adoptme.session

import com.example.adoptme.preferences.Preferencias

const val LIMITE_INACTIVIDAD_SESION_MS: Long = 10L * 60L * 1000L // 600,000 ms (10 minutos)
const val THROTTLE_GUARDADO_ACTIVIDAD_MS: Long = 5_000L

enum class MotivoCierreSesion {
    MANUAL,
    INACTIVIDAD,
    TOKEN_VENCIDO
}

/**
 * Función pura que determina si una sesión ha superado o alcanzado el límite de inactividad.
 */
fun haExpiradoPorInactividad(
    ultimaActividadMs: Long,
    ahoraMs: Long,
    limiteMs: Long = LIMITE_INACTIVIDAD_SESION_MS
): Boolean {
    if (ultimaActividadMs <= 0L) return true
    return (ahoraMs - ultimaActividadMs) >= limiteMs
}

/**
 * Resuelve el mensaje único al usuario según el motivo del cierre de sesión.
 */
fun resolverMensajeCierreSesion(motivo: MotivoCierreSesion): String? {
    return when (motivo) {
        MotivoCierreSesion.MANUAL -> null
        MotivoCierreSesion.INACTIVIDAD -> "Tu sesión se cerró por inactividad. Inicia sesión nuevamente."
        MotivoCierreSesion.TOKEN_VENCIDO -> "Tu sesión venció. Inicia sesión nuevamente."
    }
}

/**
 * Gestor centralizado de inactividad y cierre de sesión para AdoptMe (Adoptante, Centro y Admin).
 */
class GestorInactividadSesion(
    private val preferencias: Preferencias,
    private val ahoraProvider: () -> Long = { System.currentTimeMillis() },
    private val limiteMs: Long = LIMITE_INACTIVIDAD_SESION_MS,
    private val throttleMs: Long = THROTTLE_GUARDADO_ACTIVIDAD_MS
) {
    @Volatile
    private var ultimaActividadMs: Long = preferencias.obtenerUltimaActividad()

    @Volatile
    private var ultimoGuardadoPreferenciasMs: Long = ultimaActividadMs

    @Volatile
    private var avisoPendiente: String? = null

    @Volatile
    private var cierreEnCurso: Boolean = false

    fun obtenerUltimaActividadMs(): Long = ultimaActividadMs

    fun haySesionGuardada(): Boolean {
        return !preferencias.obtenerTokenSesionActiva().isNullOrBlank() ||
            !preferencias.obtenerRolSesionActiva().isNullOrBlank()
    }

    /**
     * Inicializa la marca de actividad al iniciar sesión correctamente y limpia avisos previos.
     */
    fun inicializarAlIniciarSesion() {
        val ahora = ahoraProvider()
        ultimaActividadMs = ahora
        ultimoGuardadoPreferenciasMs = ahora
        avisoPendiente = null
        cierreEnCurso = false
        preferencias.guardarUltimaActividad(ahora)
    }

    /**
     * Registra una interacción legítima del usuario aplicando throttling en escritura a disco.
     */
    fun registrarActividad() {
        if (!haySesionGuardada()) return
        val ahora = ahoraProvider()
        ultimaActividadMs = ahora
        if (ultimoGuardadoPreferenciasMs <= 0L || (ahora - ultimoGuardadoPreferenciasMs) >= throttleMs) {
            ultimoGuardadoPreferenciasMs = ahora
            preferencias.guardarUltimaActividad(ahora)
        }
    }

    /**
     * Evalúa al restaurar/abrir la app si la sesión guardada ya venció por inactividad.
     * Si venció, limpia inmediatamente la sesión y deja preparado el aviso único.
     */
    fun evaluarExpiracionAlRestaurar(): Boolean {
        if (!haySesionGuardada()) return false
        val marcaPersistida = preferencias.obtenerUltimaActividad()
        ultimaActividadMs = marcaPersistida
        ultimoGuardadoPreferenciasMs = marcaPersistida
        if (haExpiradoPorInactividad(marcaPersistida, ahoraProvider(), limiteMs)) {
            ejecutarLimpiezaInterna(MotivoCierreSesion.INACTIVIDAD)
            return true
        }
        return false
    }

    fun verificarExpiracionActual(): Boolean {
        if (!haySesionGuardada()) return false
        return haExpiradoPorInactividad(ultimaActividadMs, ahoraProvider(), limiteMs)
    }

    fun tiempoRestanteMs(): Long {
        if (ultimaActividadMs <= 0L) return 0L
        return (limiteMs - (ahoraProvider() - ultimaActividadMs)).coerceAtLeast(0L)
    }

    /**
     * Cierra la sesión de forma idempotente según el motivo indicado.
     * Retorna true si este llamado ejecutó el cierre, false si ya estaba en curso o no había sesión.
     */
    @Synchronized
    fun registrarCierreSesion(motivo: MotivoCierreSesion): Boolean {
        if (cierreEnCurso) return false
        cierreEnCurso = true
        ejecutarLimpiezaInterna(motivo)
        return true
    }

    fun finalizarCicloCierre() {
        cierreEnCurso = false
    }

    private fun ejecutarLimpiezaInterna(motivo: MotivoCierreSesion) {
        preferencias.limpiarSesionActiva()
        ultimaActividadMs = 0L
        ultimoGuardadoPreferenciasMs = 0L
        avisoPendiente = resolverMensajeCierreSesion(motivo)
    }

    /**
     * Consume el aviso pendiente una sola vez para evitar bucles de mensajes.
     */
    fun consumirAvisoCierre(): String? {
        val mensaje = avisoPendiente
        avisoPendiente = null
        return mensaje
    }
}
