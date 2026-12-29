package com.aquasentinel.servicedetectionfuites.service;

import com.aquasentinel.servicedetectionfuites.messaging.LeakEventPublisher;
import com.aquasentinel.servicedetectionfuites.model.DetectionStatus;
import com.aquasentinel.servicedetectionfuites.model.LeakDetection;
import com.aquasentinel.servicedetectionfuites.model.LeakStatusHistory;
import com.aquasentinel.servicedetectionfuites.repository.LeakDetectionRepository;
import com.aquasentinel.servicedetectionfuites.repository.LeakStatusHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class LeakConfirmationService {

    private final LeakDetectionRepository leakRepo;
    private final LeakStatusHistoryRepository historyRepo;
    private final LeakEventPublisher publisher;

    /** A2 : confirme la fuite (NEW -> VERIFIED) puis publie leak.confirmed et leak.alert.confirmed. */
    public LeakDetection confirm(LeakDetection l, String reason) {
        if (l.getStatus() == DetectionStatus.NEW) {
            l.verify();
            l = leakRepo.save(l);
            historyRepo.save(LeakStatusHistory.builder()
                    .leakDetectionId(l.getId())
                    .oldStatus(DetectionStatus.NEW)
                    .newStatus(DetectionStatus.VERIFIED)
                    .changedAt(LocalDateTime.now())
                    .reason("Confirmation (A2) : " + reason)
                    .build());
        }
        publisher.publishConfirmed(l, reason);        // Facturation
        publisher.publishAlertConfirmed(l, reason);   // Interventions
        return l;
    }
}
