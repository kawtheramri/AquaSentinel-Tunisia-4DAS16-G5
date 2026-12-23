package com.aquasentinel.servicefacturation.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Fuite connue d'un bâtiment : tant qu'elle n'est pas résolue, ses factures sont bloquées. */
@Entity
@Table(name = "leak_hold")
@Getter
@Setter
public class LeakHold {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "leak_id", nullable = false, unique = true, length = 100)
    private String leakId;

    @Column(name = "building_id", nullable = false)
    private Long buildingId;

    private LocalDateTime confirmedAt;
    private LocalDateTime resolvedAt;
}
