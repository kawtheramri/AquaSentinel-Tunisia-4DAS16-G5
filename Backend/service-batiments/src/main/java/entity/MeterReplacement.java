package entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

// historique d'un remplacement de compteur, avec l'index de cloture lu dans Water Consumption
@Entity
@Table(name = "meter_replacements")
@Getter
@Setter
@NoArgsConstructor
public class MeterReplacement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "building_id", nullable = false)
    private Long buildingId;

    @Column(name = "old_meter_id", nullable = false)
    private Long oldMeterId;

    @Column(name = "old_meter_ref", nullable = false, length = 100)
    private String oldMeterRef;

    @Column(name = "new_meter_id")
    private Long newMeterId;

    @Column(name = "new_meter_ref", nullable = false, length = 100)
    private String newMeterRef;

    @Column(name = "old_initial_index_m3")
    private Double oldInitialIndexM3;

    @Column(name = "final_index_m3")
    private Double finalIndexM3;

    // volume compte par l'ancien compteur pendant toute sa vie
    @Column(name = "consumed_m3")
    private Double consumedM3;

    @Column(name = "new_initial_index_m3")
    private Double newInitialIndexM3;

    // WATER_READING : dernier releve de Water, NO_READING : aucun releve, on garde l'index initial
    @Column(name = "index_source", length = 20)
    private String indexSource;

    @Column(name = "replaced_at")
    private LocalDateTime replacedAt;
}
