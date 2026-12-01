package com.example.adoptme.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.adoptme.R
import com.example.adoptme.ui.theme.AdoptTeal

/**
 * Devuelve el placeholder genérico por especie.
 * Nunca retorna fotografías reales de otras mascotas (como max, luna o mia).
 */
fun resolverImagenPlaceholderPorEspecie(especie: String?): Int {
    val especieNormalizada = especie?.trim()?.lowercase().orEmpty()
    return when {
        especieNormalizada.contains("perro") -> R.drawable.perro_icono
        especieNormalizada.contains("gato") -> R.drawable.gato_icono
        especieNormalizada.contains("conejo") -> R.drawable.conejo_icono
        else -> R.drawable.ic_pet_fallback
    }
}

/**
 * Valida y normaliza una URL remota de imagen sin alterar parámetros ni añadir
 * sufijos aleatorios que invaliden la caché de Coil.
 */
fun resolverUrlImagenMascota(imageUrl: String?): String? {
    val urlLimpia = imageUrl?.trim()
    return if (!urlLimpia.isNullOrEmpty() &&
        (urlLimpia.startsWith("https://", ignoreCase = true) ||
         urlLimpia.startsWith("http://", ignoreCase = true))
    ) {
        urlLimpia
    } else {
        null
    }
}

fun esPlaceholderGenericoMascota(resId: Int): Boolean {
    return resId == R.drawable.perro_icono ||
        resId == R.drawable.gato_icono ||
        resId == R.drawable.conejo_icono ||
        resId == R.drawable.ic_pet_fallback
}

fun resolverFallbackImagenMascota(especie: String?, fallbackDrawableRes: Int = 0): Int {
    if (!especie.isNullOrBlank()) {
        return resolverImagenPlaceholderPorEspecie(especie)
    }
    return if (fallbackDrawableRes != 0 && esPlaceholderGenericoMascota(fallbackDrawableRes)) {
        fallbackDrawableRes
    } else {
        R.drawable.ic_pet_fallback
    }
}

/**
 * Componente unificado y robusto para renderizado de fotografías de mascotas (Fase B2.1).
 * Orden de resolución estricto:
 * 1. Si existe ImageUrl HTTP/HTTPS válida -> Carga asíncrona mediante Coil con soporte de caché, placeholder y error fallback.
 * 2. Si existe photoBitmap local temporal -> Muestra el Bitmap en memoria.
 * 3. Si no existe o falla la red -> Muestra el placeholder genérico por especie (nunca fotos reales de otras mascotas).
 */
@Composable
fun ImagenMascotaRemota(
    imageUrl: String?,
    photoBitmap: Bitmap? = null,
    fallbackDrawableRes: Int = R.drawable.ic_pet_fallback,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    especie: String? = null
) {
    val urlCanonica = resolverUrlImagenMascota(imageUrl)
    val fallbackSeguro = resolverFallbackImagenMascota(especie, fallbackDrawableRes)

    if (urlCanonica != null) {
        val contexto = LocalContext.current
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(contexto)
                .data(urlCanonica)
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
            loading = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = AdoptTeal
                    )
                }
            },
            error = {
                PlaceholderMascotaGenerico(
                    resId = fallbackSeguro,
                    contentDescription = contentDescription,
                    modifier = Modifier.fillMaxSize()
                )
            }
        )
    } else if (photoBitmap != null) {
        Image(
            bitmap = photoBitmap.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale
        )
    } else {
        PlaceholderMascotaGenerico(
            resId = fallbackSeguro,
            contentDescription = contentDescription,
            modifier = modifier
        )
    }
}

@Composable
private fun PlaceholderMascotaGenerico(
    resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = contentDescription,
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentScale = ContentScale.Fit
        )
    }
}
