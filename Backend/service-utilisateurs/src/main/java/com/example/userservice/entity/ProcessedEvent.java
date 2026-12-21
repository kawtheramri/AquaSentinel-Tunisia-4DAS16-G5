package com.example.userservice.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Trace des événements RabbitMQ déjà traités (idempotence du consommateur). */
@Entity @Table(name="processed_event")
public class ProcessedEvent {
 @Id @Column(length=100) private String eventId;
 @Column(nullable=false,length=100) private String routingKey;
 @Column(nullable=false) private LocalDateTime processedAt;
 protected ProcessedEvent(){}
 public ProcessedEvent(String eventId,String routingKey){this.eventId=eventId;this.routingKey=routingKey;this.processedAt=LocalDateTime.now();}
 public String getEventId(){return eventId;} public String getRoutingKey(){return routingKey;} public LocalDateTime getProcessedAt(){return processedAt;}
}
