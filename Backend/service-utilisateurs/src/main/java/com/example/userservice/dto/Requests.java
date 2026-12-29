package com.example.userservice.dto;

import com.example.userservice.entity.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

import java.time.LocalDate;

/** Corps des requêtes (validés avec Bean Validation ; une erreur renvoie 400). */
public final class Requests {
    private Requests() {}

    @Schema(description = "Création d'un compte")
    public record Register(
            @Schema(example = "Sami") @NotBlank @Size(max = 100) String firstName,
            @Schema(example = "Trabelsi") @NotBlank @Size(max = 100) String lastName,
            @Schema(example = "sami@aqua.tn") @NotBlank @Email @Size(max = 255) String email,
            @Schema(example = "+21612345678") @Size(max = 40) String phone,
            @Schema(example = "motdepasse1", description = "8 caractères minimum, haché avec BCrypt") @NotBlank @Size(min = 8, max = 100) String password,
            @Schema(example = "TECHNICIAN") @NotNull RoleName role,
            @Schema(example = "Plomberie", description = "Pour un technicien uniquement") @Size(max = 120) String speciality,
            @Schema(example = "Tunis", description = "Pour un technicien uniquement") @Size(max = 160) String serviceZone) {}

    @Schema(description = "Modification d'un compte (l'e-mail ne change pas)")
    public record UpdateUser(
            @Schema(example = "Sami") @NotBlank @Size(max = 100) String firstName,
            @Schema(example = "Trabelsi") @NotBlank @Size(max = 100) String lastName,
            @Schema(example = "+21612345678") @Size(max = 40) String phone,
            @Schema(example = "TECHNICIAN") @NotNull RoleName role) {}

    @Schema(description = "Identifiants à vérifier")
    public record Credentials(
            @Schema(example = "sami@aqua.tn") @NotBlank @Email String email,
            @Schema(example = "motdepasse1") @NotBlank String password) {}

    @Schema(description = "Changement de mot de passe")
    public record ChangePassword(
            @NotBlank String oldPassword,
            @Schema(description = "8 caractères minimum") @NotBlank @Size(min = 8, max = 100) String newPassword) {}

    @Schema(description = "Rôle")
    public record RolePayload(
            @Schema(example = "MANAGER") @NotNull RoleName name,
            @Schema(example = "Gestionnaire de bâtiments") @Size(max = 255) String description) {}

    @Schema(description = "Profil technicien")
    public record TechnicianPayload(
            @Schema(example = "Plomberie") @Size(max = 120) String speciality,
            @Schema(example = "Tunis") @Size(max = 160) String serviceZone) {}

    @Schema(description = "Disponibilité du technicien")
    public record AvailabilityPayload(@Schema(example = "AVAILABLE") @NotNull Availability availability) {}

    @Schema(description = "Congé : date de fin facultative (congé ouvert)")
    public record LeavePayload(
            @Schema(example = "2027-01-05") @NotNull LocalDate from,
            @Schema(example = "2027-01-10") LocalDate until) {}
}
