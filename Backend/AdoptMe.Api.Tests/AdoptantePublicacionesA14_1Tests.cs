using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Security.Claims;
using System.Text.Json;
using System.Threading.Tasks;
using AdoptMe.Api.Controllers;
using AdoptMe.Api.Data;
using AdoptMe.Api.Models;
using AdoptMe.Api.Services;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Logging.Abstractions;
using Xunit;

namespace AdoptMe.Api.Tests
{
    public class AdoptantePublicacionesA14_1Tests
    {
        private static AdoptMeDbContext CreateContext(string prefix)
        {
            var options = new DbContextOptionsBuilder<AdoptMeDbContext>()
                .UseInMemoryDatabase($"{prefix}_{Guid.NewGuid():N}")
                .Options;
            return new AdoptMeDbContext(options);
        }

        private static ControllerContext CreateUserContext(int userId, string correo, string rol)
        {
            var claims = new[]
            {
                new Claim(ClaimTypes.NameIdentifier, userId.ToString()),
                new Claim(ClaimTypes.Email, correo),
                new Claim(ClaimTypes.Role, rol)
            };
            return new ControllerContext
            {
                HttpContext = new DefaultHttpContext { User = new ClaimsPrincipal(new ClaimsIdentity(claims, "TestAuth")) }
            };
        }

        private static MascotasController CreateController(
            AdoptMeDbContext context,
            int userId = 50,
            string correo = "adoptante1@adoptme.pe",
            string rol = "Adoptante",
            FakeImageStorageService? storage = null)
        {
            return new MascotasController(
                context,
                storage ?? new FakeImageStorageService(),
                new CentroAuthorizationService(context),
                NullLogger<MascotasController>.Instance)
            {
                ControllerContext = CreateUserContext(userId, correo, rol)
            };
        }

        private static IFormFile CreateValidJpeg(string fileName = "pet.jpg")
        {
            var bytes = new byte[] { 0xFF, 0xD8, 0xFF, 0xE0, 0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01 };
            var stream = new MemoryStream(bytes);
            return new FormFile(stream, 0, bytes.Length, "Imagen", fileName)
            {
                Headers = new HeaderDictionary(),
                ContentType = "image/jpeg"
            };
        }

        // 1. Adoptante crea mascota sin imagen
        [Fact]
        public async Task Test01_Adoptante_CreaMascotaSinImagen()
        {
            using var context = CreateContext(nameof(Test01_Adoptante_CreaMascotaSinImagen));
            var ctrl = CreateController(context);

            var res = await ctrl.CrearMascota(new Mascota { Name = "Boby", Species = "Perro", Location = "Lima" });
            var created = Assert.IsType<CreatedAtActionResult>(res.Result);
            var mascota = Assert.IsType<Mascota>(created.Value);
            Assert.Equal("Boby", mascota.Name);
            Assert.Null(mascota.CentroId);
        }

        // 2. Adoptante crea mascota con imagen
        [Fact]
        public async Task Test02_Adoptante_CreaMascotaConImagen()
        {
            using var context = CreateContext(nameof(Test02_Adoptante_CreaMascotaConImagen));
            var storage = new FakeImageStorageService();
            var ctrl = CreateController(context, storage: storage);

            var res = await ctrl.CrearMascotaConImagen(new CrearMascotaMultipartDto
            {
                Name = "Mishi",
                Species = "Gato",
                Location = "Miraflores",
                Imagen = CreateValidJpeg()
            });

            var created = Assert.IsType<CreatedAtActionResult>(res.Result);
            var mascota = Assert.IsType<Mascota>(created.Value);
            Assert.NotNull(mascota.ImageUrl);
            Assert.Single(storage.ImagenesSubidas);
            Assert.Null(mascota.CentroId);
        }

        // 3. CentroId queda null
        [Fact]
        public async Task Test03_Adoptante_CentroIdQuedaNull()
        {
            using var context = CreateContext(nameof(Test03_Adoptante_CentroIdQuedaNull));
            var ctrl = CreateController(context);

            var res = await ctrl.CrearMascotaConImagen(new CrearMascotaMultipartDto
            {
                Name = "Pipo",
                Species = "Perro",
                CentroId = 777
            });

            var created = Assert.IsType<CreatedAtActionResult>(res.Result);
            Assert.Null(Assert.IsType<Mascota>(created.Value).CentroId);
        }

        // 4. CreadoPorCorreo proviene del JWT
        [Fact]
        public async Task Test04_Adoptante_CreadoPorCorreoProvieneDelJwt()
        {
            using var context = CreateContext(nameof(Test04_Adoptante_CreadoPorCorreoProvieneDelJwt));
            var ctrl = CreateController(context, correo: "JWT_Real@AdoptMe.pe");

            var res = await ctrl.CrearMascota(new Mascota { Name = "Lulu", Species = "Gato" });
            var created = Assert.IsType<CreatedAtActionResult>(res.Result);
            Assert.Equal("jwt_real@adoptme.pe", Assert.IsType<Mascota>(created.Value).CreadoPorCorreo);
        }

        // 5. Body no puede suplantar otro correo
        [Fact]
        public async Task Test05_Adoptante_BodyNoPuedeSuplantarOtroCorreo()
        {
            using var context = CreateContext(nameof(Test05_Adoptante_BodyNoPuedeSuplantarOtroCorreo));
            var ctrl = CreateController(context, correo: "real@adoptme.pe");

            var res = await ctrl.CrearMascota(new Mascota
            {
                Name = "Lulu",
                Species = "Gato",
                CreadoPorCorreo = "victima@adoptme.pe"
            });

            var created = Assert.IsType<CreatedAtActionResult>(res.Result);
            Assert.Equal("real@adoptme.pe", Assert.IsType<Mascota>(created.Value).CreadoPorCorreo);
        }

        // 6. Body no puede forzar CentroId
        [Fact]
        public async Task Test06_Adoptante_BodyNoPuedeForzarCentroId()
        {
            using var context = CreateContext(nameof(Test06_Adoptante_BodyNoPuedeForzarCentroId));
            context.Centros.Add(new Centro { Id = 10, Nombre = "Centro Existente", Estado = "Aprobado", Activo = true });
            await context.SaveChangesAsync();

            var ctrl = CreateController(context);
            var res = await ctrl.CrearMascota(new Mascota { Name = "Toby", Species = "Perro", CentroId = 10 });

            var created = Assert.IsType<CreatedAtActionResult>(res.Result);
            Assert.Null(Assert.IsType<Mascota>(created.Value).CentroId);
        }

        // 7. Publicación aparece en catálogo público
        [Fact]
        public async Task Test07_PublicacionPersonal_ApareceEnCatalogoPublico()
        {
            using var context = CreateContext(nameof(Test07_PublicacionPersonal_ApareceEnCatalogoPublico));
            var ctrl = CreateController(context);
            await ctrl.CrearMascota(new Mascota { Name = "Nube", Species = "Conejo", Location = "Surco" });

            var anonCtrl = new MascotasController(context, new FakeImageStorageService(), new CentroAuthorizationService(context), NullLogger<MascotasController>.Instance)
            {
                ControllerContext = new ControllerContext { HttpContext = new DefaultHttpContext() }
            };
            var lista = (await anonCtrl.ObtenerMascotas()).Value!.ToList();
            var item = Assert.Single(lista);
            Assert.Equal("Nube", item.Name);
            Assert.Null(item.CentroId);
        }

        // 8. Adoptante obtiene solo sus publicaciones
        [Fact]
        public async Task Test08_Adoptante_ObtieneSoloSusPublicaciones()
        {
            using var context = CreateContext(nameof(Test08_Adoptante_ObtieneSoloSusPublicaciones));
            context.Mascotas.AddRange(
                new Mascota { Id = 1, Name = "Mia", Species = "Gato", CentroId = null, CreadoPorCorreo = "adoptante1@adoptme.pe" },
                new Mascota { Id = 2, Name = "Ajena", Species = "Perro", CentroId = null, CreadoPorCorreo = "adoptante2@adoptme.pe" },
                new Mascota { Id = 3, Name = "DeCentro", Species = "Perro", CentroId = 5, CreadoPorCorreo = "adoptante1@adoptme.pe" }
            );
            await context.SaveChangesAsync();

            var ctrl = CreateController(context, correo: "adoptante1@adoptme.pe", rol: "Adoptante");
            var res = (await ctrl.ObtenerMisPublicaciones()).Value!.ToList();
            var unica = Assert.Single(res);
            Assert.Equal(1, unica.Id);
            Assert.Equal("Mia", unica.Name);
        }

        // 9. Adoptante edita su mascota
        [Fact]
        public async Task Test09_Adoptante_EditaSuMascota()
        {
            using var context = CreateContext(nameof(Test09_Adoptante_EditaSuMascota));
            context.Mascotas.Add(new Mascota { Id = 1, Name = "Max", Species = "Perro", CentroId = null, CreadoPorCorreo = "adoptante1@adoptme.pe" });
            await context.SaveChangesAsync();

            var ctrl = CreateController(context);
            var res = await ctrl.ActualizarMascota(1, new ActualizarMascotaDto { Name = "Max Editado", Location = "San Borja" });

            var ok = Assert.IsType<OkObjectResult>(res);
            var dto = Assert.IsType<MascotaPublicaDto>(ok.Value);
            Assert.Equal("Max Editado", dto.Name);
            Assert.Equal("San Borja", dto.Location);
        }

        // 10. Adoptante reemplaza su imagen propia
        [Fact]
        public async Task Test10_Adoptante_ReemplazaSuImagenPropia()
        {
            using var context = CreateContext(nameof(Test10_Adoptante_ReemplazaSuImagenPropia));
            context.Mascotas.Add(new Mascota
            {
                Id = 1,
                Name = "Max",
                Species = "Perro",
                CentroId = null,
                CreadoPorCorreo = "adoptante1@adoptme.pe",
                ImagePublicId = "adoptme/mascotas/antigua"
            });
            await context.SaveChangesAsync();

            var storage = new FakeImageStorageService();
            var ctrl = CreateController(context, storage: storage);
            var res = await ctrl.ActualizarImagenMascota(1, CreateValidJpeg("nueva.jpg"));

            Assert.IsType<OkObjectResult>(res.Result);
            Assert.Single(storage.ImagenesSubidas);
            Assert.Contains("adoptme/mascotas/antigua", storage.ImagenesEliminadas);
        }

        // 11. Adoptante elimina mascota sin solicitudes
        [Fact]
        public async Task Test11_Adoptante_EliminaMascotaSinSolicitudes()
        {
            using var context = CreateContext(nameof(Test11_Adoptante_EliminaMascotaSinSolicitudes));
            context.Mascotas.Add(new Mascota { Id = 1, Name = "Max", Species = "Perro", CentroId = null, CreadoPorCorreo = "adoptante1@adoptme.pe" });
            await context.SaveChangesAsync();

            var ctrl = CreateController(context);
            var res = await ctrl.EliminarMascota(1);
            Assert.IsType<NoContentResult>(res);
            Assert.Null(await context.Mascotas.FindAsync(1));
        }

        // 12. Adoptante recibe 409 con solicitudes
        [Fact]
        public async Task Test12_Adoptante_Recibe409ConSolicitudes()
        {
            using var context = CreateContext(nameof(Test12_Adoptante_Recibe409ConSolicitudes));
            context.Mascotas.Add(new Mascota { Id = 1, Name = "Max", Species = "Perro", CentroId = null, CreadoPorCorreo = "adoptante1@adoptme.pe" });
            context.Solicitudes.Add(new SolicitudAdopcion { Id = 10, MascotaId = 1, AdoptanteId = 99, PetName = "Max", ApplicantName = "Ana", Phone = "999", Email = "a@a.pe", Address = "Lima", HousingType = "Casa", Reason = "Amor" });
            await context.SaveChangesAsync();

            var ctrl = CreateController(context);
            var res = await ctrl.EliminarMascota(1);
            Assert.IsType<ConflictObjectResult>(res);
            Assert.NotNull(await context.Mascotas.FindAsync(1));
        }

        // 13. Adoptante no gestiona mascota de Centro
        [Fact]
        public async Task Test13_Adoptante_NoGestionaMascotaDeCentro()
        {
            using var context = CreateContext(nameof(Test13_Adoptante_NoGestionaMascotaDeCentro));
            context.Mascotas.Add(new Mascota { Id = 1, Name = "Max", Species = "Perro", CentroId = 5, CreadoPorCorreo = "adoptante1@adoptme.pe" });
            await context.SaveChangesAsync();

            var ctrl = CreateController(context);
            Assert.Equal(403, Assert.IsType<ObjectResult>(await ctrl.ActualizarMascota(1, new ActualizarMascotaDto { Name = "Hack" })).StatusCode);
            Assert.Equal(403, Assert.IsType<ObjectResult>(await ctrl.EliminarMascota(1)).StatusCode);
        }

        // 14. Adoptante no gestiona mascota de otro Adoptante
        [Fact]
        public async Task Test14_Adoptante_NoGestionaMascotaDeOtroAdoptante()
        {
            using var context = CreateContext(nameof(Test14_Adoptante_NoGestionaMascotaDeOtroAdoptante));
            context.Mascotas.Add(new Mascota { Id = 1, Name = "Max", Species = "Perro", CentroId = null, CreadoPorCorreo = "otro@adoptme.pe" });
            await context.SaveChangesAsync();

            var ctrl = CreateController(context, correo: "adoptante1@adoptme.pe");
            Assert.Equal(403, Assert.IsType<ObjectResult>(await ctrl.ActualizarMascota(1, new ActualizarMascotaDto { Name = "Hack" })).StatusCode);
            Assert.Equal(403, Assert.IsType<ObjectResult>((await ctrl.ActualizarImagenMascota(1, CreateValidJpeg())).Result).StatusCode);
            Assert.Equal(403, Assert.IsType<ObjectResult>(await ctrl.EliminarMascota(1)).StatusCode);
        }

        // 15. Centro no gestiona publicación personal
        [Fact]
        public async Task Test15_Centro_NoGestionaPublicacionPersonal()
        {
            using var context = CreateContext(nameof(Test15_Centro_NoGestionaPublicacionPersonal));
            context.Usuarios.Add(new Usuario { Id = 10, Nombre = "Centro", Correo = "c@adoptme.pe", Rol = "Centro", PasswordHash = "h" });
            context.Centros.Add(new Centro { Id = 5, UsuarioId = 10, Nombre = "C5", Estado = "Aprobado", Activo = true });
            context.Mascotas.Add(new Mascota { Id = 1, Name = "Personal", Species = "Gato", CentroId = null, CreadoPorCorreo = "c@adoptme.pe" });
            await context.SaveChangesAsync();

            var ctrl = CreateController(context, userId: 10, correo: "c@adoptme.pe", rol: "Centro");
            Assert.Equal(403, Assert.IsType<ObjectResult>(await ctrl.ActualizarMascota(1, new ActualizarMascotaDto { Name = "Hack" })).StatusCode);
            Assert.Equal(403, Assert.IsType<ObjectResult>(await ctrl.EliminarMascota(1)).StatusCode);
        }

        // 16. Centro conserva su flujo institucional
        [Fact]
        public async Task Test16_Centro_ConservaFlujoInstitucional()
        {
            using var context = CreateContext(nameof(Test16_Centro_ConservaFlujoInstitucional));
            context.Usuarios.Add(new Usuario { Id = 10, Nombre = "Centro", Correo = "c@adoptme.pe", Rol = "Centro", PasswordHash = "h" });
            context.Centros.Add(new Centro { Id = 5, UsuarioId = 10, Nombre = "C5", Estado = "Aprobado", Activo = true });
            await context.SaveChangesAsync();

            var ctrl = CreateController(context, userId: 10, correo: "c@adoptme.pe", rol: "Centro");
            var res = await ctrl.CrearMascota(new Mascota { Name = "Institucional", Species = "Perro", CentroId = null });

            var created = Assert.IsType<CreatedAtActionResult>(res.Result);
            Assert.Equal(5, Assert.IsType<Mascota>(created.Value).CentroId);
        }

        // 17. Centro obtiene solo publicaciones de su Centro
        [Fact]
        public async Task Test17_Centro_ObtieneSoloPublicacionesDeSuCentro()
        {
            using var context = CreateContext(nameof(Test17_Centro_ObtieneSoloPublicacionesDeSuCentro));
            context.Usuarios.Add(new Usuario { Id = 10, Nombre = "Centro", Correo = "c@adoptme.pe", Rol = "Centro", PasswordHash = "h" });
            context.Centros.Add(new Centro { Id = 5, UsuarioId = 10, Nombre = "C5", Estado = "Aprobado", Activo = true });
            context.Mascotas.AddRange(
                new Mascota { Id = 1, Name = "DelCentro5", Species = "Perro", CentroId = 5, CreadoPorCorreo = "c@adoptme.pe" },
                new Mascota { Id = 2, Name = "Personal", Species = "Gato", CentroId = null, CreadoPorCorreo = "c@adoptme.pe" },
                new Mascota { Id = 3, Name = "OtroCentro", Species = "Perro", CentroId = 9, CreadoPorCorreo = "otro@adoptme.pe" }
            );
            await context.SaveChangesAsync();

            var ctrl = CreateController(context, userId: 10, correo: "c@adoptme.pe", rol: "Centro");
            var res = (await ctrl.ObtenerMisPublicaciones()).Value!.ToList();
            var unica = Assert.Single(res);
            Assert.Equal(1, unica.Id);
            Assert.Equal(5, unica.CentroId);
        }

        // 18. DTO protegido no expone información innecesaria
        [Fact]
        public async Task Test18_MisPublicaciones_DtoNoExponeCorreoNiImagePublicId()
        {
            using var context = CreateContext(nameof(Test18_MisPublicaciones_DtoNoExponeCorreoNiImagePublicId));
            context.Mascotas.Add(new Mascota
            {
                Id = 1,
                Name = "Kira",
                Species = "Perro",
                CentroId = null,
                CreadoPorCorreo = "adoptante1@adoptme.pe",
                ImagePublicId = "adoptme/mascotas/secreto"
            });
            await context.SaveChangesAsync();

            var ctrl = CreateController(context);
            var lista = (await ctrl.ObtenerMisPublicaciones()).Value!.ToList();
            var dto = Assert.Single(lista);

            string json = JsonSerializer.Serialize(dto);
            Assert.DoesNotContain("adoptante1@adoptme.pe", json, StringComparison.OrdinalIgnoreCase);
            Assert.DoesNotContain("secreto", json, StringComparison.OrdinalIgnoreCase);
            Assert.DoesNotContain("CreadoPorCorreo", json, StringComparison.OrdinalIgnoreCase);
            Assert.DoesNotContain("ImagePublicId", json, StringComparison.OrdinalIgnoreCase);
        }
    }
}
