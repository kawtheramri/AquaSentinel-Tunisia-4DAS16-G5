package entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="event_receipts", uniqueConstraints=@UniqueConstraint(name="uk_event_receipt_consumer", columnNames={"event_id", "consumer"}))
public class EventReceipt {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="event_id", nullable=false, length=36) private String eventId;
    @Column(nullable=false, length=80) private String consumer;
    @Column(nullable=false) private LocalDateTime processedAt;
    protected EventReceipt() { }
    public EventReceipt(String eventId, String consumer) { this.eventId=eventId; this.consumer=consumer; this.processedAt=LocalDateTime.now(); }
}
