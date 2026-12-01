using System;
using System.Collections.Generic;
using System.Linq;
using System.Security.Claims;
using System.Text.Json;
using System.Threading;
using System.Threading.Tasks;
using AdoptMe.Api.Controllers;
using AdoptMe.Api.Data;
using AdoptMe.Api.Models;
using AdoptMe.Api.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging.Abstractions;
using Xunit;

namespace AdoptMe.Api.Tests
{
    public class BackendHallazgosCriticosA11Tests
    {
        private sealed class SimulatedConflictDbContext : AdoptMeDbContext
        {
            private readonly string _errorMessage;

            public SimulatedConflictDbContext(DbContextOptions<AdoptMeDbContext> options, string errorMessage)
                : base(options)
            {
                _errorMessage = errorMessage;
            }

            public override Task<int> SaveChangesAsync(CancellationToken cancellationToken = default)
            {
                throw new DbUpdateException("Error simulado", new Exception(_errorMessage));
            }
        }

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

        private static ControllerContext CreateAnonymousContext()
        {
            return new ControllerContext
            {
                HttpContext = new DefaultHttpContext { User = new ClaimsPrincipal(new ClaimsIdentity()) }
            };
        }

        private static MascotasController CreateMascotasController(AdoptMeDbContext context, ControllerContext? ctx = null)
        {
            return new MascotasController(
                context,
                new FakeImageStorageService(),
                new CentroAuthorizationService(context),
                NullLogger<MascotasController>.Instance)
            {
                ControllerContext = ctx ?? CreateAnonymousContext()
            };
        }

        // ==================== PASO 2 (H-01): LIMPIEZA DE SUSPENSIÓN ====================

        [Fact]
        public async Task H01_01_ReactivarCentro_LimpiaLosTresCamposDeSuspension()
        {
            using var context = CreateContext(nameof(H01_01_ReactivarCentro_LimpiaLosTresCamposDeSuspension));
            context.Centros.Add(new Centro
            {
                Id = 1,
                Nombre = "Centro A",
                Estado = "Aprobado",
                Activo = false,
                MotivoSuspension = "Incumplimiento temporal",
                FechaSuspension = DateTime.UtcNow.AddDays(-3),
                SuspendidoPorAdminId = 99
            });
            await context.SaveChangesAsync();

            var controller = new AdminCentrosController(context, NullLogger<AdminCentrosController>.Instance)
            {
                ControllerContext = CreateUserContext(99, "admin@adoptme.pe", "Admin")
            };

            var result = await controller.ReactivarCentro(1);
            Assert.IsType<OkObjectResult>(result);

            var centro = await context.Centros.FindAsync(1);
            Assert.True(centro!.Activo);
            Assert.Null(centro.MotivoSuspension);
            Assert.Null(centro.FechaSuspension);
            Assert.Null(centro.SuspendidoPorAdminId);
        }

        [Fact]
        public async Task H01_02_AprobarApelacion_LimpiaLosTresCamposDeSuspension()
        {
            using var context = CreateContext(nameof(H01_02_AprobarApelacion_LimpiaLosTresCamposDeSuspension));
            context.Centros.Add(new Centro
            {
                Id = 2,
                Nombre = "Centro B",
                Estado = "Aprobado",
                Activo = false,
                MotivoSuspension = "Documentación pendiente",
                FechaSuspension = DateTime.UtcNow.AddDays(-4),
                SuspendidoPorAdminId = 88
            });
            context.CentrosApelaciones.Add(new CentroApelacion
            {
                Id = 10,
                CentroId = 2,
                MotivoApelacion = "Ya subsanamos todos los documentos.",
                Estado = "Pendiente"
            });
            await context.SaveChangesAsync();

            var controller = new AdminCentrosController(context, NullLogger<AdminCentrosController>.Instance)
            {
                ControllerContext = CreateUserContext(88, "admin@adoptme.pe", "Administrador")
            };

            var result = await controller.AprobarApelacion(10);
            Assert.IsType<OkObjectResult>(result);

            var centro = await context.Centros.FindAsync(2);
            Assert.True(centro!.Activo);
            Assert.Null(centro.MotivoSuspension);
            Assert.Null(centro.FechaSuspension);
            Assert.Null(centro.SuspendidoPorAdminId);
        }

        [Fact]
        public async Task H01_03_CentroReactivado_PuedeEditarNombreYPasarAPendienteSinResiduos()
        {
            using var context = CreateContext(nameof(H01_03_CentroReactivado_PuedeEditarNombreYPasarAPendienteSinResiduos));
            context.Usuarios.Add(new Usuario { Id = 10, Nombre = "User", Correo = "centro@adoptme.pe", Rol = "Centro", PasswordHash = "h" });
            context.Centros.Add(new Centro
            {
                Id = 3,
                UsuarioId = 10,
                Nombre = "Centro Original",
                Direccion = "Av. Arequipa 100",
                Distrito = "Lima",
                Horario = "9-18",
                Telefono = "999888777",
                CorreoContacto = "contacto@centro.pe",
                Descripcion = "Desc",
                Latitud = -12.0464,
                Longitud = -77.0428,
                Estado = "Aprobado",
                Activo = false,
                MotivoSuspension = "Suspensión previa",
                FechaSuspension = DateTime.UtcNow.AddDays(-2),
                SuspendidoPorAdminId = 77
            });
            await context.SaveChangesAsync();

            var adminCtrl = new AdminCentrosController(context, NullLogger<AdminCentrosController>.Instance)
            {
                ControllerContext = CreateUserContext(77, "admin@adoptme.pe", "Admin")
            };
            Assert.IsType<OkObjectResult>(await adminCtrl.ReactivarCentro(3));

            var centrosCtrl = new CentrosController(context, new CentroAuthorizationService(context), new FakeImageStorageService(), NullLogger<CentrosController>.Instance)
            {
                ControllerContext = CreateUserContext(10, "centro@adoptme.pe", "Centro")
            };

            var editResult = await centrosCtrl.ActualizarMiCentro(new ActualizarMiCentroDto
            {
                Nombre = "Centro Nuevo Nombre",
                Direccion = "Av. Arequipa 100",
                Distrito = "Lima",
                Horario = "9-18",
                Telefono = "999888777",
                CorreoContacto = "contacto@centro.pe",
                Descripcion = "Desc",
                Latitud = -12.0464,
                Longitud = -77.0428
            });
            Assert.IsType<OkObjectResult>(editResult.Result);

            var centroBd = await context.Centros.FindAsync(3);
            Assert.Equal("Pendiente", centroBd!.Estado);
            Assert.Null(centroBd.MotivoSuspension);
            Assert.Null(centroBd.FechaSuspension);
            Assert.Null(centroBd.SuspendidoPorAdminId);
        }

        [Fact]
        public async Task H01_04_CentroReactivado_PuedeCambiarUbicacionMas500mSinViolarConsistencia()
        {
            using var context = CreateContext(nameof(H01_04_CentroReactivado_PuedeCambiarUbicacionMas500mSinViolarConsistencia));
            context.Usuarios.Add(new Usuario { Id = 11, Nombre = "User", Correo = "centro2@adoptme.pe", Rol = "Centro", PasswordHash = "h" });
            context.Centros.Add(new Centro
            {
                Id = 4,
                UsuarioId = 11,
                Nombre = "Centro Sur",
                Direccion = "Lima",
                Distrito = "Lima",
                Horario = "9-18",
                Telefono = "999888777",
                CorreoContacto = "c@c.pe",
                Descripcion = "Desc",
                Latitud = -12.0464,
                Longitud = -77.0428,
                Estado = "Aprobado",
                Activo = false,
                MotivoSuspension = "Motivo",
                FechaSuspension = DateTime.UtcNow.AddDays(-1),
                SuspendidoPorAdminId = 1
            });
            await context.SaveChangesAsync();

            var adminCtrl = new AdminCentrosController(context, NullLogger<AdminCentrosController>.Instance)
            {
                ControllerContext = CreateUserContext(1, "admin@adoptme.pe", "Admin")
            };
            await adminCtrl.ReactivarCentro(4);

            var centrosCtrl = new CentrosController(context, new CentroAuthorizationService(context), new FakeImageStorageService(), NullLogger<CentrosController>.Instance)
            {
                ControllerContext = CreateUserContext(11, "centro2@adoptme.pe", "Centro")
            };

            var res = await centrosCtrl.ActualizarMiCentro(new ActualizarMiCentroDto
            {
                Nombre = "Centro Sur",
                Direccion = "Miraflores",
                Distrito = "Miraflores",
                Horario = "9-18",
                Telefono = "999888777",
                CorreoContacto = "c@c.pe",
                Descripcion = "Desc",
                Latitud = -12.1221,
                Longitud = -77.0305
            });
            Assert.IsType<OkObjectResult>(res.Result);

            var centroBd = await context.Centros.FindAsync(4);
            Assert.Equal("Pendiente", centroBd!.Estado);
            Assert.Null(centroBd.MotivoSuspension);
            Assert.Null(centroBd.FechaSuspension);
            Assert.Null(centroBd.SuspendidoPorAdminId);
        }

        [Fact]
        public async Task H01_05_ErrorAlGuardarAprobacionApelacion_NoDejaEstadoParcialEnBase()
        {
            string dbName = $"{nameof(H01_05_ErrorAlGuardarAprobacionApelacion_NoDejaEstadoParcialEnBase)}_{Guid.NewGuid():N}";
            var options = new DbContextOptionsBuilder<AdoptMeDbContext>().UseInMemoryDatabase(dbName).Options;

            using (var seedCtx = new AdoptMeDbContext(options))
            {
                seedCtx.Centros.Add(new Centro { Id = 5, Nombre = "Centro E", Estado = "Aprobado", Activo = false, MotivoSuspension = "M", FechaSuspension = DateTime.UtcNow, SuspendidoPorAdminId = 1 });
                seedCtx.CentrosApelaciones.Add(new CentroApelacion { Id = 50, CentroId = 5, MotivoApelacion = "Apelación válida", Estado = "Pendiente" });
                await seedCtx.SaveChangesAsync();
            }

            using (var failingCtx = new SimulatedConflictDbContext(options, "Fallo simulado de base de datos"))
            {
                var controller = new AdminCentrosController(failingCtx, NullLogger<AdminCentrosController>.Instance)
                {
                    ControllerContext = CreateUserContext(1, "admin@adoptme.pe", "Admin")
                };
                await Assert.ThrowsAsync<DbUpdateException>(() => controller.AprobarApelacion(50));
            }

            using (var verifyCtx = new AdoptMeDbContext(options))
            {
                var centro = await verifyCtx.Centros.FindAsync(5);
                var apelacion = await verifyCtx.CentrosApelaciones.FindAsync(50);
                Assert.False(centro!.Activo);
                Assert.Equal("M", centro.MotivoSuspension);
                Assert.Equal("Pendiente", apelacion!.Estado);
            }
        }

        // ==================== PASO 3 (H-02): CATÁLOGO PÚBLICO SEGURO ====================

        [Theory]
        [InlineData("Aprobado", true, true)]
        [InlineData("Aprobado", false, false)] // Suspendido / Inactivo
        [InlineData("Pendiente", true, false)]
        [InlineData("Rechazado", true, false)]
        public async Task H02_01_05_VisibilidadPublicaSegunEstadoCentro(string estado, bool activo, bool debeSerVisible)
        {
            using var context = CreateContext($"{nameof(H02_01_05_VisibilidadPublicaSegunEstadoCentro)}_{estado}_{activo}");
            context.Centros.Add(new Centro { Id = 1, Nombre = "Centro", Estado = estado, Activo = activo });
            context.Mascotas.Add(new Mascota
            {
                Id = 10,
                Name = "Toby",
                Species = "Perro",
                CentroId = 1,
                CreadoPorCorreo = "secreto@centro.pe",
                ImagePublicId = "adoptme/mascotas/privado"
            });
            await context.SaveChangesAsync();

            var controller = CreateMascotasController(context);
            var lista = (await controller.ObtenerMascotas()).Value!.ToList();
            var detalle = await controller.ObtenerPorId(10);

            if (debeSerVisible)
            {
                Assert.Single(lista);
                Assert.NotNull(detalle.Value);
            }
            else
            {
                Assert.Empty(lista);
                Assert.IsType<NotFoundObjectResult>(detalle.Result);
            }
        }

        [Fact]
        public async Task H02_06_08_DtoPublicoNoExponeCreadoPorCorreoNiImagePublicId()
        {
            using var context = CreateContext(nameof(H02_06_08_DtoPublicoNoExponeCreadoPorCorreoNiImagePublicId));
            context.Centros.Add(new Centro { Id = 1, Nombre = "Centro", Estado = "Aprobado", Activo = true });
            context.Mascotas.Add(new Mascota
            {
                Id = 10,
                Name = "Nina",
                Species = "Gato",
                CentroId = 1,
                CreadoPorCorreo = "privado@centro.pe",
                ImagePublicId = "adoptme/mascotas/nina_secret"
            });
            await context.SaveChangesAsync();

            var controller = CreateMascotasController(context);
            var lista = (await controller.ObtenerMascotas()).Value!.ToList();
            var dto = Assert.Single(lista);

            string json = JsonSerializer.Serialize(dto);
            Assert.DoesNotContain("CreadoPorCorreo", json, StringComparison.OrdinalIgnoreCase);
            Assert.DoesNotContain("ImagePublicId", json, StringComparison.OrdinalIgnoreCase);
            Assert.DoesNotContain("privado@centro.pe", json, StringComparison.OrdinalIgnoreCase);
            Assert.DoesNotContain("nina_secret", json, StringComparison.OrdinalIgnoreCase);
            Assert.Null(typeof(MascotaPublicaDto).GetProperty("CreadoPorCorreo"));
            Assert.Null(typeof(MascotaPublicaDto).GetProperty("ImagePublicId"));
        }

        [Fact]
        public async Task H02_09_10_AdminYCentroPropioConservanAccesoASusPublicaciones()
        {
            using var context = CreateContext(nameof(H02_09_10_AdminYCentroPropioConservanAccesoASusPublicaciones));
            context.Usuarios.Add(new Usuario { Id = 20, Nombre = "Centro", Correo = "c@adoptme.pe", Rol = "Centro", PasswordHash = "h" });
            context.Centros.Add(new Centro { Id = 2, UsuarioId = 20, Nombre = "Centro Suspendido", Estado = "Aprobado", Activo = false });
            context.Mascotas.Add(new Mascota { Id = 200, Name = "Oculta", Species = "Perro", CentroId = 2 });
            await context.SaveChangesAsync();

            var adminCtrl = CreateMascotasController(context, CreateUserContext(1, "admin@adoptme.pe", "Administrador"));
            Assert.Single((await adminCtrl.ObtenerMascotas()).Value!);
            Assert.NotNull((await adminCtrl.ObtenerPorId(200)).Value);

            var centroCtrl = CreateMascotasController(context, CreateUserContext(20, "c@adoptme.pe", "Centro"));
            Assert.Single((await centroCtrl.ObtenerMascotas()).Value!);
            Assert.NotNull((await centroCtrl.ObtenerPorId(200)).Value);
        }

        // ==================== PASO 4 (H-05): ROLES Y PROPIEDAD EN SOLICITUDES ====================

        [Theory]
        [InlineData("Admin")]
        [InlineData("Administrador")]
        public async Task H05_01_02_AdminYAdministradorAccedenASolicitud(string rolAdmin)
        {
            using var context = CreateContext($"{nameof(H05_01_02_AdminYAdministradorAccedenASolicitud)}_{rolAdmin}");
            context.Mascotas.Add(new Mascota { Id = 1, Name = "Max", Species = "Perro", CentroId = 10 });
            context.Solicitudes.Add(new SolicitudAdopcion { Id = 100, MascotaId = 1, AdoptanteId = 50, PetName = "Max", ApplicantName = "Ana", Phone = "999", Email = "ana@a.pe", Address = "Lima", HousingType = "Casa", Reason = "Amor" });
            await context.SaveChangesAsync();

            var ctrl = new SolicitudesController(context) { ControllerContext = CreateUserContext(1, "admin@a.pe", rolAdmin) };
            var res = await ctrl.ObtenerPorId(100);
            Assert.IsType<OkObjectResult>(res.Result);
        }

        [Fact]
        public async Task H05_03_08_PropiedadSolicitudesPorCentroIdYAdoptanteY404()
        {
            using var context = CreateContext(nameof(H05_03_08_PropiedadSolicitudesPorCentroIdYAdoptanteY404));
            context.Usuarios.Add(new Usuario { Id = 10, Nombre = "C1", Correo = "c1@a.pe", Rol = "Centro", PasswordHash = "h" });
            context.Usuarios.Add(new Usuario { Id = 20, Nombre = "C2", Correo = "c2@a.pe", Rol = "Centro", PasswordHash = "h" });
            context.Centros.Add(new Centro { Id = 100, UsuarioId = 10, Nombre = "C1", Estado = "Aprobado", Activo = true });
            context.Centros.Add(new Centro { Id = 200, UsuarioId = 20, Nombre = "C2", Estado = "Aprobado", Activo = true });
            context.Mascotas.Add(new Mascota { Id = 1, Name = "Max", Species = "Perro", CentroId = 100, CreadoPorCorreo = "otro_correo@a.pe" });
            context.Solicitudes.Add(new SolicitudAdopcion { Id = 500, MascotaId = 1, AdoptanteId = 50, PetName = "Max", ApplicantName = "Ana", Phone = "999", Email = "ana@a.pe", Address = "Lima", HousingType = "Casa", Reason = "Amor" });
            await context.SaveChangesAsync();

            // Centro dueño por CentroId accede
            var c1Ctrl = new SolicitudesController(context) { ControllerContext = CreateUserContext(10, "c1@a.pe", "Centro") };
            Assert.IsType<OkObjectResult>((await c1Ctrl.ObtenerPorId(500)).Result);

            // Centro ajeno recibe 403
            var c2Ctrl = new SolicitudesController(context) { ControllerContext = CreateUserContext(20, "c2@a.pe", "Centro") };
            Assert.Equal(403, Assert.IsType<ObjectResult>((await c2Ctrl.ObtenerPorId(500)).Result).StatusCode);

            // Adoptante propietario accede
            var adopCtrl = new SolicitudesController(context) { ControllerContext = CreateUserContext(50, "ana@a.pe", "Adoptante") };
            Assert.IsType<OkObjectResult>((await adopCtrl.ObtenerPorId(500)).Result);

            // Otro adoptante recibe 403
            var otroAdopCtrl = new SolicitudesController(context) { ControllerContext = CreateUserContext(51, "otro@a.pe", "Adoptante") };
            Assert.Equal(403, Assert.IsType<ObjectResult>((await otroAdopCtrl.ObtenerPorId(500)).Result).StatusCode);

            // Sin autenticación: [Authorize] presente
            var method = typeof(SolicitudesController).GetMethod(nameof(SolicitudesController.ObtenerPorId));
            Assert.NotNull(Attribute.GetCustomAttribute(method!, typeof(AuthorizeAttribute)));

            // Inexistente: 404
            Assert.IsType<NotFoundObjectResult>((await c1Ctrl.ObtenerPorId(99999)).Result);
        }

        // ==================== PASO 5 (H-06): DTO ACTUALIZACIÓN PARCIAL ====================

        [Fact]
        public async Task H06_01_07_ActualizacionParcialStatusYCamposProtegidos()
        {
            using var context = CreateContext(nameof(H06_01_07_ActualizacionParcialStatusYCamposProtegidos));
            context.Usuarios.Add(new Usuario { Id = 1, Nombre = "Admin", Correo = "admin@a.pe", Rol = "Administrador", PasswordHash = "h" });
            context.Mascotas.Add(new Mascota
            {
                Id = 1,
                Name = "Rocky",
                Species = "Perro",
                Breed = "Mestizo",
                Location = "Lima",
                Status = "Disponible",
                CentroId = 55,
                CreadoPorCorreo = "centro@a.pe",
                ImagePublicId = "adoptme/mascotas/rocky"
            });
            await context.SaveChangesAsync();

            var adminCtrl = CreateMascotasController(context, CreateUserContext(1, "admin@a.pe", "Administrador"));

            // Admin envía solo Status
            var resParcial = await adminCtrl.ActualizarMascota(1, new ActualizarMascotaDto { Status = "En proceso" });
            var okParcial = Assert.IsType<OkObjectResult>(resParcial);
            var dto = Assert.IsType<MascotaPublicaDto>(okParcial.Value);
            Assert.Equal("En proceso", dto.Status);
            Assert.Equal("Rocky", dto.Name); // Campo ausente conservado
            Assert.Equal(55, dto.CentroId);

            // Estado inválido devuelve 400
            var resInvalido = await adminCtrl.ActualizarMascota(1, new ActualizarMascotaDto { Status = "EstadoInventado" });
            Assert.IsType<BadRequestObjectResult>(resInvalido);

            // Nombre vacío devuelve 400
            var resNombreVacio = await adminCtrl.ActualizarMascota(1, new ActualizarMascotaDto { Name = "   " });
            Assert.IsType<BadRequestObjectResult>(resNombreVacio);

            // ActualizarMascotaDto no expone propiedades protegidas
            Assert.Null(typeof(ActualizarMascotaDto).GetProperty("Id"));
            Assert.Null(typeof(ActualizarMascotaDto).GetProperty("CentroId"));
            Assert.Null(typeof(ActualizarMascotaDto).GetProperty("CreadoPorCorreo"));
            Assert.Null(typeof(ActualizarMascotaDto).GetProperty("ImagePublicId"));
            Assert.Null(typeof(ActualizarMascotaDto).GetProperty("FechaCreacion"));

            var bd = await context.Mascotas.FindAsync(1);
            Assert.Equal("centro@a.pe", bd!.CreadoPorCorreo);
            Assert.Equal("adoptme/mascotas/rocky", bd.ImagePublicId);
        }

        // ==================== PASO 6 (H-18): CREACIÓN DE SOLICITUD SEGURA ====================

        [Theory]
        [InlineData("Aprobado", true, true)]
        [InlineData("Aprobado", false, false)]
        [InlineData("Pendiente", true, false)]
        [InlineData("Rechazado", true, false)]
        public async Task H18_01_CrearSolicitud_ValidaCentroOperativo(string estadoCentro, bool activo, bool debePermitir)
        {
            using var context = CreateContext($"{nameof(H18_01_CrearSolicitud_ValidaCentroOperativo)}_{estadoCentro}_{activo}");
            context.Usuarios.Add(new Usuario { Id = 50, Nombre = "Ana", Correo = "ana@a.pe", Rol = "Adoptante", Telefono = "999", PasswordHash = "h" });
            context.Centros.Add(new Centro { Id = 10, Nombre = "C10", Estado = estadoCentro, Activo = activo });
            context.Mascotas.Add(new Mascota { Id = 1, Name = "Max", Species = "Perro", Status = "Disponible", CentroId = 10, CreadoPorCorreo = "c10@a.pe" });
            await context.SaveChangesAsync();

            var ctrl = new SolicitudesController(context) { ControllerContext = CreateUserContext(50, "ana@a.pe", "Adoptante") };
            var res = await ctrl.CrearSolicitud(new CrearSolicitudDto
            {
                MascotaId = 1,
                ApplicantName = "Ana",
                Phone = "999888777",
                Address = "Lima",
                HousingType = "Casa",
                Reason = "Quiero adoptar"
            });

            if (debePermitir)
            {
                Assert.IsType<CreatedAtActionResult>(res.Result);
            }
            else
            {
                Assert.IsType<NotFoundObjectResult>(res.Result);
            }
        }

        [Fact]
        public async Task H18_02_CrearSolicitud_BloqueaAutoSolicitudPorCentroId()
        {
            using var context = CreateContext(nameof(H18_02_CrearSolicitud_BloqueaAutoSolicitudPorCentroId));
            context.Usuarios.Add(new Usuario { Id = 10, Nombre = "Centro User", Correo = "nuevo@a.pe", Rol = "Centro", Telefono = "999", PasswordHash = "h" });
            context.Centros.Add(new Centro { Id = 100, UsuarioId = 10, Nombre = "C100", Estado = "Aprobado", Activo = true });
            context.Mascotas.Add(new Mascota { Id = 1, Name = "Max", Species = "Perro", Status = "Disponible", CentroId = 100, CreadoPorCorreo = "anterior@a.pe" });
            await context.SaveChangesAsync();

            var ctrl = new SolicitudesController(context) { ControllerContext = CreateUserContext(10, "nuevo@a.pe", "Centro") };
            var res = await ctrl.CrearSolicitud(new CrearSolicitudDto
            {
                MascotaId = 1,
                ApplicantName = "Centro User",
                Phone = "999",
                Address = "Lima",
                HousingType = "Casa",
                Reason = "Auto"
            });

            Assert.IsType<BadRequestObjectResult>(res.Result);
        }

        // ==================== PASO 7: COLISIONES CONCURRENTES ====================

        [Fact]
        public async Task Paso7_01_RegistroCentro_ColisionUnicidadDevuelve409SinFiltrarPostgres()
        {
            var options = new DbContextOptionsBuilder<AdoptMeDbContext>()
                .UseInMemoryDatabase($"{nameof(Paso7_01_RegistroCentro_ColisionUnicidadDevuelve409SinFiltrarPostgres)}_{Guid.NewGuid():N}")
                .ConfigureWarnings(w => w.Ignore(Microsoft.EntityFrameworkCore.Diagnostics.InMemoryEventId.TransactionIgnoredWarning))
                .Options;
            using var ctx = new SimulatedConflictDbContext(options, "23505: duplicate key value violates unique constraint \"IX_Usuarios_Correo\"");
            var config = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string, string?> { ["Jwt:Key"] = "clave_super_secreta_de_prueba_32_chars" }).Build();
            var hasher = new Microsoft.AspNetCore.Identity.PasswordHasher<Usuario>();
            var ctrl = new UsuariosController(ctx, hasher, config, NullLogger<UsuariosController>.Instance);

            var res = await ctrl.RegistrarCentro(new RegistroCentroDto
            {
                NombreResponsable = "Juan",
                Correo = "dup@adoptme.pe",
                Contrasena = "Password123",
                TelefonoResponsable = "999888777",
                NombreCentro = "Centro Dup",
                Direccion = "Lima",
                Distrito = "Lima",
                Horario = "9-18",
                TelefonoCentro = "999888777",
                CorreoContacto = "dup@adoptme.pe",
                Descripcion = "Desc",
                Latitud = -12.0464,
                Longitud = -77.0428,
                AceptacionTerminos = true
            });

            var conflict = Assert.IsType<ConflictObjectResult>(res);
            string json = JsonSerializer.Serialize(conflict.Value);
            Assert.DoesNotContain("23505", json);
            Assert.DoesNotContain("IX_Usuarios_Correo", json);
        }

        [Fact]
        public async Task Paso7_02_CrearApelacion_ColisionUnicidadDevuelve409()
        {
            string dbName = $"{nameof(Paso7_02_CrearApelacion_ColisionUnicidadDevuelve409)}_{Guid.NewGuid():N}";
            var options = new DbContextOptionsBuilder<AdoptMeDbContext>().UseInMemoryDatabase(dbName).Options;

            using (var seed = new AdoptMeDbContext(options))
            {
                seed.Usuarios.Add(new Usuario { Id = 10, Nombre = "C", Correo = "c@a.pe", Rol = "Centro", PasswordHash = "h" });
                seed.Centros.Add(new Centro { Id = 1, UsuarioId = 10, Nombre = "C1", Estado = "Aprobado", Activo = false, MotivoSuspension = "Motivo" });
                await seed.SaveChangesAsync();
            }

            using var ctx = new SimulatedConflictDbContext(options, "23505: unique constraint UX_CentrosApelaciones_Centro_Pendiente");
            var ctrl = new CentrosController(ctx, new CentroAuthorizationService(ctx), new FakeImageStorageService(), NullLogger<CentrosController>.Instance)
            {
                ControllerContext = CreateUserContext(10, "c@a.pe", "Centro")
            };

            var res = await ctrl.CrearApelacion(new CrearApelacionDto
            {
                MotivoApelacion = "Solicitamos revisión de nuestra apelación."
            });

            var conflict = Assert.IsType<ConflictObjectResult>(res.Result);
            Assert.Equal(409, conflict.StatusCode);
        }
    }
}
