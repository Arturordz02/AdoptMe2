using System.ComponentModel.DataAnnotations;

namespace AdoptMe.Api.Models
{
    /// <summary>
    /// DTO para actualización total o parcial de una mascota mediante PUT /api/Mascotas/{id}.
    /// No expone Id, CentroId, CreadoPorCorreo, ImagePublicId, FechaCreacion ni navegaciones.
    /// </summary>
    public class ActualizarMascotaDto
    {
        [MaxLength(100)]
        public string? Name { get; set; }

        [MaxLength(50)]
        public string? Species { get; set; }

        [MaxLength(100)]
        public string? Breed { get; set; }

        [MaxLength(30)]
        public string? Age { get; set; }

        [MaxLength(30)]
        public string? Gender { get; set; }

        [MaxLength(150)]
        public string? Location { get; set; }

        [MaxLength(30)]
        public string? Status { get; set; }

        [MaxLength(2000)]
        public string? Description { get; set; }

        public string? ImageUrl { get; set; }

        public double? Latitud { get; set; }

        public double? Longitud { get; set; }
    }
}
