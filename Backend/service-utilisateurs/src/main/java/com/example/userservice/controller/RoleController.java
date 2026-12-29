package com.example.userservice.controller;

import com.example.userservice.dto.Requests;
import com.example.userservice.dto.Responses;
import com.example.userservice.exception.GlobalExceptionHandler.ErrorBody;
import com.example.userservice.service.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** CRUD des rôles (les 4 rôles standards sont créés au démarrage). */
@RestController
@RequestMapping("/api/roles")
@Tag(name = "Rôles", description = "Rôles métier : ADMIN, MANAGER, TECHNICIAN, CONSUMER")
public class RoleController {

    private final RoleService roles;

    public RoleController(RoleService roles) {
        this.roles = roles;
    }

    @Operation(summary = "Lister les rôles")
    @ApiResponse(responseCode = "200", description = "Liste des rôles")
    @GetMapping
    public List<Responses.RoleView> all() {
        return roles.all().stream().map(Responses::role).toList();
    }

    @Operation(summary = "Lire un rôle")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rôle trouvé"),
            @ApiResponse(responseCode = "404", description = "Rôle introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @GetMapping("/{id}")
    public Responses.RoleView get(@PathVariable Long id) {
        return Responses.role(roles.get(id));
    }

    @Operation(summary = "Créer un rôle")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Rôle créé"),
            @ApiResponse(responseCode = "400", description = "Nom de rôle invalide", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "409", description = "Ce rôle existe déjà", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Responses.RoleView create(@Valid @RequestBody Requests.RolePayload p) {
        return Responses.role(roles.create(p));
    }

    @Operation(summary = "Modifier un rôle")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rôle modifié"),
            @ApiResponse(responseCode = "404", description = "Rôle introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "409", description = "Un autre rôle porte déjà ce nom", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PutMapping("/{id}")
    public Responses.RoleView update(@PathVariable Long id, @Valid @RequestBody Requests.RolePayload p) {
        return Responses.role(roles.update(id, p));
    }

    @Operation(summary = "Supprimer un rôle", description = "Refusé (409) si des utilisateurs ont encore ce rôle.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Rôle supprimé"),
            @ApiResponse(responseCode = "404", description = "Rôle introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "409", description = "Rôle utilisé par des utilisateurs", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        roles.delete(id);
    }
}
