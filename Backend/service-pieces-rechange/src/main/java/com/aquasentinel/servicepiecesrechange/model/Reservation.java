package com.aquasentinel.servicepiecesrechange.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

/** Reservation de piece liee a une demande d'intervention (reference logique maintenanceRequestId). */
@Entity
@Table(name = "reservations")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Null possible pour un HOLD anticipe declenche par une fuite (avant creation d'intervention). */
    @Column
    private Long maintenanceRequestId;

    @NotNull(message = "La quantite est obligatoire")
    @Min(value = 1, message = "La quantite reservee doit etre au moins 1")
    @Column(nullable = false)
    private Integer quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;

    @Column(nullable = false)
    private LocalDateTime reservedAt;

    private LocalDateTime confirmedAt;

    /** Date d'expiration (TTL) calculee selon la priorite / le type de reservation. */
    private LocalDateTime expiresAt;

    /** Origine metier (ex: SMART_RESERVE, LEAK_HOLD, MANUAL). */
    @Column(length = 40)
    private String source;

    /** Identifiant d'evenement source pour idempotence (ex: leakId). */
    @Column(length = 120)
    private String sourceEventId;

    @Column(length = 255)
    private String note;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "spare_part_id", nullable = false)
    private SparePart sparePart;
}
