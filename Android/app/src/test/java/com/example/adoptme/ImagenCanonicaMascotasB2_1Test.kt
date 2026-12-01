package com.example.adoptme

import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.adoptme.components.esPlaceholderGenericoMascota
import com.example.adoptme.components.resolverFallbackImagenMascota
import com.example.adoptme.components.resolverImagenPlaceholderPorEspecie
import com.example.adoptme.components.resolverUrlImagenMascota
import com.example.adoptme.database.AdoptMeDatabase
import com.example.adoptme.entity.MascotaVisitadaEntity
import com.example.adoptme.mapper.toPet
import com.example.adoptme.model.AdoptionRequest
import com.example.adoptme.model.MascotaDto
import com.example.adoptme.model.Pet
import com.example.adoptme.repository.convertirPetAJson
import com.example.adoptme.repository.parsearJsonAPet
import com.example.adoptme.repository.reconciliarFavoritosConCatalogo
import com.example.adoptme.repository.sincronizarMascotaEnColecciones
import com.example.adoptme.screens.FuenteImagenMascotaVisitada
import com.example.adoptme.screens.resolverFuenteImagenMascotaVisitada
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

/**
 * Pruebas unitarias de Fase B2.1: unificación canónica de imágenes de mascotas en Android.
 */
class ImagenCanonicaMascotasB2_1Test {

    private fun localizarArchivoFuente(rutaRelativa: String): File {
        val candidatos = listOf(
            File(rutaRelativa),
            File("app/$rutaRelativa"),
            File("Android/app/$rutaRelativa")
        )
        return candidatos.firstOrNull { it.exists() }
            ?: error("No se encontró el archivo fuente: $rutaRelativa")
    }

    @Test
    fun b2_01_urlHttpsValidaTienePrioridad() {
        val url = "  https://res.cloudinary.com/adoptme/image/upload/v1/rocky.png  "
        assertEquals("https://res.cloudinary.com/adoptme/image/upload/v1/rocky.png", resolverUrlImagenMascota(url))
    }

    @Test
    fun b2_02_urlNulaUsaPlaceholderPorEspecie() {
        assertNull(resolverUrlImagenMascota(null))
        assertEquals(R.drawable.perro_icono, resolverFallbackImagenMascota("Perro", 0))
        assertEquals(R.drawable.gato_icono, resolverFallbackImagenMascota("Gato", 0))
    }

    @Test
    fun b2_03_urlVaciaOInvalidaUsaPlaceholder() {
        assertNull(resolverUrlImagenMascota(""))
        assertNull(resolverUrlImagenMascota("   "))
        assertNull(resolverUrlImagenMascota("ftp://servidor/img.png"))
        assertEquals(R.drawable.ic_pet_fallback, resolverFallbackImagenMascota("", 0))
    }

    @Test
    fun b2_04_perroGatoYConjeoRecibenPlaceholdersGenericosCoherentes() {
        assertEquals(R.drawable.perro_icono, resolverImagenPlaceholderPorEspecie("Perro"))
        assertEquals(R.drawable.gato_icono, resolverImagenPlaceholderPorEspecie("Gato"))
        assertEquals(R.drawable.conejo_icono, resolverImagenPlaceholderPorEspecie("Conejo"))
        assertEquals(R.drawable.ic_pet_fallback, resolverImagenPlaceholderPorEspecie("Ave"))
    }

    @Test
    fun b2_05_catalogoYDetalleResuelvenLaMismaUrl() {
        val url = "https://res.cloudinary.com/adoptme/image/upload/v1/nala.png"
        val petCatalogo = MascotaDto(id = 10, name = "Nala", species = "Gato", imageUrl = url).toPet()
        assertEquals(url, petCatalogo.imageUrl)

        val tarjetaSrc = localizarArchivoFuente("src/main/java/com/example/adoptme/components/TarjetaMascota.kt").readText()
        val detalleSrc = localizarArchivoFuente("src/main/java/com/example/adoptme/screens/PantallaDetalleMascota.kt").readText()
        assertTrue(tarjetaSrc.contains("imageUrl = mascota.imageUrl"))
        assertTrue(detalleSrc.contains("imageUrl = mascota.imageUrl"))
        assertTrue(detalleSrc.contains("resolverImagenPlaceholderPorEspecie(mascota.species)"))
    }

    @Test
    fun b2_06_favoritoRestauradoConservaImageUrl() {
        val url = "https://res.cloudinary.com/adoptme/image/upload/v1/rocky.png"
        val pet = Pet(
            id = 48,
            name = "Rocky",
            species = "Perro",
            breed = "Labrador",
            age = "2 años",
            gender = "Macho",
            location = "SJL",
            status = "Disponible",
            description = "Noble",
            image = R.drawable.perro_icono,
            imageUrl = url,
            esRemota = true
        )
        val json = convertirPetAJson(pet)
        val restaurado = parsearJsonAPet(json)
        assertEquals(url, restaurado.imageUrl)
        assertEquals(R.drawable.perro_icono, restaurado.image)
    }

    @Test
    fun b2_07_favoritoAntiguoSinImageUrlResuelvePorIdDesdeCatalogo() {
        val favAntiguo = Pet(
            id = 51,
            name = "Luna",
            species = "Perro",
            breed = "Beagle",
            age = "1 año",
            gender = "Hembra",
            location = "Ate",
            status = "En proceso",
            description = "Alegre",
            image = R.drawable.max,
            imageUrl = null,
            esRemota = true
        )
        val urlCatalogo = "https://res.cloudinary.com/adoptme/image/upload/v1/luna_beagle.png"
        val catalogo = listOf(
            favAntiguo.copy(imageUrl = urlCatalogo, image = R.drawable.perro_icono)
        )
        val reconciliados = reconciliarFavoritosConCatalogo(listOf(favAntiguo), catalogo)
        assertEquals(1, reconciliados.size)
        assertEquals(urlCatalogo, reconciliados[0].imageUrl)
        assertEquals(R.drawable.perro_icono, reconciliados[0].image)
        assertNotEquals(R.drawable.max, reconciliados[0].image)
    }

    @Test
    fun b2_08_historialPriorizaCatalogoActual() {
        val urlCatalogo = "https://res.cloudinary.com/adoptme/image/upload/v2/nueva.png"
        val urlPersistida = "https://res.cloudinary.com/adoptme/image/upload/v1/antigua.png"
        val fuente = resolverFuenteImagenMascotaVisitada(
            imageUrl = urlCatalogo,
            imagenResId = R.drawable.max,
            especie = "Perro",
            imageUrlPersistida = urlPersistida
        )
        assertTrue(fuente is FuenteImagenMascotaVisitada.Remota)
        assertEquals(urlCatalogo, (fuente as FuenteImagenMascotaVisitada.Remota).url)
    }

    @Test
    fun b2_09_historialUsaUrlPersistidaSiCatalogoAunNoCargo() {
        val urlPersistida = "https://res.cloudinary.com/adoptme/image/upload/v1/copito.png"
        val fuente = resolverFuenteImagenMascotaVisitada(
            imageUrl = null,
            imagenResId = 0,
            especie = "Conejo",
            imageUrlPersistida = urlPersistida
        )
        assertTrue(fuente is FuenteImagenMascotaVisitada.Remota)
        assertEquals(urlPersistida, (fuente as FuenteImagenMascotaVisitada.Remota).url)
        assertEquals(R.drawable.conejo_icono, fuente.fallbackResId)
    }

    @Test
    fun b2_10_historialAntiguoSinUrlUsaPlaceholderGenericoNuncaFotoLocal() {
        val entidad = MascotaVisitadaEntity(
            correoUsuario = "usuario@adoptme.com",
            mascotaId = 99,
            nombre = "Mía",
            especie = "Gato",
            imagenResId = R.drawable.max,
            imageUrl = null
        )
        val petDesdeEntidad = entidad.toPet()
        assertEquals(R.drawable.gato_icono, petDesdeEntidad.image)

        val fuente = resolverFuenteImagenMascotaVisitada(
            imageUrl = null,
            imagenResId = R.drawable.max,
            especie = "Gato",
            imageUrlPersistida = null
        )
        assertTrue(fuente is FuenteImagenMascotaVisitada.Local)
        assertEquals(R.drawable.gato_icono, (fuente as FuenteImagenMascotaVisitada.Local).resId)
        assertNotEquals(R.drawable.max, fuente.resId)
    }

    @Test
    fun b2_11_mapaUsaLaMismaUrlYPlaceholderCanonica() {
        val mapaSrc = localizarArchivoFuente("src/main/java/com/example/adoptme/screens/MapaAdopcionesScreen.kt").readText()
        assertTrue(mapaSrc.contains("imageUrl = pet.imageUrl"))
        assertTrue(mapaSrc.contains("resolverImagenPlaceholderPorEspecie(pet.species)"))
        assertTrue(mapaSrc.contains("especie = pet.species"))
    }

    @Test
    fun b2_12_solicitudDelCentroUsaMascotaId() {
        val src = localizarArchivoFuente("src/main/java/com/example/adoptme/screens/SolicitudesCentroScreen.kt").readText()
        assertTrue(src.contains("solicitud.petId"))
        assertTrue(src.contains("it.id == solicitud.petId"))
        assertTrue(src.contains("resolverImagenPlaceholderPorEspecie(especieEfectiva)"))
        assertFalse(src.contains("R.drawable.gato_icono"))
    }

    @Test
    fun b2_13_perfilDelAdoptanteUsaMascotaId() {
        val perfilSrc = localizarArchivoFuente("src/main/java/com/example/adoptme/screens/PantallaPerfil.kt").readText()
        val principalSrc = localizarArchivoFuente("src/main/java/com/example/adoptme/screens/PantallaPrincipalAdoptante.kt").readText()
        assertTrue(perfilSrc.contains("mascotasCatalogo: List<Pet>"))
        assertTrue(perfilSrc.contains("it.id == solicitud.petId"))
        assertTrue(perfilSrc.contains("ImagenMascotaRemota("))
        assertTrue(principalSrc.contains("mascotasCatalogo = mascotas"))

        val req = AdoptionRequest(
            id = 1,
            petId = 50,
            petName = "Copito",
            petSpecies = "Conejo",
            applicantName = "Demo",
            phone = "999",
            email = "u@adoptme.com",
            address = "Lima",
            housingType = "Casa",
            timeAvailability = "Tarde",
            previousExperience = "Sí",
            reason = "Hola"
        )
        assertEquals(50, req.petId)
    }

    @Test
    fun b2_14_edicionRemotaActualizaTodasLasCopiasPorId() {
        val petOriginal = Pet(
            id = 48,
            name = "Rocky",
            species = "Perro",
            breed = "Labrador",
            age = "2 años",
            gender = "Macho",
            location = "SJL",
            status = "Disponible",
            description = "Original",
            image = R.drawable.perro_icono,
            imageUrl = "https://res.cloudinary.com/adoptme/image/upload/v1/rocky_v1.png",
            esRemota = true
        )
        val catalogo = mutableListOf(petOriginal)
        val publicadas = mutableListOf(petOriginal)
        val favoritas = mutableListOf(petOriginal)

        val nuevaUrl = "https://res.cloudinary.com/adoptme/image/upload/v2/rocky_v2.png"
        val petEditado = petOriginal.copy(imageUrl = nuevaUrl, description = "Actualizado")

        val seleccionada = sincronizarMascotaEnColecciones(
            mascotaActualizada = petEditado,
            mascotas = catalogo,
            mascotasPublicadas = publicadas,
            mascotasFavoritas = favoritas,
            mascotaSeleccionadaActual = petOriginal
        )

        assertEquals(nuevaUrl, catalogo[0].imageUrl)
        assertEquals(nuevaUrl, publicadas[0].imageUrl)
        assertEquals(nuevaUrl, favoritas[0].imageUrl)
        assertEquals(nuevaUrl, seleccionada?.imageUrl)
    }

    @Test
    fun b2_15_noExisteFallbackFijoRDrawableMaxParaCualquierEspecie() {
        val especies = listOf("Perro", "Gato", "Conejo", "Otro", "")
        especies.forEach { esp ->
            val resId = resolverFallbackImagenMascota(esp, R.drawable.max)
            assertNotEquals("No debe usar R.drawable.max para '$esp'", R.drawable.max, resId)
            assertTrue("Debe ser placeholder genérico para '$esp'", esPlaceholderGenericoMascota(resId))
        }
        assertNotEquals(R.drawable.max, resolverFallbackImagenMascota(null, R.drawable.max))
    }

    @Test
    fun b2_16_migracionRoom1a2EsNoDestructivaYConservaRegistros() {
        val dbSrc = localizarArchivoFuente("src/main/java/com/example/adoptme/database/AdoptMeDatabase.kt").readText()
        assertTrue(dbSrc.contains("version = 2"))
        assertTrue(dbSrc.contains("addMigrations(MIGRACION_1_2)"))
        assertFalse(dbSrc.contains("fallbackToDestructiveMigration"))

        val sqlEjecutado = mutableListOf<String>()
        val dbProxy = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                sqlEjecutado.add(args[0].toString())
            }
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        assertEquals(1, AdoptMeDatabase.MIGRACION_1_2.startVersion)
        assertEquals(2, AdoptMeDatabase.MIGRACION_1_2.endVersion)
        AdoptMeDatabase.MIGRACION_1_2.migrate(dbProxy)

        assertEquals(1, sqlEjecutado.size)
        assertEquals("ALTER TABLE mascotas_visitadas ADD COLUMN imageUrl TEXT", sqlEjecutado[0])
        assertFalse(sqlEjecutado.any { it.contains("DROP", ignoreCase = true) || it.contains("DELETE", ignoreCase = true) })
    }
}
