package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.entity.LeakLoss;
import com.aquasentinel.serviceconsommation.entity.ProcessedEvent;
import com.aquasentinel.serviceconsommation.messaging.LeakResolvedEvent;
import com.aquasentinel.serviceconsommation.repository.LeakLossRepository;
import com.aquasentinel.serviceconsommation.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

// A3 : une fuite est reparee, on garde sa perte par jour et ses dates (utilisees par S2)
@Service
@RequiredArgsConstructor
public class LeakLossService {

    private final ProcessedEventRepository processedRepo;
    private final LeakLossRepository leakLossRepo;

    @Transactional
    public String handle(LeakResolvedEvent e) {
        if (processedRepo.existsById(e.eventId())) {
            return "DOUBLON_IGNORE";
        }
        processedRepo.save(new ProcessedEvent(e.eventId(), "leak.resolved", LocalDateTime.now()));

        double lossPerDay = e.waterSavedM3PerMonth() / 30;
        leakLossRepo.save(LeakLoss.builder()
                .leakId(e.leakId())
                .buildingId(e.buildingId())
                .lossM3Day(lossPerDay)
                .startedAt(e.occurredAt().minusMinutes(Math.round(e.leakDurationDays() * 1440)))
                .resolvedAt(e.occurredAt())
                .build());
        return "PERTE_ENREGISTREE (" + Math.round(lossPerDay * e.leakDurationDays() * 100) / 100.0 + " m3)";
    }
}
