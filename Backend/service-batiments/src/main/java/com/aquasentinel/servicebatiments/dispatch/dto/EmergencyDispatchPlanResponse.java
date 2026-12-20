package com.aquasentinel.servicebatiments.dispatch.dto;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class EmergencyDispatchPlanResponse {

    private Long buildingId;
    private String buildingCode;
    private String buildingName;
    private String buildingStatus;
    private String city;
    private Integer occupantsCount;
    private Integer metersCount;

    private String incidentType;
    private String targetZone;

    private int activeLeaksCount;
    private String highestLeakRiskLevel;

    private boolean hasOngoingIntervention;
    private List<String> ongoingInterventionIds = new ArrayList<>();

    private int availableTechniciansCount;
    private List<TechnicianSummary> availableTechnicians = new ArrayList<>();

    private boolean sparePartsReady;
    private List<String> missingPartReferences = new ArrayList<>();

    private boolean canDispatchImmediately;
    private String recommendedAction;
    private List<String> degradedServices = new ArrayList<>();
    private Instant generatedAt;

    public static class TechnicianSummary {
        private String id;
        private String fullName;
        private String email;

        public TechnicianSummary() {
        }

        public TechnicianSummary(String id, String fullName, String email) {
            this.id = id;
            this.fullName = fullName;
            this.email = email;
        }

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getFullName() {
            return fullName;
        }

        public void setFullName(String fullName) {
            this.fullName = fullName;
        }

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }
    }

    public EmergencyDispatchPlanResponse() {
    }

    public Long getBuildingId() {
        return buildingId;
    }

    public void setBuildingId(Long buildingId) {
        this.buildingId = buildingId;
    }

    public String getBuildingCode() {
        return buildingCode;
    }

    public void setBuildingCode(String buildingCode) {
        this.buildingCode = buildingCode;
    }

    public String getBuildingName() {
        return buildingName;
    }

    public void setBuildingName(String buildingName) {
        this.buildingName = buildingName;
    }

    public String getBuildingStatus() {
        return buildingStatus;
    }

    public void setBuildingStatus(String buildingStatus) {
        this.buildingStatus = buildingStatus;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public Integer getOccupantsCount() {
        return occupantsCount;
    }

    public void setOccupantsCount(Integer occupantsCount) {
        this.occupantsCount = occupantsCount;
    }

    public Integer getMetersCount() {
        return metersCount;
    }

    public void setMetersCount(Integer metersCount) {
        this.metersCount = metersCount;
    }

    public String getIncidentType() {
        return incidentType;
    }

    public void setIncidentType(String incidentType) {
        this.incidentType = incidentType;
    }

    public String getTargetZone() {
        return targetZone;
    }

    public void setTargetZone(String targetZone) {
        this.targetZone = targetZone;
    }

    public int getActiveLeaksCount() {
        return activeLeaksCount;
    }

    public void setActiveLeaksCount(int activeLeaksCount) {
        this.activeLeaksCount = activeLeaksCount;
    }

    public String getHighestLeakRiskLevel() {
        return highestLeakRiskLevel;
    }

    public void setHighestLeakRiskLevel(String highestLeakRiskLevel) {
        this.highestLeakRiskLevel = highestLeakRiskLevel;
    }

    public boolean isHasOngoingIntervention() {
        return hasOngoingIntervention;
    }

    public void setHasOngoingIntervention(boolean hasOngoingIntervention) {
        this.hasOngoingIntervention = hasOngoingIntervention;
    }

    public List<String> getOngoingInterventionIds() {
        return ongoingInterventionIds;
    }

    public void setOngoingInterventionIds(List<String> ongoingInterventionIds) {
        this.ongoingInterventionIds = ongoingInterventionIds;
    }

    public int getAvailableTechniciansCount() {
        return availableTechniciansCount;
    }

    public void setAvailableTechniciansCount(int availableTechniciansCount) {
        this.availableTechniciansCount = availableTechniciansCount;
    }

    public List<TechnicianSummary> getAvailableTechnicians() {
        return availableTechnicians;
    }

    public void setAvailableTechnicians(List<TechnicianSummary> availableTechnicians) {
        this.availableTechnicians = availableTechnicians;
    }

    public boolean isSparePartsReady() {
        return sparePartsReady;
    }

    public void setSparePartsReady(boolean sparePartsReady) {
        this.sparePartsReady = sparePartsReady;
    }

    public List<String> getMissingPartReferences() {
        return missingPartReferences;
    }

    public void setMissingPartReferences(List<String> missingPartReferences) {
        this.missingPartReferences = missingPartReferences;
    }

    public boolean isCanDispatchImmediately() {
        return canDispatchImmediately;
    }

    public void setCanDispatchImmediately(boolean canDispatchImmediately) {
        this.canDispatchImmediately = canDispatchImmediately;
    }

    public String getRecommendedAction() {
        return recommendedAction;
    }

    public void setRecommendedAction(String recommendedAction) {
        this.recommendedAction = recommendedAction;
    }

    public List<String> getDegradedServices() {
        return degradedServices;
    }

    public void setDegradedServices(List<String> degradedServices) {
        this.degradedServices = degradedServices;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(Instant generatedAt) {
        this.generatedAt = generatedAt;
    }
}