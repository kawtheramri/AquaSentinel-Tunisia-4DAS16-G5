package com.aquasentinel.servicebatiments.health;

import com.aquasentinel.servicebatiments.health.HealthBlocks.*;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.util.List;

@Controller
public class BuildingHealthController {

    private final BuildingHealthService service;

    public BuildingHealthController(BuildingHealthService service) {
        this.service = service;
    }

    @QueryMapping
    public BuildingHealth buildingHealth(@Argument Long id) {
        return service.start(id);
    }

    @SchemaMapping(typeName = "BuildingHealth")
    public ConsumptionHealth consumption(BuildingHealth h) {
        return service.consumption(h);
    }

    @SchemaMapping(typeName = "BuildingHealth")
    public LeakHealth leaks(BuildingHealth h) {
        return service.leaks(h);
    }

    @SchemaMapping(typeName = "BuildingHealth")
    public MaintenanceHealth maintenance(BuildingHealth h) {
        return service.maintenance(h);
    }

    @SchemaMapping(typeName = "BuildingHealth")
    public BillingHealth billing(BuildingHealth h) {
        return service.billing(h);
    }

    @SchemaMapping(typeName = "BuildingHealth")
    public int score(BuildingHealth h) {
        return service.score(h);
    }

    @SchemaMapping(typeName = "BuildingHealth")
    public String grade(BuildingHealth h) {
        return service.grade(h);
    }

    @SchemaMapping(typeName = "BuildingHealth")
    public List<String> actions(BuildingHealth h) {
        return service.actions(h);
    }

    @SchemaMapping(typeName = "BuildingHealth")
    public int availableSources(BuildingHealth h) {
        return service.availableSources(h);
    }
}
