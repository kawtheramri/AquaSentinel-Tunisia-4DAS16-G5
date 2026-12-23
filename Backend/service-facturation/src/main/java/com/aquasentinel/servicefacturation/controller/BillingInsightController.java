package com.aquasentinel.servicefacturation.controller;

import com.aquasentinel.servicefacturation.dto.InvoiceProjectionDTO;
import com.aquasentinel.servicefacturation.dto.TariffProposalDTO;
import com.aquasentinel.servicefacturation.service.InvoiceProjectionService;
import com.aquasentinel.servicefacturation.service.TariffProposalService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;

@RestController
@RequestMapping("/api/billing")
public class BillingInsightController {

    private final InvoiceProjectionService projections;
    private final TariffProposalService proposals;

    public BillingInsightController(InvoiceProjectionService projections, TariffProposalService proposals) {
        this.projections = projections;
        this.proposals = proposals;
    }

    @GetMapping("/projection/{buildingId}")
    public InvoiceProjectionDTO projection(@PathVariable("buildingId") Long buildingId,
                                           @RequestParam("month") @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return projections.project(buildingId, month);
    }

    @GetMapping("/tariff-proposal/{buildingId}")
    public TariffProposalDTO proposal(@PathVariable("buildingId") Long buildingId,
                                      @RequestParam(name = "days", defaultValue = "31") int days) {
        return proposals.propose(buildingId, days);
    }
}
