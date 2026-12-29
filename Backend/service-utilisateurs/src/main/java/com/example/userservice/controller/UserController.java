package com.example.userservice.controller;

import com.example.userservice.dto.Requests;
import com.example.userservice.dto.Responses;
import com.example.userservice.entity.RoleName;
import com.example.userservice.entity.UserStatus;
import com.example.userservice.exception.ApiException;
import com.example.userservice.exception.GlobalExceptionHandler.ErrorBody;
import com.example.userservice.monitoring.UserMetrics;
import com.example.userservice.service.TechnicianService;
import com.example.userservice.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** CRUD des comptes, authentification et profil technicien. */
@RestController
@RequestMapping("/api/users")
@Tag(name = "Utilisateurs", description = "Comptes (ADMIN, MANAGER, TECHNICIAN, CONSUMER), authentification et profil technicien")
public class UserController {

    private final UserService users;
    private final TechnicianService technicians;
    private final UserMetrics metrics;

    public UserController(UserService users, TechnicianService technicians, UserMetrics metrics) {
        this.users = users;
        this.technicians = technicians;
        this.metrics = metrics;
    }

    // ------------------------------------------------------------------ CRUD

    @Operation(summary = "Créer un compte",
            description = "Le mot de passe est haché (BCrypt) et n'est jamais renvoyé. Un compte TECHNICIAN reçoit un profil technicien.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Compte créé"),
            @ApiResponse(responseCode = "400", description = "Champs invalides (e-mail, mot de passe < 8 caractères…)", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "409", description = "Adresse e-mail déjà utilisée", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Responses.UserView create(@Valid @RequestBody Requests.Register p) {
        Responses.UserView created = Responses.user(users.register(p));
        metrics.userRegistered(p.role());
        return created;
    }

    @Operation(summary = "Lister les comptes (paginé)", description = "Filtres optionnels par rôle et par statut, tri du plus récent au plus ancien.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page de comptes"),
            @ApiResponse(responseCode = "400", description = "Rôle ou statut inconnu", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @GetMapping
    public Page<Responses.UserView> list(@Parameter(description = "Filtre par rôle") @RequestParam(required = false) RoleName role,
                                         @Parameter(description = "Filtre par statut") @RequestParam(required = false) UserStatus status,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return users.list(role, status, PageRequest.of(page, size, Sort.by("id").descending())).map(Responses::user);
    }

    @Operation(summary = "Lire un compte")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Compte trouvé"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @GetMapping("/{id}")
    public Responses.UserView get(@PathVariable Long id) {
        return Responses.user(users.get(id));
    }

    @Operation(summary = "Modifier un compte", description = "Passer au rôle TECHNICIAN crée le profil technicien ; le quitter le supprime.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Compte modifié"),
            @ApiResponse(responseCode = "400", description = "Champs invalides", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PutMapping("/{id}")
    public Responses.UserView update(@PathVariable Long id, @Valid @RequestBody Requests.UpdateUser p) {
        return Responses.user(users.update(id, p));
    }

    @Operation(summary = "Supprimer un compte")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Compte supprimé"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        users.delete(id);
    }

    // ------------------------------------------------------------------ Cycle de vie du compte

    @Operation(summary = "Désactiver un compte",
            description = "Publie l'événement RabbitMQ user.deactivated (Building remet les bâtiments du gestionnaire à TO_ASSIGN) "
                    + "et, pour un technicien, user.technician.unavailable (Maintenance réaffecte ses interventions).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Compte désactivé"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PatchMapping("/{id}/deactivate")
    public Responses.UserView deactivate(@PathVariable Long id) {
        return Responses.user(users.deactivate(id));
    }

    @Operation(summary = "Réactiver un compte", description = "Remet le statut ACTIVE et le compteur d'échecs de connexion à zéro.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Compte réactivé"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PatchMapping("/{id}/reactivate")
    public Responses.UserView reactivate(@PathVariable Long id) {
        return Responses.user(users.reactivate(id));
    }

    @Operation(summary = "Changer le mot de passe")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Mot de passe changé"),
            @ApiResponse(responseCode = "400", description = "Nouveau mot de passe trop court", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "401", description = "Ancien mot de passe incorrect", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PatchMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@PathVariable Long id, @Valid @RequestBody Requests.ChangePassword p) {
        users.changePassword(id, p);
    }

    @Operation(summary = "Vérifier des identifiants",
            description = "Chaque tentative est enregistrée. Au 5e échec, le compte est verrouillé (423) "
                    + "et, pour un technicien, l'événement user.technician.unavailable (SUSPENDED) est publié.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Identifiants valides"),
            @ApiResponse(responseCode = "401", description = "E-mail ou mot de passe incorrect, ou compte inactif", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "423", description = "Compte verrouillé", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PostMapping("/authenticate")
    public Responses.UserView authenticate(@Valid @RequestBody Requests.Credentials p, HttpServletRequest req) {
        try {
            Responses.UserView user = Responses.user(users.authenticate(p, req.getRemoteAddr()));
            metrics.loginAttempt(true);
            return user;
        } catch (ApiException e) {
            metrics.loginAttempt(false);
            throw e;
        }
    }

    @Operation(summary = "Historique des tentatives de connexion (paginé)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page de tentatives"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @GetMapping("/{id}/login-attempts")
    public Page<Responses.AttemptView> attempts(@PathVariable Long id,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return users.loginAttempts(id, PageRequest.of(page, size, Sort.by("attemptedAt").descending())).map(Responses::attempt);
    }

    // ------------------------------------------------------------------ Profil technicien

    @Operation(summary = "Lire le profil technicien")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profil technicien"),
            @ApiResponse(responseCode = "400", description = "L'utilisateur n'a pas le rôle TECHNICIAN", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @GetMapping("/{id}/technician-profile")
    public Responses.TechnicianView technician(@PathVariable Long id) {
        return Responses.technician(technicians.get(id));
    }

    @Operation(summary = "Modifier la spécialité et la zone d'intervention")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profil modifié"),
            @ApiResponse(responseCode = "400", description = "Champs invalides ou rôle différent de TECHNICIAN", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PutMapping("/{id}/technician-profile")
    public Responses.TechnicianView updateTechnician(@PathVariable Long id, @Valid @RequestBody Requests.TechnicianPayload p) {
        return Responses.technician(technicians.update(id, p));
    }

    @Operation(summary = "Déclarer un congé",
            description = "Publie user.technician.unavailable (LEAVE) : Maintenance réaffecte les interventions prévues sur la période.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Congé enregistré"),
            @ApiResponse(responseCode = "400", description = "Date de début passée ou date de fin avant la date de début", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "409", description = "Compte non actif", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PostMapping("/{id}/technician-profile/leave")
    public Responses.TechnicianView leave(@PathVariable Long id, @Valid @RequestBody Requests.LeavePayload p) {
        return Responses.technician(technicians.declareLeave(id, p));
    }

    @Operation(summary = "Changer la disponibilité (AVAILABLE, BUSY, UNAVAILABLE)",
            description = "Passer à UNAVAILABLE publie user.technician.unavailable ; revenir à AVAILABLE lève le congé.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Disponibilité modifiée"),
            @ApiResponse(responseCode = "400", description = "Valeur inconnue ou rôle différent de TECHNICIAN", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "409", description = "Compte non actif", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PatchMapping("/{id}/technician-profile/availability")
    public Responses.TechnicianView availability(@PathVariable Long id, @Valid @RequestBody Requests.AvailabilityPayload p) {
        return Responses.technician(technicians.availability(id, p));
    }
}
