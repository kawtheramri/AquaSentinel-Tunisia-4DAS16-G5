package com.aquasentinel.servicebatiments.dispatch.dto;

import java.util.List;

public class EmergencyDispatchRequest {

    private String incidentType;
    private String targetZone;
    private List<String> requiredPartReferences;

    public EmergencyDispatchRequest() {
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

    public List<String> getRequiredPartReferences() {
        return requiredPartReferences;
    }

    public void setRequiredPartReferences(List<String> requiredPartReferences) {
        this.requiredPartReferences = requiredPartReferences;
    }
}