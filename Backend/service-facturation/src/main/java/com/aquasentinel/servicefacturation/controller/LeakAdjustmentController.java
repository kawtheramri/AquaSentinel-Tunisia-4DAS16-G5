package com.aquasentinel.servicefacturation.controller;

import com.aquasentinel.servicefacturation.dto.LeakAdjustmentDTO;
import com.aquasentinel.servicefacturation.service.LeakAdjustmentService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/billing/invoices")
public class LeakAdjustmentController {

    private final LeakAdjustmentService service;

    public LeakAdjustmentController(LeakAdjustmentService service) {
        this.service = service;
    }

    @PostMapping("/{invoiceId}/leak-adjustment")
    public LeakAdjustmentDTO adjust(@PathVariable("invoiceId") Long invoiceId,
                                    @RequestParam("maintenanceRequestId") Long maintenanceRequestId) {
        return service.adjust(invoiceId, maintenanceRequestId);
    }
}
