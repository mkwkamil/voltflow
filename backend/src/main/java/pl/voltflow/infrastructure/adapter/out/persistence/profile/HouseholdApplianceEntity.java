package pl.voltflow.infrastructure.adapter.out.persistence.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * JPA mapping of {@code household_appliances} - one uninterruptible appliance of a household.
 */
@Entity
@Table(name = "household_appliances")
public class HouseholdApplianceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_profile_id", nullable = false)
    private HouseholdProfileEntity profile;

    @Column(name = "appliance_id", nullable = false, length = 128)
    private String applianceId;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "power_kw", nullable = false, precision = 12, scale = 4)
    private BigDecimal powerKw;

    @Column(name = "duration_slots", nullable = false)
    private int durationSlots;

    @Column(name = "earliest_start_slot", nullable = false)
    private int earliestStartSlot;

    @Column(name = "latest_end_slot", nullable = false)
    private int latestEndSlot;

    protected HouseholdApplianceEntity() {
        // required by JPA
    }

    public HouseholdApplianceEntity(
            String applianceId,
            String name,
            BigDecimal powerKw,
            int durationSlots,
            int earliestStartSlot,
            int latestEndSlot
    ) {
        this.applianceId = applianceId;
        this.name = name;
        this.powerKw = powerKw;
        this.durationSlots = durationSlots;
        this.earliestStartSlot = earliestStartSlot;
        this.latestEndSlot = latestEndSlot;
    }

    public Long getId() {
        return id;
    }

    public HouseholdProfileEntity getProfile() {
        return profile;
    }

    void setProfile(HouseholdProfileEntity profile) {
        this.profile = profile;
    }

    public String getApplianceId() {
        return applianceId;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getPowerKw() {
        return powerKw;
    }

    public int getDurationSlots() {
        return durationSlots;
    }

    public int getEarliestStartSlot() {
        return earliestStartSlot;
    }

    public int getLatestEndSlot() {
        return latestEndSlot;
    }
}
