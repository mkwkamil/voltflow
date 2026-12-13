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
 * JPA mapping of {@code household_tariff_windows} - one time window of a {@code ZoneTariff}.
 */
@Entity
@Table(name = "household_tariff_windows")
public class HouseholdTariffWindowEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_profile_id", nullable = false)
    private HouseholdProfileEntity profile;

    @Column(name = "start_slot", nullable = false)
    private int startSlot;

    @Column(name = "end_slot", nullable = false)
    private int endSlot;

    @Column(name = "rate_pln_per_kwh", nullable = false, precision = 12, scale = 4)
    private BigDecimal ratePlnPerKwh;

    protected HouseholdTariffWindowEntity() {
        // required by JPA
    }

    public HouseholdTariffWindowEntity(int startSlot, int endSlot, BigDecimal ratePlnPerKwh) {
        this.startSlot = startSlot;
        this.endSlot = endSlot;
        this.ratePlnPerKwh = ratePlnPerKwh;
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

    public int getStartSlot() {
        return startSlot;
    }

    public int getEndSlot() {
        return endSlot;
    }

    public BigDecimal getRatePlnPerKwh() {
        return ratePlnPerKwh;
    }
}
