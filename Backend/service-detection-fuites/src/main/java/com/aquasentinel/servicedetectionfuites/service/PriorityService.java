package com.aquasentinel.servicedetectionfuites.service;

import com.aquasentinel.servicedetectionfuites.client.BuildingClient;
import com.aquasentinel.servicedetectionfuites.model.DetectionStatus;
import com.aquasentinel.servicedetectionfuites.model.LeakDetection;
import com.aquasentinel.servicedetectionfuites.repository.LeakDetectionRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class PriorityService {

    private static final String QUERY =
            "{ buildings { id name type status city occupantsCount } }";

    private final BuildingClient buildingClient;
    private final LeakDetectionRepository leakRepo;

    public Result rank(String city, String type) {
        BuildingClient.GraphQlResponse resp;
        try {
            resp = buildingClient.query(Map.of("query", QUERY));
        } catch (Exception e) {
            log.warn("Appel à service-batiments impossible", e);
            return new Result("BUILDING_INDISPONIBLE", List.of());
        }
        if (resp == null || resp.data() == null || resp.data().buildings() == null) {
            log.warn("Réponse GraphQL inattendue : {}", resp == null ? null : resp.errors());
            return new Result("SCHEMA_INCOMPATIBLE", List.of());
        }

        List<Entry> ranking = resp.data().buildings().stream()
                .filter(b -> city == null || city.equalsIgnoreCase(b.city()))
                .filter(b -> type == null || type.equalsIgnoreCase(b.type()))
                .map(this::toEntry)
                .sorted(Comparator.comparing(Entry::lossPct,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        return new Result("OK", ranking);
    }

    /** Consommation de référence estimée (m³/jour) selon le type et le nombre d'occupants. */
    static Double estimateBaseline(BuildingClient.BuildingDto b) {
        Integer occ = b.occupantsCount();
        if (occ == null || occ <= 0) return null;
        String t = b.type() == null ? "" : b.type();
        double litersPerPerson = switch (t) {
            case "HOUSE", "APARTMENT_BUILDING" -> 150;
            case "HOTEL" -> 300;
            case "FACTORY" -> 200;
            case "OFFICE" -> 50;
            case "PUBLIC_BUILDING" -> 40;
            default -> 100;
        };
        return occ * litersPerPerson / 1000.0;
    }

    private Entry toEntry(BuildingClient.BuildingDto b) {
        Long id = Long.valueOf(b.id());
        List<LeakDetection> open = leakRepo.findByBuildingId(id).stream()
                .filter(l -> l.getStatus() == DetectionStatus.NEW
                        || l.getStatus() == DetectionStatus.VERIFIED)
                .toList();
        double loss = open.stream()
                .mapToDouble(l -> l.getEstimatedLossM3Day() == null ? 0 : l.getEstimatedLossM3Day())
                .sum();
        Double base = estimateBaseline(b);

        if (open.isEmpty()) {
            return new Entry(id, b.name(), b.type(), b.city(), b.status(),
                    base, 0, 0, 0.0, "AUCUNE");
        }
        if (base == null) {
            return new Entry(id, b.name(), b.type(), b.city(), b.status(),
                    null, open.size(), loss, null, "REFERENCE_MANQUANTE");
        }
        double pct = loss / base * 100;
        String priority = pct >= 50 ? "CRITIQUE" : pct >= 25 ? "ELEVEE"
                : pct >= 10 ? "MOYENNE" : "FAIBLE";
        return new Entry(id, b.name(), b.type(), b.city(), b.status(),
                base, open.size(), loss, pct, priority);
    }

    @Schema(name = "PriorityEntry", description = "Bâtiment classé")
    public record Entry(Long buildingId, String name, String type, String city,
                        String buildingStatus, Double estimatedBaselineM3Day,
                        int openLeaks, double lossM3Day, Double lossPct, String priority) {}

    @Schema(name = "PriorityResult", description = "Classement des bâtiments")
    public record Result(String status, List<Entry> ranking) {}
}
