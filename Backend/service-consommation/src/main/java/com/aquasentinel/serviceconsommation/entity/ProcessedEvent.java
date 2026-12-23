package com.aquasentinel.serviceconsommation.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// evenements deja traites : un message recu deux fois est ignore
@Entity
@Table(name = "processed_event")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProcessedEvent {

    @Id
    @Column(name = "event_id", length = 100)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "processed_at", nullable = false)
    private LocalDateTime processedAt;
}
