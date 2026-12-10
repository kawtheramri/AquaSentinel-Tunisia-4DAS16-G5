package com.aquasentinel.servicebatiments.health;

import entity.enums.BuildingType;

public class BuildingHealth {

    private final Long buildingId;
    private final String buildingName;
    private final BuildingType buildingType;
    private final Integer occupants;
    private final Double normDailyM3;

    // Blocs chargés à la demande (null tant que le client ne les a pas demandés)
    HealthBlocks.ConsumptionHealth consumption;
    HealthBlocks.LeakHealth leaks;
    HealthBlocks.MaintenanceHealth maintenance;
    HealthBlocks.BillingHealth billing;

    public BuildingHealth(Long buildingId, String buildingName, BuildingType buildingType,
                          Integer occupants, Double normDailyM3) {
        this.buildingId = buildingId;
        this.buildingName = buildingName;
        this.buildingType = buildingType;
        this.occupants = occupants;
        this.normDailyM3 = normDailyM3;
    }

    public Long getBuildingId() { return buildingId; }
    public String getBuildingName() { return buildingName; }
    public BuildingType getBuildingType() { return buildingType; }
    public Integer getOccupants() { return occupants; }
    public Double getNormDailyM3() { return normDailyM3; }
}
