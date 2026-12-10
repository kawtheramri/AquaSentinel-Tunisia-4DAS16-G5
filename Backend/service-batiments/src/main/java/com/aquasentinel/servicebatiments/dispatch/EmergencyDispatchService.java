package com.aquasentinel.servicebatiments.dispatch;

import com.aquasentinel.servicebatiments.dispatch.client.DispatchInterventionClient;
import com.aquasentinel.servicebatiments.dispatch.client.DispatchLeakClient;
import com.aquasentinel.servicebatiments.dispatch.client.DispatchSparePartsClient;
import com.aquasentinel.servicebatiments.dispatch.client.DispatchUserClient;
import com.aquasentinel.servicebatiments.dispatch.dto.EmergencyDispatchPlanResponse;
import com.aquasentinel.servicebatiments.dispatch.dto.EmergencyDispatchPlanResponse.TechnicianSummary;
import com.aquasentinel.servicebatiments.dispatch.dto.EmergencyDispatchRequest;
import com.fasterxml.jackson.databind.JsonNode;
import entity.Building;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import repository.BuildingRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class EmergencyDispatchService {

    private final BuildingRepository buildingRepository;
    private final DispatchLeakClient leakClient;
    private final DispatchInterventionClient interventionClient;
    private final DispatchUserClient userClient;
    private final DispatchSparePartsClient sparePartsClient;

    public EmergencyDispatchService(
            BuildingRepository buildingRepository,
            DispatchLeakClient leakClient,
            DispatchInterventionClient interventionClient,
            DispatchUserClient userClient,
            DispatchSparePartsClient sparePartsClient) {
        this.buildingRepository = buildingRepository;
        this.leakClient = leakClient;
        this.interventionClient = interventionClient;
        this.userClient = userClient;
        this.sparePartsClient = sparePartsClient;
    }

    @Transactional(readOnly = true)
    public EmergencyDispatchPlanResponse buildEmergencyDispatchPlan(Long buildingId, EmergencyDispatchRequest request) {
        Building building = buildingRepository.findById(buildingId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Building not found with id: " + buildingId));

        String incidentType = (request != null && request.getIncidentType() != null && !request.getIncidentType().isBlank())
                ? request.getIncidentType().trim()
                : "WATER_LEAK_EMERGENCY";
        String targetZone = (request != null && request.getTargetZone() != null && !request.getTargetZone().isBlank())
                ? request.getTargetZone().trim()
                : "General Building Network";
        List<String> requiredRefs = (request != null && request.getRequiredPartReferences() != null && !request.getRequiredPartReferences().isEmpty())
                ? request.getRequiredPartReferences()
                : List.of("JNT-20MM");

        EmergencyDispatchPlanResponse response = new EmergencyDispatchPlanResponse();
        response.setBuildingId(building.getId());
        response.setBuildingCode(building.getCode());
        response.setBuildingName(building.getName());
        response.setBuildingStatus(building.getStatus() != null ? building.getStatus().name() : "UNKNOWN");
        response.setCity(building.getCity());
        response.setOccupantsCount(building.getOccupantsCount());
        response.setMetersCount(building.getMeters() != null ? building.getMeters().size() : 0);
        response.setIncidentType(incidentType);
        response.setTargetZone(targetZone);
        response.setGeneratedAt(Instant.now());

        List<String> degradedServices = new ArrayList<>();

        // 1. Synchronous call to service-detection-fuites
        evaluateLeaks(buildingId, response, degradedServices);

        // 2. Synchronous call to service-interventions
        evaluateOngoingInterventions(buildingId, response, degradedServices);

        // 3. Synchronous call to service-utilisateurs
        evaluateAvailableTechnicians(response, degradedServices);

        // 4. Synchronous call to service-pieces-rechange
        evaluateSpareParts(requiredRefs, response, degradedServices);

        response.setDegradedServices(degradedServices);

        // 5. Final operational decision
        boolean canDispatch = response.getAvailableTechniciansCount() > 0 && response.isSparePartsReady();
        response.setCanDispatchImmediately(canDispatch);
        response.setRecommendedAction(buildRecommendedAction(response));

        return response;
    }

    private void evaluateLeaks(Long buildingId, EmergencyDispatchPlanResponse response, List<String> degradedServices) {
        try {
            JsonNode root = leakClient.getAllLeaks();
            JsonNode items = extractArray(root);
            int activeCount = 0;
            int maxRank = 0;
            String highestLevel = "NONE";

            for (JsonNode leak : items) {
                if (!matchesBuilding(leak, buildingId)) {
                    continue;
                }
                String status = text(leak, "status").toUpperCase(Locale.ROOT);
                if (!"RESOLVED".equals(status) && !"CLOSED".equals(status) && !"FALSE_ALARM".equals(status)) {
                    activeCount++;
                    String severity = firstNonBlank(text(leak, "severity"), text(leak, "riskLevel"), "MEDIUM")
                            .toUpperCase(Locale.ROOT);
                    int rank = severityRank(severity);
                    if (rank > maxRank) {
                        maxRank = rank;
                        highestLevel = severity;
                    }
                }
            }
            response.setActiveLeaksCount(activeCount);
            response.setHighestLeakRiskLevel(highestLevel);
        } catch (Exception ex) {
            degradedServices.add("service-detection-fuites");
            response.setActiveLeaksCount(0);
            response.setHighestLeakRiskLevel("UNKNOWN");
        }
    }

    private void evaluateOngoingInterventions(Long buildingId, EmergencyDispatchPlanResponse response, List<String> degradedServices) {
        try {
            JsonNode root = interventionClient.getAllMaintenanceRequests();
            JsonNode items = extractArray(root);
            List<String> openIds = new ArrayList<>();

            for (JsonNode req : items) {
                if (!matchesBuilding(req, buildingId)) {
                    continue;
                }
                String status = text(req, "status").toUpperCase(Locale.ROOT);
                if ("OPEN".equals(status) || "PENDING".equals(status) || "IN_PROGRESS".equals(status) || "ASSIGNED".equals(status)) {
                    String id = firstNonBlank(text(req, "id"), text(req, "requestId"), "UNKNOWN");
                    openIds.add(id);
                }
            }
            response.setHasOngoingIntervention(!openIds.isEmpty());
            response.setOngoingInterventionIds(openIds);
        } catch (Exception ex) {
            degradedServices.add("service-interventions");
            response.setHasOngoingIntervention(false);
        }
    }

    private void evaluateAvailableTechnicians(EmergencyDispatchPlanResponse response, List<String> degradedServices) {
        try {
            JsonNode root = userClient.getAllUsers();
            JsonNode items = extractArray(root);
            List<TechnicianSummary> techs = new ArrayList<>();

            for (JsonNode user : items) {
                String role = text(user, "role").toUpperCase(Locale.ROOT);
                String status = text(user, "status").toUpperCase(Locale.ROOT);
                if ("TECHNICIAN".equals(role) && "ACTIVE".equals(status)) {
                    String id = firstNonBlank(text(user, "id"), text(user, "userId"), "");
                    String firstName = text(user, "firstName");
                    String lastName = text(user, "lastName");
                    String fullName = firstNonBlank(
                            text(user, "fullName"),
                            (firstName + " " + lastName).trim(),
                            text(user, "username"),
                            "Technician #" + id);
                    String email = text(user, "email");
                    techs.add(new TechnicianSummary(id, fullName, email));
                }
            }
            response.setAvailableTechnicians(techs);
            response.setAvailableTechniciansCount(techs.size());
        } catch (Exception ex) {
            degradedServices.add("service-utilisateurs");
            response.setAvailableTechniciansCount(0);
        }
    }

    private void evaluateSpareParts(List<String> requiredRefs, EmergencyDispatchPlanResponse response, List<String> degradedServices) {
        try {
            JsonNode root = sparePartsClient.getAllParts();
            JsonNode items = extractArray(root);
            Map<String, Integer> availableQtyByRef = new HashMap<>();

            for (JsonNode part : items) {
                String ref = firstNonBlank(text(part, "reference"), text(part, "code"), text(part, "partReference"))
                        .toUpperCase(Locale.ROOT);
                if (!ref.isEmpty()) {
                    int qty = part.path("quantityAvailable").asInt(
                            part.path("stockQuantity").asInt(
                                    part.path("quantity").asInt(0)));
                    availableQtyByRef.merge(ref, qty, Integer::sum);
                }
            }

            List<String> missing = new ArrayList<>();
            for (String rawRef : requiredRefs) {
                if (rawRef == null || rawRef.isBlank()) {
                    continue;
                }
                String normalized = rawRef.trim().toUpperCase(Locale.ROOT);
                int available = availableQtyByRef.getOrDefault(normalized, 0);
                if (available <= 0) {
                    missing.add(rawRef.trim());
                }
            }
            response.setMissingPartReferences(missing);
            response.setSparePartsReady(missing.isEmpty());
        } catch (Exception ex) {
            degradedServices.add("service-pieces-rechange");
            response.setMissingPartReferences(new ArrayList<>(requiredRefs));
            response.setSparePartsReady(false);
        }
    }

    private String buildRecommendedAction(EmergencyDispatchPlanResponse r) {
        if (r.isHasOngoingIntervention()) {
            return "HOLD_DUPLICATE: Ongoing intervention(s) " + r.getOngoingInterventionIds()
                    + " already active for building " + r.getBuildingCode() + ". Attach incident to existing ticket.";
        }
        if (r.isCanDispatchImmediately()) {
            TechnicianSummary lead = r.getAvailableTechnicians().get(0);
            return "DISPATCH_NOW: Assign technician " + lead.getFullName()
                    + " to " + r.getTargetZone() + " (" + r.getBuildingName() + "). Required spare parts verified in stock.";
        }
        if (r.getAvailableTechniciansCount() == 0 && !r.isSparePartsReady()) {
            return "ESCALATE_CRITICAL: No ACTIVE technician available and missing spare parts " + r.getMissingPartReferences() + ".";
        }
        if (r.getAvailableTechniciansCount() == 0) {
            return "QUEUE_FOR_TECHNICIAN: Spare parts ready, awaiting next available ACTIVE technician.";
        }
        return "RESTOCK_REQUIRED: Technician available, but missing spare parts " + r.getMissingPartReferences() + ".";
    }

    private JsonNode extractArray(JsonNode root) {
        if (root == null) {
            return com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode();
        }
        if (root.isArray()) {
            return root;
        }
        if (root.has("content") && root.get("content").isArray()) {
            return root.get("content");
        }
        if (root.has("data") && root.get("data").isArray()) {
            return root.get("data");
        }
        return com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode();
    }

    private boolean matchesBuilding(JsonNode node, Long buildingId) {
        if (node == null || buildingId == null) {
            return false;
        }
        String target = String.valueOf(buildingId);
        return target.equals(text(node, "buildingId"))
                || target.equals(text(node.path("building"), "id"));
    }

    private String text(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return "";
        }
        return node.get(field).asText("");
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return "";
    }

    private int severityRank(String severity) {
        return switch (severity) {
            case "CRITICAL" -> 4;
            case "HIGH" -> 3;
            case "MEDIUM" -> 2;
            case "LOW" -> 1;
            default -> 0;
        };
    }
}