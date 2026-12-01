using System;
using System.IO;
using System.Linq;
using System.Security.Claims;
using System.Text;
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
    public class MascotasCentroCrudTests
    {
        private static AdoptMeDbContext CreateInMemoryContext(string dbName)
        {
            var options = new DbContextOptionsBuilder<AdoptMeDbContext>()
                .UseInMemoryDatabase(databaseName: $"{dbName}_{Guid.NewGuid():N}")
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
            var identity = new ClaimsIdentity(claims, "TestAuth");
            return new ControllerContext
            {
                HttpContext = new DefaultHttpContext { User = new ClaimsPrincipal(identity) }
            };
        }

        private static MascotasController CreateController(
            AdoptMeDbContext context,
            FakeImageStorageService? storage = null,
            int userId = 1,
            string correo = "centro@adoptme.pe",
            string rol = "Centro")
        {
            var authService = new CentroAuthorizationService(context);
            return new MascotasController(
                context,
                storage ?? new FakeImageStorageService(),
                authService,
                NullLogger<MascotasController>.Instance)
            {
                ControllerContext = CreateUserContext(userId, correo, rol)
            };
        }

        private static IFormFile CreateFakeFormFile(string fileName = "nueva.jpg")
        {
            var bytes = new byte[] { 0xFF, 0xD8, 0xFF, 0xE0, 0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01 };
            var stream = new MemoryStream(bytes);
            return new FormFile(stream, 0, bytes.Length, "imagen", fileName)
            {
                Headers = new HeaderDictionary(),
                ContentType = "image/jpeg"
            };
        }

        private static void SeedCentroYMascota(
            AdoptMeDbContext context,
            int usuarioId = 10,
            string correo = "centro1@adoptme.pe",
            int centroId = 100,
            string estadoCentro = "Aprobado",
            bool centroActivo = true,
            int mascotaId = 1000,
            string? creadoPorCorreo = null)
        {
            context.Usuarios.Add(new Usuario
            {
                Id = usuarioId,
                Nombre = $"Centro User {usuarioId}",
                Correo = correo,
                Rol = "Centro",
                PasswordHash = "hash"
            });

            context.Centros.Add(new Centro
            {
                Id = centroId,
                UsuarioId = usuarioId,
                Nombre = $"Centro {centroId}",
                Estado = estadoCentro,
                Activo = centroActivo
            });

            context.Mascotas.Add(new Mascota
            {
                Id = mascotaId,
                Name = "Rocky",
                Species = "Perro",
                Breed = "Mestizo",
                Age = "2 años",
                Gender = "Macho",
                Status = "Disponible",
                Description = "Amigable",
                Location = "Lima",
                Latitud = -12.0464,
                Longitud = -77.0428,
                CreadoPorCorreo = creadoPorCorreo ?? correo,
                CentroId = centroId,
                ImageUrl = "https://res.cloudinary.com/demo/image/upload/v1/adoptme/mascotas/rocky.jpg",
                ImagePublicId = "adoptme/mascotas/rocky"
            });
        }

        // Escenario 1: Centro propietario aprobado y activo puede editar su mascota (validando por CentroId aunque CreadoPorCorreo sea distinto)
        [Fact]
        public async Task Test01_CentroPropietarioAprobado_PuedeEditarSuMascotaPorCentroId()
        {
            using var context = CreateInMemoryContext(nameof(Test01_CentroPropietarioAprobado_PuedeEditarSuMascotaPorCentroId));
            SeedCentroYMascota(
                context,
                usuarioId: 10,
                correo: "nuevo_correo_centro@adoptme.pe",
                centroId: 100,
                mascotaId: 1000,
                creadoPorCorreo: "correo_anterior@adoptme.pe");
            await context.SaveChangesAsync();

            var controller = CreateController(context, userId: 10, correo: "nuevo_correo_centro@adoptme.pe", rol: "Centro");
            var payload = new Mascota
            {
                Name = "Rocky Actualizado",
                Species = "Perro",
                Breed = "Labrador",
                Age = "3 años",
                Gender = "Macho",
                Status = "En evaluación",
                Description = "Vacunado y cariñoso",
                Location = "Miraflores, Lima",
                Latitud = -12.1211,
                Longitud = -77.0297
            };

            var result = await controller.ActualizarMascota(1000, payload);
            var okResult = Assert.IsType<OkObjectResult>(result);
            var updated = Assert.IsType<Mascota>(okResult.Value);
            Assert.Equal("Rocky Actualizado", updated.Name);
            Assert.Equal("Miraflores, Lima", updated.Location);
            Assert.Equal("En evaluación", updated.Status);
        }

        // Escenario 2: Los cambios editados persisten en la base de datos y se devuelven en GET /api/Mascotas
        [Fact]
        public async Task Test02_EditarMascota_PersisteEnBaseDeDatosYSeReflejaEnCatalogo()
        {
            using var context = CreateInMemoryContext(nameof(Test02_EditarMascota_PersisteEnBaseDeDatosYSeReflejaEnCatalogo));
            SeedCentroYMascota(context);
            await context.SaveChangesAsync();

            var controller = CreateController(context, userId: 10, correo: "centro1@adoptme.pe", rol: "Centro");
            var payload = new Mascota
            {
                Name = "Rocky Jr",
                Species = "Perro",
                Breed = "Golden",
                Age = "1 año",
                Gender = "Macho",
                Status = "Disponible",
                Description = "Actualizado para catálogo",
                Location = "San Isidro, Lima"
            };

            var putResult = await controller.ActualizarMascota(1000, payload);
            Assert.IsType<OkObjectResult>(putResult);

            var getController = CreateController(context, userId: 99, correo: "adoptante@adoptme.pe", rol: "Adoptante");
            var listado = await getController.ObtenerMascotas();
            var mascotas = (listado.Value ?? ((listado.Result as OkObjectResult)?.Value as System.Collections.Generic.IEnumerable<Mascota>))!.ToList();

            var mascotaEnCatalogo = Assert.Single(mascotas);
            Assert.Equal("Rocky Jr", mascotaEnCatalogo.Name);
            Assert.Equal("Golden", mascotaEnCatalogo.Breed);
            Assert.Equal("San Isidro, Lima", mascotaEnCatalogo.Location);
            Assert.Equal("Actualizado para catálogo", mascotaEnCatalogo.Description);
        }

        // Escenario 3: Centro B no puede editar mascota de Centro A -> 403 Forbidden
        [Fact]
        public async Task Test03_OtroCentro_NoPuedeEditarMascotaDeOtroCentro_Devuelve403()
        {
            using var context = CreateInMemoryContext(nameof(Test03_OtroCentro_NoPuedeEditarMascotaDeOtroCentro_Devuelve403));
            SeedCentroYMascota(context, usuarioId: 10, correo: "centro1@adoptme.pe", centroId: 100, mascotaId: 1000);
            context.Usuarios.Add(new Usuario { Id = 20, Nombre = "Centro B", Correo = "centro2@adoptme.pe", Rol = "Centro", PasswordHash = "hash" });
            context.Centros.Add(new Centro { Id = 200, UsuarioId = 20, Nombre = "Centro B", Estado = "Aprobado", Activo = true });
            await context.SaveChangesAsync();

            var controller = CreateController(context, userId: 20, correo: "centro2@adoptme.pe", rol: "Centro");
            var result = await controller.ActualizarMascota(1000, new Mascota { Name = "Intruso" });

            var objectResult = Assert.IsType<ObjectResult>(result);
            Assert.Equal(StatusCodes.Status403Forbidden, objectResult.StatusCode);

            var mascotaBd = await context.Mascotas.FindAsync(1000);
            Assert.Equal("Rocky", mascotaBd!.Name);
        }

        // Escenario 4: Centro B no puede eliminar mascota de Centro A -> 403 Forbidden
        [Fact]
        public async Task Test04_OtroCentro_NoPuedeEliminarMascotaDeOtroCentro_Devuelve403()
        {
            using var context = CreateInMemoryContext(nameof(Test04_OtroCentro_NoPuedeEliminarMascotaDeOtroCentro_Devuelve403));
            SeedCentroYMascota(context, usuarioId: 10, correo: "centro1@adoptme.pe", centroId: 100, mascotaId: 1000);
            context.Usuarios.Add(new Usuario { Id = 20, Nombre = "Centro B", Correo = "centro2@adoptme.pe", Rol = "Centro", PasswordHash = "hash" });
            context.Centros.Add(new Centro { Id = 200, UsuarioId = 20, Nombre = "Centro B", Estado = "Aprobado", Activo = true });
            await context.SaveChangesAsync();

            var controller = CreateController(context, userId: 20, correo: "centro2@adoptme.pe", rol: "Centro");
            var result = await controller.EliminarMascota(1000);

            var objectResult = Assert.IsType<ObjectResult>(result);
            Assert.Equal(StatusCodes.Status403Forbidden, objectResult.StatusCode);
            Assert.NotNull(await context.Mascotas.FindAsync(1000));
        }

        // Escenario 5: Centro suspendido, pendiente, rechazado o inactivo no puede editar ni eliminar
        [Theory]
        [InlineData("Suspendido", true)]
        [InlineData("Pendiente", true)]
        [InlineData("Rechazado", true)]
        [InlineData("Aprobado", false)]
        public async Task Test05_CentroNoOperativo_NoPuedeEditarNiEliminar(string estado, bool activo)
        {
            using var context = CreateInMemoryContext($"{nameof(Test05_CentroNoOperativo_NoPuedeEditarNiEliminar)}_{estado}_{activo}");
            SeedCentroYMascota(context, estadoCentro: estado, centroActivo: activo);
            await context.SaveChangesAsync();

            var controller = CreateController(context, userId: 10, correo: "centro1@adoptme.pe", rol: "Centro");

            var editResult = await controller.ActualizarMascota(1000, new Mascota { Name = "Bloqueado" });
            var editStatus = Assert.IsType<ObjectResult>(editResult);
            Assert.Equal(StatusCodes.Status403Forbidden, editStatus.StatusCode);

            var deleteResult = await controller.EliminarMascota(1000);
            var deleteStatus = Assert.IsType<ObjectResult>(deleteResult);
            Assert.Equal(StatusCodes.Status403Forbidden, deleteStatus.StatusCode);

            var mascotaBd = await context.Mascotas.FindAsync(1000);
            Assert.Equal("Rocky", mascotaBd!.Name);
        }

        // Escenario 6: Centro sin registro Centro vinculado no puede editar ni eliminar -> 403
        [Fact]
        public async Task Test06_CentroSinRegistroVinculado_Devuelve403()
        {
            using var context = CreateInMemoryContext(nameof(Test06_CentroSinRegistroVinculado_Devuelve403));
            context.Usuarios.Add(new Usuario { Id = 15, Nombre = "Sin Centro", Correo = "sincentro@adoptme.pe", Rol = "Centro", PasswordHash = "hash" });
            context.Mascotas.Add(new Mascota
            {
                Id = 1001,
                Name = "Luna",
                Species = "Gato",
                CreadoPorCorreo = "sincentro@adoptme.pe",
                CentroId = 999
            });
            await context.SaveChangesAsync();

            var controller = CreateController(context, userId: 15, correo: "sincentro@adoptme.pe", rol: "Centro");

            var editResult = await controller.ActualizarMascota(1001, new Mascota { Name = "Luna 2" });
            var editObj = Assert.IsType<ObjectResult>(editResult);
            Assert.Equal(StatusCodes.Status403Forbidden, editObj.StatusCode);

            var deleteResult = await controller.EliminarMascota(1001);
            var deleteObj = Assert.IsType<ObjectResult>(deleteResult);
            Assert.Equal(StatusCodes.Status403Forbidden, deleteObj.StatusCode);
        }

        // Escenario 7: PUT /api/Mascotas/{id} no permite cambiar CentroId, CreadoPorCorreo, ImagePublicId ni Id
        [Fact]
        public async Task Test07_PutNoPermiteModificarCentroIdNiCreadoPorCorreoNiImagePublicId()
        {
            using var context = CreateInMemoryContext(nameof(Test07_PutNoPermiteModificarCentroIdNiCreadoPorCorreoNiImagePublicId));
            SeedCentroYMascota(context);
            await context.SaveChangesAsync();

            var fechaOriginal = (await context.Mascotas.FindAsync(1000))!.FechaCreacion;
            var controller = CreateController(context, userId: 10, correo: "centro1@adoptme.pe", rol: "Centro");
            var payload = new Mascota
            {
                Id = 9999,
                CentroId = 777,
                CreadoPorCorreo = "atacante@adoptme.pe",
                ImagePublicId = "hacked/public/id",
                FechaCreacion = DateTime.UtcNow.AddYears(-10),
                Name = "Rocky Seguro"
            };

            var result = await controller.ActualizarMascota(1000, payload);
            Assert.IsType<OkObjectResult>(result);

            var mascotaBd = await context.Mascotas.FindAsync(1000);
            Assert.NotNull(mascotaBd);
            Assert.Equal(1000, mascotaBd!.Id);
            Assert.Equal(100, mascotaBd.CentroId);
            Assert.Equal("centro1@adoptme.pe", mascotaBd.CreadoPorCorreo);
            Assert.Equal("adoptme/mascotas/rocky", mascotaBd.ImagePublicId);
            Assert.Equal(fechaOriginal, mascotaBd.FechaCreacion);
            Assert.Equal("Rocky Seguro", mascotaBd.Name);
        }

        // Escenario 8: Administrador conserva capacidad de editar y eliminar cualquier mascota
        [Fact]
        public async Task Test08_AdminConservaAccesoParaEditarYEliminarCualquierMascota()
        {
            using var context = CreateInMemoryContext(nameof(Test08_AdminConservaAccesoParaEditarYEliminarCualquierMascota));
            SeedCentroYMascota(context);
            context.Usuarios.Add(new Usuario { Id = 1, Nombre = "Admin", Correo = "admin@adoptme.pe", Rol = "Administrador", PasswordHash = "hash" });
            await context.SaveChangesAsync();

            var adminController = CreateController(context, userId: 1, correo: "admin@adoptme.pe", rol: "Administrador");

            var editResult = await adminController.ActualizarMascota(1000, new Mascota { Name = "Editado por Admin" });
            var okResult = Assert.IsType<OkObjectResult>(editResult);
            Assert.Equal("Editado por Admin", Assert.IsType<Mascota>(okResult.Value).Name);

            var deleteResult = await adminController.EliminarMascota(1000);
            Assert.IsType<NoContentResult>(deleteResult);
            Assert.Null(await context.Mascotas.FindAsync(1000));
        }

        // Escenario 9: Adoptante no puede editar ni eliminar mascotas de otros usuarios o de un Centro -> 403
        [Fact]
        public async Task Test09_Adoptante_NoPuedeEditarNiEliminarMascotaDeCentro()
        {
            using var context = CreateInMemoryContext(nameof(Test09_Adoptante_NoPuedeEditarNiEliminarMascotaDeCentro));
            SeedCentroYMascota(context);
            context.Usuarios.Add(new Usuario { Id = 50, Nombre = "Adoptante", Correo = "adoptante@adoptme.pe", Rol = "Adoptante", PasswordHash = "hash" });
            await context.SaveChangesAsync();

            var controller = CreateController(context, userId: 50, correo: "adoptante@adoptme.pe", rol: "Adoptante");

            var editResult = await controller.ActualizarMascota(1000, new Mascota { Name = "Hack" });
            Assert.Equal(StatusCodes.Status403Forbidden, Assert.IsType<ObjectResult>(editResult).StatusCode);

            var deleteResult = await controller.EliminarMascota(1000);
            Assert.Equal(StatusCodes.Status403Forbidden, Assert.IsType<ObjectResult>(deleteResult).StatusCode);
        }

        // Escenario 10: Adoptante conserva compatibilidad para editar su propia publicación sin CentroId
        [Fact]
        public async Task Test10_Adoptante_ConservaCompatibilidadParaEditarSuPropiaMascotaSinCentro()
        {
            using var context = CreateInMemoryContext(nameof(Test10_Adoptante_ConservaCompatibilidadParaEditarSuPropiaMascotaSinCentro));
            context.Usuarios.Add(new Usuario { Id = 51, Nombre = "Adoptante Dueño", Correo = "adop_dueno@adoptme.pe", Rol = "Adoptante", PasswordHash = "hash" });
            context.Mascotas.Add(new Mascota
            {
                Id = 1002,
                Name = "Mishi",
                Species = "Gato",
                CreadoPorCorreo = "adop_dueno@adoptme.pe",
                CentroId = null
            });
            await context.SaveChangesAsync();

            var controller = CreateController(context, userId: 51, correo: "adop_dueno@adoptme.pe", rol: "Adoptante");
            var result = await controller.ActualizarMascota(1002, new Mascota { Name = "Mishi Editado" });

            var ok = Assert.IsType<OkObjectResult>(result);
            Assert.Equal("Mishi Editado", Assert.IsType<Mascota>(ok.Value).Name);
        }

        // Escenario 11: PUT /api/Mascotas/{id}/imagen aplica exactamente la misma autorización del Centro
        [Fact]
        public async Task Test11_ActualizarImagenMascota_AplicaAutorizacionCentro()
        {
            using var context = CreateInMemoryContext(nameof(Test11_ActualizarImagenMascota_AplicaAutorizacionCentro));
            SeedCentroYMascota(context, usuarioId: 10, correo: "centro1@adoptme.pe", centroId: 100, mascotaId: 1000);
            context.Usuarios.Add(new Usuario { Id = 20, Nombre = "Centro B", Correo = "centro2@adoptme.pe", Rol = "Centro", PasswordHash = "hash" });
            context.Centros.Add(new Centro { Id = 200, UsuarioId = 20, Nombre = "Centro B", Estado = "Aprobado", Activo = true });
            await context.SaveChangesAsync();

            var storage = new FakeImageStorageService();
            var otroCentro = CreateController(context, storage, userId: 20, correo: "centro2@adoptme.pe", rol: "Centro");
            var forbidden = await otroCentro.ActualizarImagenMascota(1000, CreateFakeFormFile());
            var forbiddenObj = Assert.IsType<ObjectResult>(forbidden.Result);
            Assert.Equal(StatusCodes.Status403Forbidden, forbiddenObj.StatusCode);
            Assert.Empty(storage.ImagenesSubidas);

            var propietario = CreateController(context, storage, userId: 10, correo: "centro1@adoptme.pe", rol: "Centro");
            var ok = await propietario.ActualizarImagenMascota(1000, CreateFakeFormFile());
            var okResult = Assert.IsType<OkObjectResult>(ok.Result);
            var mascotaActualizada = Assert.IsType<Mascota>(okResult.Value);
            Assert.NotEqual("adoptme/mascotas/rocky", mascotaActualizada.ImagePublicId);
            Assert.Single(storage.ImagenesSubidas);
        }

        // Escenario 12: Eliminar mascota sin solicitudes asociadas tiene éxito (204 NoContent) y desaparece de BD y GET
        [Fact]
        public async Task Test12_EliminarMascotaSinSolicitudes_EliminaYDesapareceDelCatalogo()
        {
            using var context = CreateInMemoryContext(nameof(Test12_EliminarMascotaSinSolicitudes_EliminaYDesapareceDelCatalogo));
            SeedCentroYMascota(context);
            await context.SaveChangesAsync();

            var storage = new FakeImageStorageService();
            var controller = CreateController(context, storage, userId: 10, correo: "centro1@adoptme.pe", rol: "Centro");

            var result = await controller.EliminarMascota(1000);
            Assert.IsType<NoContentResult>(result);
            Assert.Null(await context.Mascotas.FindAsync(1000));
            Assert.Contains("adoptme/mascotas/rocky", storage.ImagenesEliminadas);

            var listado = await controller.ObtenerMascotas();
            var mascotas = listado.Value ?? ((listado.Result as OkObjectResult)?.Value as System.Collections.Generic.IEnumerable<Mascota>);
            Assert.NotNull(mascotas);
            Assert.Empty(mascotas!);
        }

        // Escenario 13: Eliminar mascota con solicitudes asociadas devuelve 409 Conflict (sin HTTP 500)
        [Fact]
        public async Task Test13_EliminarMascotaConSolicitudes_Devuelve409Conflict()
        {
            using var context = CreateInMemoryContext(nameof(Test13_EliminarMascotaConSolicitudes_Devuelve409Conflict));
            SeedCentroYMascota(context);
            context.Solicitudes.Add(new SolicitudAdopcion
            {
                Id = 500,
                MascotaId = 1000,
                AdoptanteId = 50,
                PetName = "Rocky",
                ApplicantName = "Ana",
                Phone = "999888777",
                Email = "ana@adoptme.pe",
                Address = "Lima",
                HousingType = "Casa",
                Reason = "Quiero adoptar",
                Status = "Pendiente"
            });
            await context.SaveChangesAsync();

            var storage = new FakeImageStorageService();
            var controller = CreateController(context, storage, userId: 10, correo: "centro1@adoptme.pe", rol: "Centro");

            var result = await controller.EliminarMascota(1000);
            var conflict = Assert.IsType<ConflictObjectResult>(result);
            Assert.Equal(StatusCodes.Status409Conflict, conflict.StatusCode);
            Assert.Empty(storage.ImagenesEliminadas);
        }

        // Escenario 14: Mascota y solicitudes permanecen intactas cuando la eliminación es rechazada con 409
        [Fact]
        public async Task Test14_EliminarMascotaConSolicitudes_PreservaMascotaYSolicitudes()
        {
            using var context = CreateInMemoryContext(nameof(Test14_EliminarMascotaConSolicitudes_PreservaMascotaYSolicitudes));
            SeedCentroYMascota(context);
            context.Solicitudes.Add(new SolicitudAdopcion
            {
                Id = 501,
                MascotaId = 1000,
                AdoptanteId = 50,
                PetName = "Rocky",
                ApplicantName = "Luis",
                Phone = "999111222",
                Email = "luis@adoptme.pe",
                Address = "Surco, Lima",
                HousingType = "Departamento",
                Reason = "Hogar responsable",
                Status = "Pendiente"
            });
            await context.SaveChangesAsync();

            var controller = CreateController(context, userId: 10, correo: "centro1@adoptme.pe", rol: "Centro");
            var result = await controller.EliminarMascota(1000);

            Assert.IsType<ConflictObjectResult>(result);
            var mascotaBd = await context.Mascotas.FindAsync(1000);
            var solicitudBd = await context.Solicitudes.FindAsync(501);
            Assert.NotNull(mascotaBd);
            Assert.NotNull(solicitudBd);
            Assert.Equal("Rocky", mascotaBd!.Name);
            Assert.Equal("Pendiente", solicitudBd!.Status);
        }

        // Escenario 15: Mensaje de error del 409 es claro para usuario y no elimina en cascada
        [Fact]
        public async Task Test15_EliminarMascotaConSolicitudes_MensajeClaroYSinCascada()
        {
            using var context = CreateInMemoryContext(nameof(Test15_EliminarMascotaConSolicitudes_MensajeClaroYSinCascada));
            SeedCentroYMascota(context);
            context.Solicitudes.Add(new SolicitudAdopcion
            {
                Id = 502,
                MascotaId = 1000,
                AdoptanteId = 50,
                PetName = "Rocky",
                ApplicantName = "María",
                Phone = "999333444",
                Email = "maria@adoptme.pe",
                Address = "Miraflores",
                HousingType = "Casa",
                Reason = "Familia amante de mascotas",
                Status = "Aprobada"
            });
            await context.SaveChangesAsync();

            var controller = CreateController(context, userId: 10, correo: "centro1@adoptme.pe", rol: "Centro");
            var result = await controller.EliminarMascota(1000);

            var conflict = Assert.IsType<ConflictObjectResult>(result);
            var prop = conflict.Value?.GetType().GetProperty("mensaje");
            var mensaje = prop?.GetValue(conflict.Value)?.ToString();
            Assert.Equal("No puedes eliminar una mascota que tiene solicitudes asociadas.", mensaje);
            Assert.Equal(1, await context.Solicitudes.CountAsync());
        }

        // Escenario 16: Respuesta consistente ante mascota inexistente (404) y validación parcial (400) sin cambios parciales
        [Fact]
        public async Task Test16_MascotaInexistenteOCoordenadasInvalidas_NoDejaCambiosParciales()
        {
            using var context = CreateInMemoryContext(nameof(Test16_MascotaInexistenteOCoordenadasInvalidas_NoDejaCambiosParciales));
            SeedCentroYMascota(context);
            await context.SaveChangesAsync();

            var controller = CreateController(context, userId: 10, correo: "centro1@adoptme.pe", rol: "Centro");

            var notFoundEdit = await controller.ActualizarMascota(99999, new Mascota { Name = "No existe" });
            Assert.IsType<NotFoundObjectResult>(notFoundEdit);

            var notFoundDelete = await controller.EliminarMascota(99999);
            Assert.IsType<NotFoundObjectResult>(notFoundDelete);

            var badCoords = await controller.ActualizarMascota(1000, new Mascota
            {
                Name = "Nombre que no debe guardarse",
                Latitud = 123.45,
                Longitud = -77.04
            });
            Assert.IsType<BadRequestObjectResult>(badCoords);

            var mascotaBd = await context.Mascotas.FindAsync(1000);
            Assert.Equal("Rocky", mascotaBd!.Name);
            Assert.Equal(-12.0464, mascotaBd.Latitud);
        }
    }
}
