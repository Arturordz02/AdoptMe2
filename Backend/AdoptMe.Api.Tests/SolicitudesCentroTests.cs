using System;
using System.Collections.Generic;
using System.Linq;
using System.Security.Claims;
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
using Xunit;

namespace AdoptMe.Api.Tests
{
    public class SolicitudesCentroTests
    {
        private class FailingSaveChangesDbContext : AdoptMeDbContext
        {
            public bool FallarAlGuardar { get; set; }

            public FailingSaveChangesDbContext(DbContextOptions<AdoptMeDbContext> options) : base(options) { }

            public override Task<int> SaveChangesAsync(CancellationToken cancellationToken = default)
            {
                if (FallarAlGuardar)
                {
                    throw new InvalidOperationException("Error simulado al persistir en base de datos.");
                }
                return base.SaveChangesAsync(cancellationToken);
            }
        }

        private AdoptMeDbContext GetInMemoryDbContext(string? dbName = null)
        {
            var options = new DbContextOptionsBuilder<AdoptMeDbContext>()
                .UseInMemoryDatabase(databaseName: dbName ?? Guid.NewGuid().ToString())
                .Options;

            return new AdoptMeDbContext(options);
        }

        private SolicitudesController CreateController(
            AdoptMeDbContext context,
            string? role = "Centro",
            int userId = 10,
            string email = "centro1@adoptme.com")
        {
            var authService = new CentroAuthorizationService(context);
            var controller = new SolicitudesController(context, authService);

            var claims = new List<Claim>();
            if (role != null)
            {
                claims.Add(new Claim(ClaimTypes.Role, role));
                claims.Add(new Claim(ClaimTypes.NameIdentifier, userId.ToString()));
                claims.Add(new Claim(ClaimTypes.Email, email));
            }

            var identity = role != null ? new ClaimsIdentity(claims, "TestAuth") : new ClaimsIdentity();
            var principal = new ClaimsPrincipal(identity);

            controller.ControllerContext = new ControllerContext
            {
                HttpContext = new DefaultHttpContext { User = principal }
            };

            return controller;
        }

        private static async Task SembrarEscenarioDosCentrosAsync(AdoptMeDbContext context)
        {
            var u1 = new Usuario { Id = 10, Nombre = "Centro Uno", Correo = "centro1@adoptme.com", Rol = "Centro", PasswordHash = "hash" };
            var u2 = new Usuario { Id = 20, Nombre = "Centro Dos", Correo = "centro2@adoptme.com", Rol = "Centro", PasswordHash = "hash" };
            var uAdoptante = new Usuario { Id = 30, Nombre = "Adoptante", Correo = "adoptante@adoptme.com", Rol = "Adoptante", PasswordHash = "hash" };
            var uAdmin = new Usuario { Id = 40, Nombre = "Admin", Correo = "admin@adoptme.com", Rol = "Admin", PasswordHash = "hash" };

            var c1 = new Centro
            {
                Id = 100,
                UsuarioId = 10,
                Nombre = "Albergue 1",
                Estado = "Aprobado",
                Activo = true
            };
            var c2 = new Centro
            {
                Id = 200,
                UsuarioId = 20,
                Nombre = "Albergue 2",
                Estado = "Aprobado",
                Activo = true
            };

            var m1 = new Mascota { Id = 1, Name = "Max", Species = "Perro", Status = "Disponible", CentroId = 100, CreadoPorCorreo = "centro1@adoptme.com" };
            var m2 = new Mascota { Id = 2, Name = "Luna", Species = "Gato", Status = "Disponible", CentroId = 200, CreadoPorCorreo = "centro2@adoptme.com" };
            var m3 = new Mascota { Id = 3, Name = "SinCentro", Species = "Perro", Status = "Disponible", CentroId = null, CreadoPorCorreo = "adoptante@adoptme.com" };

            var baseTime = new DateTime(2026, 5, 1, 10, 0, 0, DateTimeKind.Utc);

            var s1 = new SolicitudAdopcion
            {
                Id = 1,
                MascotaId = 1,
                AdoptanteId = 30,
                PetName = "Max",
                PetSpecies = "Perro",
                ApplicantName = "Ana",
                Phone = "999111222",
                Email = "adoptante@adoptme.com",
                Address = "Lima",
                HousingType = "Casa",
                Reason = "Quiero adoptarlo",
                Status = "Pendiente",
                FechaSolicitud = baseTime.AddHours(1)
            };
            var s2 = new SolicitudAdopcion
            {
                Id = 2,
                MascotaId = 1,
                AdoptanteId = 31,
                PetName = "Max",
                PetSpecies = "Perro",
                ApplicantName = "Luis",
                Phone = "999333444",
                Email = "luis@adoptme.com",
                Address = "Surco",
                HousingType = "Departamento",
                Reason = "Amo los perros",
                Status = "En revisión",
                FechaSolicitud = baseTime.AddHours(3)
            };
            var sOtroCentro = new SolicitudAdopcion
            {
                Id = 3,
                MascotaId = 2,
                AdoptanteId = 30,
                PetName = "Luna",
                PetSpecies = "Gato",
                ApplicantName = "Ana",
                Phone = "999111222",
                Email = "adoptante@adoptme.com",
                Address = "Lima",
                HousingType = "Casa",
                Reason = "Quiero un gato",
                Status = "Pendiente",
                FechaSolicitud = baseTime.AddHours(5)
            };
            var sSinCentro = new SolicitudAdopcion
            {
                Id = 4,
                MascotaId = 3,
                AdoptanteId = 30,
                PetName = "SinCentro",
                PetSpecies = "Perro",
                ApplicantName = "Ana",
                Phone = "999111222",
                Email = "adoptante@adoptme.com",
                Address = "Lima",
                HousingType = "Casa",
                Reason = "Quiero adoptarlo",
                Status = "Pendiente",
                FechaSolicitud = baseTime.AddHours(6)
            };

            context.Usuarios.AddRange(u1, u2, uAdoptante, uAdmin);
            context.Centros.AddRange(c1, c2);
            context.Mascotas.AddRange(m1, m2, m3);
            context.Solicitudes.AddRange(s1, s2, sOtroCentro, sSinCentro);
            await context.SaveChangesAsync();
        }

        [Fact]
        public async Task Test01_CentroAutenticado_ObtieneSoloSolicitudesDeSusMascotas_OrdenadasDescendente()
        {
            using var context = GetInMemoryDbContext();
            await SembrarEscenarioDosCentrosAsync(context);

            var controller = CreateController(context, role: "Centro", userId: 10, email: "centro1@adoptme.com");
            var result = await controller.ObtenerSolicitudesCentro();

            var ok = Assert.IsType<OkObjectResult>(result.Result);
            var lista = Assert.IsAssignableFrom<IEnumerable<SolicitudResponseDto>>(ok.Value).ToList();

            Assert.Equal(2, lista.Count);
            Assert.All(lista, s => Assert.Equal(1, s.MascotaId));
            Assert.Equal(2, lista[0].Id); // Más reciente primero
            Assert.Equal(1, lista[1].Id);
        }

        [Fact]
        public async Task Test02_CentroNoRecibeSolicitudesDeOtrosCentros()
        {
            using var context = GetInMemoryDbContext();
            await SembrarEscenarioDosCentrosAsync(context);

            var controller = CreateController(context, role: "Centro", userId: 20, email: "centro2@adoptme.com");
            var result = await controller.ObtenerSolicitudesCentro();

            var ok = Assert.IsType<OkObjectResult>(result.Result);
            var lista = Assert.IsAssignableFrom<IEnumerable<SolicitudResponseDto>>(ok.Value).ToList();

            Assert.Single(lista);
            Assert.Equal(3, lista[0].Id);
            Assert.Equal(2, lista[0].MascotaId);
        }

        [Fact]
        public async Task Test03_UsuarioSinAutenticar_Recibe401()
        {
            using var context = GetInMemoryDbContext();
            await SembrarEscenarioDosCentrosAsync(context);

            var controller = CreateController(context, role: null);

            var resGet = await controller.ObtenerSolicitudesCentro();
            var getStatus = Assert.IsType<ObjectResult>(resGet.Result);
            Assert.Equal(401, getStatus.StatusCode);

            var resPut = await controller.ActualizarEstadoCentro(1, new ActualizarEstadoSolicitudDto { Status = "Aprobada" });
            var putStatus = Assert.IsType<ObjectResult>(resPut.Result);
            Assert.Equal(401, putStatus.StatusCode);
        }

        [Fact]
        public async Task Test04_AdoptanteYAdmin_NoPuedenUsarEndpointsExclusivosDelCentro()
        {
            // Verificar atributo [Authorize(Roles = "Centro")]
            var getMethod = typeof(SolicitudesController).GetMethod(nameof(SolicitudesController.ObtenerSolicitudesCentro));
            var putMethod = typeof(SolicitudesController).GetMethod(nameof(SolicitudesController.ActualizarEstadoCentro));
            Assert.Equal("Centro", Attribute.GetCustomAttribute(getMethod!, typeof(AuthorizeAttribute)) is AuthorizeAttribute gAttr ? gAttr.Roles : null);
            Assert.Equal("Centro", Attribute.GetCustomAttribute(putMethod!, typeof(AuthorizeAttribute)) is AuthorizeAttribute pAttr ? pAttr.Roles : null);

            using var context = GetInMemoryDbContext();
            await SembrarEscenarioDosCentrosAsync(context);

            var ctrlAdoptante = CreateController(context, role: "Adoptante", userId: 30, email: "adoptante@adoptme.com");
            var resAdoptante = await ctrlAdoptante.ObtenerSolicitudesCentro();
            Assert.Equal(403, Assert.IsType<ObjectResult>(resAdoptante.Result).StatusCode);

            var ctrlAdmin = CreateController(context, role: "Admin", userId: 40, email: "admin@adoptme.com");
            var resAdmin = await ctrlAdmin.ActualizarEstadoCentro(1, new ActualizarEstadoSolicitudDto { Status = "Aprobada" });
            Assert.Equal(403, Assert.IsType<ObjectResult>(resAdmin.Result).StatusCode);
        }

        [Theory]
        [InlineData("Pendiente", true)]
        [InlineData("Rechazado", true)]
        [InlineData("Aprobado", false)] // Inactivo / suspendido
        public async Task Test05_CentroNoAprobadoOInactivoOSuspendido_Recibe403(string estadoCentro, bool activo)
        {
            using var context = GetInMemoryDbContext();
            context.Usuarios.Add(new Usuario { Id = 50, Nombre = "Centro Bloqueado", Correo = "bloqueado@adoptme.com", Rol = "Centro", PasswordHash = "hash" });
            context.Centros.Add(new Centro
            {
                Id = 500,
                UsuarioId = 50,
                Nombre = "Centro Bloqueado",
                Estado = estadoCentro,
                Activo = activo,
                MotivoSuspension = activo ? null : "Suspendido por revisión"
            });
            await context.SaveChangesAsync();

            var controller = CreateController(context, role: "Centro", userId: 50, email: "bloqueado@adoptme.com");

            var resGet = await controller.ObtenerSolicitudesCentro();
            Assert.Equal(403, Assert.IsType<ObjectResult>(resGet.Result).StatusCode);

            var resPut = await controller.ActualizarEstadoCentro(1, new ActualizarEstadoSolicitudDto { Status = "Aprobada" });
            Assert.Equal(403, Assert.IsType<ObjectResult>(resPut.Result).StatusCode);
        }

        [Fact]
        public async Task Test06_CentroSinPerfilVinculado_Recibe403()
        {
            using var context = GetInMemoryDbContext();
            context.Usuarios.Add(new Usuario { Id = 51, Nombre = "Sin Centro", Correo = "sincentro@adoptme.com", Rol = "Centro", PasswordHash = "hash" });
            await context.SaveChangesAsync();

            var controller = CreateController(context, role: "Centro", userId: 51, email: "sincentro@adoptme.com");
            var res = await controller.ObtenerSolicitudesCentro();

            Assert.Equal(403, Assert.IsType<ObjectResult>(res.Result).StatusCode);
        }

        [Fact]
        public async Task Test07_CentroNoPuedeGestionarSolicitudDeOtroCentro_Devuelve403()
        {
            using var context = GetInMemoryDbContext();
            await SembrarEscenarioDosCentrosAsync(context);

            var controller = CreateController(context, role: "Centro", userId: 10, email: "centro1@adoptme.com");
            var result = await controller.ActualizarEstadoCentro(3, new ActualizarEstadoSolicitudDto { Status = "Aprobada" });

            var obj = Assert.IsType<ObjectResult>(result.Result);
            Assert.Equal(403, obj.StatusCode);
        }

        [Fact]
        public async Task Test08_SolicitudInexistente_Devuelve404SinFiltrarDatosSensibles()
        {
            using var context = GetInMemoryDbContext();
            await SembrarEscenarioDosCentrosAsync(context);

            var controller = CreateController(context, role: "Centro", userId: 10, email: "centro1@adoptme.com");
            var result = await controller.ActualizarEstadoCentro(9999, new ActualizarEstadoSolicitudDto { Status = "Aprobada" });

            Assert.IsType<NotFoundObjectResult>(result.Result);
        }

        [Theory]
        [InlineData("")]
        [InlineData("Pendiente")]
        [InlineData("En revisión")]
        [InlineData("EstadoInventado")]
        public async Task Test09_EstadoInvalidoParaCentro_Devuelve400(string estadoInvalido)
        {
            using var context = GetInMemoryDbContext();
            await SembrarEscenarioDosCentrosAsync(context);

            var controller = CreateController(context, role: "Centro", userId: 10, email: "centro1@adoptme.com");
            var result = await controller.ActualizarEstadoCentro(1, new ActualizarEstadoSolicitudDto { Status = estadoInvalido });

            Assert.IsType<BadRequestObjectResult>(result.Result);
        }

        [Theory]
        [InlineData(null)]
        [InlineData("")]
        [InlineData("    ")]
        [InlineData("No  ")]
        [InlineData("1234")]
        public async Task Test10_RechazarSinMotivoValido_Devuelve400(string? motivoInvalido)
        {
            using var context = GetInMemoryDbContext();
            await SembrarEscenarioDosCentrosAsync(context);

            var controller = CreateController(context, role: "Centro", userId: 10, email: "centro1@adoptme.com");
            var result = await controller.ActualizarEstadoCentro(1, new ActualizarEstadoSolicitudDto
            {
                Status = "Rechazada",
                Observacion = motivoInvalido
            });

            Assert.IsType<BadRequestObjectResult>(result.Result);
        }

        [Fact]
        public async Task Test11_RechazarConMotivoValido_AlmacenaMotivoYActualizaEstado()
        {
            using var context = GetInMemoryDbContext();
            await SembrarEscenarioDosCentrosAsync(context);

            var controller = CreateController(context, role: "Centro", userId: 10, email: "centro1@adoptme.com");
            var result = await controller.ActualizarEstadoCentro(1, new ActualizarEstadoSolicitudDto
            {
                Status = "Rechazada",
                Observacion = "  El espacio no cuenta con cerco seguro.  "
            });

            var ok = Assert.IsType<OkObjectResult>(result.Result);
            var dto = Assert.IsType<SolicitudResponseDto>(ok.Value);
            Assert.Equal("Rechazada", dto.Status);
            Assert.Equal("El espacio no cuenta con cerco seguro.", dto.Observacion);

            var enBd = await context.Solicitudes.FindAsync(1);
            Assert.NotNull(enBd);
            Assert.Equal("Rechazada", enBd!.Status);
            Assert.Equal("El espacio no cuenta con cerco seguro.", enBd.Observacion);
        }

        [Fact]
        public async Task Test12_AprobarCorrectamente_CambiaSolicitudYMascotaYAutoRechazaOtrasActivas()
        {
            using var context = GetInMemoryDbContext();
            await SembrarEscenarioDosCentrosAsync(context);

            var controller = CreateController(context, role: "Centro", userId: 10, email: "centro1@adoptme.com");
            var result = await controller.ActualizarEstadoCentro(1, new ActualizarEstadoSolicitudDto
            {
                Status = "Aprobada",
                Observacion = "Aprobada por el centro."
            });

            var ok = Assert.IsType<OkObjectResult>(result.Result);
            var dto = Assert.IsType<SolicitudResponseDto>(ok.Value);
            Assert.Equal("Aprobada", dto.Status);

            var mascota = await context.Mascotas.FindAsync(1);
            Assert.Equal("En proceso", mascota!.Status);

            var otra = await context.Solicitudes.FindAsync(2);
            Assert.Equal("Rechazada", otra!.Status);
            Assert.Contains("asignada a otra solicitud aprobada", otra.Observacion);

            // La solicitud de otro centro permanece intacta
            var otroCentro = await context.Solicitudes.FindAsync(3);
            Assert.Equal("Pendiente", otroCentro!.Status);
        }

        [Fact]
        public async Task Test13_SolicitudTerminal_NoPuedeModificarseYDevuelve409()
        {
            using var context = GetInMemoryDbContext();
            await SembrarEscenarioDosCentrosAsync(context);

            var controller = CreateController(context, role: "Centro", userId: 10, email: "centro1@adoptme.com");
            await controller.ActualizarEstadoCentro(1, new ActualizarEstadoSolicitudDto
            {
                Status = "Rechazada",
                Observacion = "Motivo suficientemente largo."
            });

            var segundoIntento = await controller.ActualizarEstadoCentro(1, new ActualizarEstadoSolicitudDto
            {
                Status = "Aprobada"
            });

            Assert.IsType<ConflictObjectResult>(segundoIntento.Result);
        }

        [Fact]
        public async Task Test14_FalloEnPersistenciaDuranteAprobacion_NoDejaEstadosParciales()
        {
            var dbName = Guid.NewGuid().ToString();
            var options = new DbContextOptionsBuilder<AdoptMeDbContext>()
                .UseInMemoryDatabase(databaseName: dbName)
                .Options;

            using (var seedCtx = new FailingSaveChangesDbContext(options))
            {
                await SembrarEscenarioDosCentrosAsync(seedCtx);
            }

            using (var failingCtx = new FailingSaveChangesDbContext(options) { FallarAlGuardar = true })
            {
                var controller = CreateController(failingCtx, role: "Centro", userId: 10, email: "centro1@adoptme.com");

                await Assert.ThrowsAsync<InvalidOperationException>(() =>
                    controller.ActualizarEstadoCentro(1, new ActualizarEstadoSolicitudDto
                    {
                        Status = "Aprobada",
                        Observacion = "Aprobación que falla al guardar."
                    }));
            }

            using var verifyCtx = new AdoptMeDbContext(options);
            var solicitud1 = await verifyCtx.Solicitudes.FindAsync(1);
            var solicitud2 = await verifyCtx.Solicitudes.FindAsync(2);
            var mascota1 = await verifyCtx.Mascotas.FindAsync(1);

            Assert.Equal("Pendiente", solicitud1!.Status);
            Assert.Equal("En revisión", solicitud2!.Status);
            Assert.Equal("Disponible", mascota1!.Status);
        }
    }
}
