package com.aquasentinel.serviceconsommation.controller;

import com.aquasentinel.serviceconsommation.entity.LeakLoss;
import com.aquasentinel.serviceconsommation.entity.OutboxEvent;
import com.aquasentinel.serviceconsommation.entity.ProcessedEvent;
import com.aquasentinel.serviceconsommation.repository.LeakLossRepository;
import com.aquasentinel.serviceconsommation.repository.OutboxEventRepository;
import com.aquasentinel.serviceconsommation.repository.ProcessedEventRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Evenements")
@RestController
@RequiredArgsConstructor
public class EventController {

    private final OutboxEventRepository outboxRepo;
    private final ProcessedEventRepository processedRepo;
    private final LeakLossRepository leakLossRepo;

    @Schema(name = "Evenements")
    public record Result(List<OutboxEvent> sent, List<ProcessedEvent> received, List<LeakLoss> repairedLeaks) {}

    @Operation(summary = "20 derniers evenements envoyes (A1), recus (A2, A3) et fuites reparees")
    @ApiResponse(responseCode = "200", description = "Derniers evenements")
    @GetMapping("/api/measurements/events")
    public Result events() {
        return new Result(outboxRepo.findTop20ByOrderByIdDesc(),
                processedRepo.findTop20ByOrderByProcessedAtDesc(),
                leakLossRepo.findTop20ByOrderByResolvedAtDesc());
    }
}
