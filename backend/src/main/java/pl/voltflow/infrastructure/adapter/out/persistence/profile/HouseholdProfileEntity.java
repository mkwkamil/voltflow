package pl.voltflow.infrastructure.adapter.out.persistence.profile;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * JPA mapping of {@code household_profiles} (V1 migration). Optional PV / storage / EV groups are stored
 * as nullable columns - all {@code null} means {@code Option.none()} in the domain.
 */
@Entity
@Table(name = "household_profiles")
public class HouseholdProfileEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "latitude", nullable = false, precision = 10, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 10, scale = 6)
    private BigDecimal longitude;

    @Column(name = "base_load_kw", nullable = false, precision = 12, scale = 4)
    private BigDecimal baseLoadKw;

    // --- PV installation (nullable group) ---
    @Column(name = "pv_peak_power_kwp", precision = 12, scale = 4)
    private BigDecimal pvPeakPowerKwp;

    @Column(name = "pv_efficiency", precision = 8, scale = 4)
    private BigDecimal pvEfficiency;

    @Column(name = "pv_tilt_degrees")
    private Integer pvTiltDegrees;

    @Column(name = "pv_azimuth_degrees")
    private Integer pvAzimuthDegrees;

    // --- Energy storage (nullable group) ---
    @Column(name = "storage_capacity_kwh", precision = 12, scale = 4)
    private BigDecimal storageCapacityKwh;

    @Column(name = "storage_max_charge_kw", precision = 12, scale = 4)
    private BigDecimal storageMaxChargeKw;

    @Column(name = "storage_max_discharge_kw", precision = 12, scale = 4)
    private BigDecimal storageMaxDischargeKw;

    @Column(name = "storage_min_soc", precision = 8, scale = 4)
    private BigDecimal storageMinSoc;

    @Column(name = "storage_max_soc", precision = 8, scale = 4)
    private BigDecimal storageMaxSoc;

    @Column(name = "storage_initial_soc", precision = 8, scale = 4)
    private BigDecimal storageInitialSoc;

    @Column(name = "storage_efficiency", precision = 8, scale = 4)
    private BigDecimal storageEfficiency;

    // --- EV charger (nullable group) ---
    @Column(name = "ev_max_power_kw", precision = 12, scale = 4)
    private BigDecimal evMaxPowerKw;

    @Column(name = "ev_target_energy_kwh", precision = 12, scale = 4)
    private BigDecimal evTargetEnergyKwh;

    @Column(name = "ev_earliest_start_slot")
    private Integer evEarliestStartSlot;

    @Column(name = "ev_latest_end_slot")
    private Integer evLatestEndSlot;

    // --- Distribution tariff and VAT ---
    @Column(name = "tariff_type", nullable = false, length = 32)
    private String tariffType;

    @Column(name = "tariff_name", nullable = false, length = 128)
    private String tariffName;

    @Column(name = "tariff_default_rate", nullable = false, precision = 12, scale = 4)
    private BigDecimal tariffDefaultRate;

    @Column(name = "vat_rate", nullable = false, precision = 8, scale = 4)
    private BigDecimal vatRate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("startSlot ASC")
    private List<HouseholdTariffWindowEntity> tariffWindows = new ArrayList<>();

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<HouseholdApplianceEntity> appliances = new ArrayList<>();

    protected HouseholdProfileEntity() {
        // required by JPA
    }

    public HouseholdProfileEntity(UUID id) {
        this.id = id;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public void addTariffWindow(HouseholdTariffWindowEntity window) {
        window.setProfile(this);
        tariffWindows.add(window);
    }

    public void addAppliance(HouseholdApplianceEntity appliance) {
        appliance.setProfile(this);
        appliances.add(appliance);
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public void setLatitude(BigDecimal latitude) {
        this.latitude = latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public void setLongitude(BigDecimal longitude) {
        this.longitude = longitude;
    }

    public BigDecimal getBaseLoadKw() {
        return baseLoadKw;
    }

    public void setBaseLoadKw(BigDecimal baseLoadKw) {
        this.baseLoadKw = baseLoadKw;
    }

    public BigDecimal getPvPeakPowerKwp() {
        return pvPeakPowerKwp;
    }

    public void setPvPeakPowerKwp(BigDecimal pvPeakPowerKwp) {
        this.pvPeakPowerKwp = pvPeakPowerKwp;
    }

    public BigDecimal getPvEfficiency() {
        return pvEfficiency;
    }

    public void setPvEfficiency(BigDecimal pvEfficiency) {
        this.pvEfficiency = pvEfficiency;
    }

    public Integer getPvTiltDegrees() {
        return pvTiltDegrees;
    }

    public void setPvTiltDegrees(Integer pvTiltDegrees) {
        this.pvTiltDegrees = pvTiltDegrees;
    }

    public Integer getPvAzimuthDegrees() {
        return pvAzimuthDegrees;
    }

    public void setPvAzimuthDegrees(Integer pvAzimuthDegrees) {
        this.pvAzimuthDegrees = pvAzimuthDegrees;
    }

    public BigDecimal getStorageCapacityKwh() {
        return storageCapacityKwh;
    }

    public void setStorageCapacityKwh(BigDecimal storageCapacityKwh) {
        this.storageCapacityKwh = storageCapacityKwh;
    }

    public BigDecimal getStorageMaxChargeKw() {
        return storageMaxChargeKw;
    }

    public void setStorageMaxChargeKw(BigDecimal storageMaxChargeKw) {
        this.storageMaxChargeKw = storageMaxChargeKw;
    }

    public BigDecimal getStorageMaxDischargeKw() {
        return storageMaxDischargeKw;
    }

    public void setStorageMaxDischargeKw(BigDecimal storageMaxDischargeKw) {
        this.storageMaxDischargeKw = storageMaxDischargeKw;
    }

    public BigDecimal getStorageMinSoc() {
        return storageMinSoc;
    }

    public void setStorageMinSoc(BigDecimal storageMinSoc) {
        this.storageMinSoc = storageMinSoc;
    }

    public BigDecimal getStorageMaxSoc() {
        return storageMaxSoc;
    }

    public void setStorageMaxSoc(BigDecimal storageMaxSoc) {
        this.storageMaxSoc = storageMaxSoc;
    }

    public BigDecimal getStorageInitialSoc() {
        return storageInitialSoc;
    }

    public void setStorageInitialSoc(BigDecimal storageInitialSoc) {
        this.storageInitialSoc = storageInitialSoc;
    }

    public BigDecimal getStorageEfficiency() {
        return storageEfficiency;
    }

    public void setStorageEfficiency(BigDecimal storageEfficiency) {
        this.storageEfficiency = storageEfficiency;
    }

    public BigDecimal getEvMaxPowerKw() {
        return evMaxPowerKw;
    }

    public void setEvMaxPowerKw(BigDecimal evMaxPowerKw) {
        this.evMaxPowerKw = evMaxPowerKw;
    }

    public BigDecimal getEvTargetEnergyKwh() {
        return evTargetEnergyKwh;
    }

    public void setEvTargetEnergyKwh(BigDecimal evTargetEnergyKwh) {
        this.evTargetEnergyKwh = evTargetEnergyKwh;
    }

    public Integer getEvEarliestStartSlot() {
        return evEarliestStartSlot;
    }

    public void setEvEarliestStartSlot(Integer evEarliestStartSlot) {
        this.evEarliestStartSlot = evEarliestStartSlot;
    }

    public Integer getEvLatestEndSlot() {
        return evLatestEndSlot;
    }

    public void setEvLatestEndSlot(Integer evLatestEndSlot) {
        this.evLatestEndSlot = evLatestEndSlot;
    }

    public String getTariffType() {
        return tariffType;
    }

    public void setTariffType(String tariffType) {
        this.tariffType = tariffType;
    }

    public String getTariffName() {
        return tariffName;
    }

    public void setTariffName(String tariffName) {
        this.tariffName = tariffName;
    }

    public BigDecimal getTariffDefaultRate() {
        return tariffDefaultRate;
    }

    public void setTariffDefaultRate(BigDecimal tariffDefaultRate) {
        this.tariffDefaultRate = tariffDefaultRate;
    }

    public BigDecimal getVatRate() {
        return vatRate;
    }

    public void setVatRate(BigDecimal vatRate) {
        this.vatRate = vatRate;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<HouseholdTariffWindowEntity> getTariffWindows() {
        return tariffWindows;
    }

    public List<HouseholdApplianceEntity> getAppliances() {
        return appliances;
    }
}
