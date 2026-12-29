
package controller;

import dto.MaintenanceRequestCreateDTO;
import dto.MaintenanceRequestResponseDTO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import service.MaintenanceRequestService;

import java.util.List;
import dto.AssignmentDTOs;
import dto.ReservePartsDTO;
import dto.MaintenanceWorkflowDTOs;
import service.MaintenanceWorkflowService;
import service.InterventionCompletionService;
import dto.CompleteInterventionDTO;

@RestController
@RequestMapping("/api/maintenance-requests")
@RequiredArgsConstructor
public class MaintenanceRequestController {

    private final MaintenanceRequestService service;
    private final MaintenanceWorkflowService workflowService;
    private final InterventionCompletionService completionService;

    @PostMapping("/{id}/complete")
    public MaintenanceRequestResponseDTO complete(@PathVariable Long id, @Valid @RequestBody CompleteInterventionDTO dto) {
        return completionService.complete(id, dto);
    }

    @PostMapping("/{id}/cancel")
    public MaintenanceRequestResponseDTO cancel(@PathVariable Long id, @RequestParam(required = false) String reason) {
        return completionService.cancel(id, reason);
    }

    @PostMapping("/from-alert/{leakDetectionId}")
    public ResponseEntity<MaintenanceRequestResponseDTO> fromAlert(@PathVariable String leakDetectionId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(workflowService.fromAlert(leakDetectionId));
    }

    @PostMapping("/{id}/estimate")
    public MaintenanceWorkflowDTOs.EstimateResponse estimate(@PathVariable Long id,
            @Valid @RequestBody(required = false) MaintenanceWorkflowDTOs.EstimateRequest request) {
        return workflowService.estimate(id, request);
    }

    @PostMapping("/{id}/assign")
    public AssignmentDTOs.AssignmentResult assign(@PathVariable Long id) { return service.assign(id); }

    @PostMapping("/{id}/reserve-parts")
    public ReservePartsDTO.ReservationResult reserveParts(@PathVariable Long id, @Valid @RequestBody ReservePartsDTO dto) {
        return service.reserveParts(id, dto);
    }

    @PostMapping
    public ResponseEntity<MaintenanceRequestResponseDTO> create(
            @Valid @RequestBody MaintenanceRequestCreateDTO dto) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(dto));
    }

    @GetMapping
    public List<MaintenanceRequestResponseDTO> getAll() {
        return service.getAll();
    }

    @GetMapping("/{id}")
    public MaintenanceRequestResponseDTO getById(@PathVariable Long id) {
        return service.getById(id);
    }

    @PutMapping("/{id}")
    public MaintenanceRequestResponseDTO update(
            @PathVariable Long id,
            @Valid @RequestBody MaintenanceRequestCreateDTO dto) {

        return service.update(id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
