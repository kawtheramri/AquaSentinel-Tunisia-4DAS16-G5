package com.aquasentinel.serviceconsommation.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// outbox : l'evenement est enregistre dans la meme transaction que le releve,
// puis envoye a RabbitMQ par OutboxRelay (aucun evenement perdu si RabbitMQ est arrete)
@Entity
@Table(name = "outbox_event", indexes = @Index(columnList = "status"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, length = 50)
    private String eventId;

    @Column(name = "routing_key", nullable = false, length = 100)
    private String routingKey;

    @Column(nullable = false, columnDefinition = "text")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxStatus status;

    private int attempts;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;
}
