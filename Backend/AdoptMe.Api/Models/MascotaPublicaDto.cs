using System;

namespace AdoptMe.Api.Models
{
    /// <summary>
    /// DTO seguro de lectura para catálogo y detalle de mascotas.
    /// Omite campos internos como CreadoPorCorreo, ImagePublicId y navegaciones EF.
    /// </summary>
    public class MascotaPublicaDto
    {
        public int Id { get; set; }
        public string Name { get; set; } = string.Empty;
        public string Species { get; set; } = string.Empty;
        public string Breed { get; set; } = string.Empty;
        public string Age { get; set; } = string.Empty;
        public string Gender { get; set; } = string.Empty;
        public string Location { get; set; } = "Lima";
        public string Status { get; set; } = "Disponible";
        public string Description { get; set; } = string.Empty;
        public string? ImageUrl { get; set; }
        public double? Latitud { get; set; }
        public double? Longitud { get; set; }
        public int? CentroId { get; set; }
        public DateTime FechaCreacion { get; set; }
    }
}
