package com.aquasentinel.servicedetectionfuites.exception;

import io.swagger.v3.oas.annotations.media.Schema;

/** Documentation OpenAPI du corps d'erreur construit par GlobalExceptionHandler. */
@Schema(description = "Erreur renvoyée par l'API")
public record ApiError(
        @Schema(description = "Date de l'erreur", example = "2026-12-29T18:00:00.123") String timestamp,
        @Schema(description = "Code HTTP", example = "404") int status,
        @Schema(description = "Nom du code HTTP", example = "Not Found") String error,
        @Schema(description = "Explication", example = "Détection introuvable : 6b33cd40f45af14c8bb5580e") String message,
        @Schema(description = "Chemin appelé", example = "/api/leaks/6b33cd40f45af14c8bb5580e") String path) {}
