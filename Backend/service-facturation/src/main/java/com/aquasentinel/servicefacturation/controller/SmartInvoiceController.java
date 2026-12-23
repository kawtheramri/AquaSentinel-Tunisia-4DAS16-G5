package com.aquasentinel.servicefacturation.controller;

import com.aquasentinel.servicefacturation.dto.GenerateInvoiceRequest;
import com.aquasentinel.servicefacturation.entity.WaterInvoice;
import com.aquasentinel.servicefacturation.service.SmartInvoiceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/billing/invoices")
public class SmartInvoiceController {

    private final SmartInvoiceService service;

    public SmartInvoiceController(SmartInvoiceService service) {
        this.service = service;
    }

    @PostMapping("/generate")
    @ResponseStatus(HttpStatus.CREATED)
    public WaterInvoice generate(@Valid @RequestBody GenerateInvoiceRequest request) {
        return service.generate(request);
    }
}
