package repository;

import entity.EventReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventReceiptRepository extends JpaRepository<EventReceipt, Long> {
    boolean existsByEventIdAndConsumer(String eventId, String consumer);
}
