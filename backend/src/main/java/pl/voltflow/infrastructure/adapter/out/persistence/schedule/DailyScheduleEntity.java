package pl.voltflow.infrastructure.adapter.out.persistence.schedule;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * JPA mapping of {@code daily_schedules} (V2 migration): one optimized day with its stored
 * {@code ScheduleSummary}, 96 slot rows and the negative price recommendations.
 */
@Entity
@Table(name = "daily_schedules")
public class DailyScheduleEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "household_profile_id", nullable = false)
    private UUID householdProfileId;

    @Column(name = "schedule_date", nullable = false)
    private LocalDate scheduleDate;

    @Column(name = "optimization_mode", nullable = false, length = 32)
    private String optimizationMode;

    // --- ScheduleSummary ---
    @Column(name = "total_pv_production_kwh", nullable = false, precision = 14, scale = 4)
    private BigDecimal totalPvProductionKwh;

    @Column(name = "total_consumption_kwh", nullable = false, precision = 14, scale = 4)
    private BigDecimal totalConsumptionKwh;

    @Column(name = "total_grid_import_kwh", nullable = false, precision = 14, scale = 4)
    private BigDecimal totalGridImportKwh;

    @Column(name = "total_grid_export_kwh", nullable = false, precision = 14, scale = 4)
    private BigDecimal totalGridExportKwh;

    @Column(name = "self_consumption_ratio", nullable = false, precision = 8, scale = 4)
    private BigDecimal selfConsumptionRatio;

    @Column(name = "peak_hours_import_kwh", nullable = false, precision = 14, scale = 4)
    private BigDecimal peakHoursImportKwh;

    @Column(name = "total_import_cost_pln", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalImportCostPln;

    @Column(name = "total_export_revenue_pln", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalExportRevenuePln;

    @Column(name = "net_cost_pln", nullable = false, precision = 14, scale = 2)
    private BigDecimal netCostPln;

    @Column(name = "net_cost_eur", nullable = false, precision = 14, scale = 2)
    private BigDecimal netCostEur;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "schedule", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("slotIndex ASC")
    private List<ScheduleSlotEntity> slots = new ArrayList<>();

    @OneToMany(mappedBy = "schedule", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("recommendationOrder ASC")
    private List<ScheduleRecommendationEntity> recommendations = new ArrayList<>();

    protected DailyScheduleEntity() {
        // required by JPA
    }

    public DailyScheduleEntity(UUID id, UUID householdProfileId) {
        this.id = id;
        this.householdProfileId = householdProfileId;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public void addSlot(ScheduleSlotEntity slot) {
        slot.setSchedule(this);
        slots.add(slot);
    }

    public void addRecommendation(ScheduleRecommendationEntity recommendation) {
        recommendation.setSchedule(this);
        recommendations.add(recommendation);
    }

    public UUID getId() {
        return id;
    }

    public UUID getHouseholdProfileId() {
        return householdProfileId;
    }

    public void setHouseholdProfileId(UUID householdProfileId) {
        this.householdProfileId = householdProfileId;
    }

    public LocalDate getScheduleDate() {
        return scheduleDate;
    }

    public void setScheduleDate(LocalDate scheduleDate) {
        this.scheduleDate = scheduleDate;
    }

    public String getOptimizationMode() {
        return optimizationMode;
    }

    public void setOptimizationMode(String optimizationMode) {
        this.optimizationMode = optimizationMode;
    }

    public BigDecimal getTotalPvProductionKwh() {
        return totalPvProductionKwh;
    }

    public void setTotalPvProductionKwh(BigDecimal totalPvProductionKwh) {
        this.totalPvProductionKwh = totalPvProductionKwh;
    }

    public BigDecimal getTotalConsumptionKwh() {
        return totalConsumptionKwh;
    }

    public void setTotalConsumptionKwh(BigDecimal totalConsumptionKwh) {
        this.totalConsumptionKwh = totalConsumptionKwh;
    }

    public BigDecimal getTotalGridImportKwh() {
        return totalGridImportKwh;
    }

    public void setTotalGridImportKwh(BigDecimal totalGridImportKwh) {
        this.totalGridImportKwh = totalGridImportKwh;
    }

    public BigDecimal getTotalGridExportKwh() {
        return totalGridExportKwh;
    }

    public void setTotalGridExportKwh(BigDecimal totalGridExportKwh) {
        this.totalGridExportKwh = totalGridExportKwh;
    }

    public BigDecimal getSelfConsumptionRatio() {
        return selfConsumptionRatio;
    }

    public void setSelfConsumptionRatio(BigDecimal selfConsumptionRatio) {
        this.selfConsumptionRatio = selfConsumptionRatio;
    }

    public BigDecimal getPeakHoursImportKwh() {
        return peakHoursImportKwh;
    }

    public void setPeakHoursImportKwh(BigDecimal peakHoursImportKwh) {
        this.peakHoursImportKwh = peakHoursImportKwh;
    }

    public BigDecimal getTotalImportCostPln() {
        return totalImportCostPln;
    }

    public void setTotalImportCostPln(BigDecimal totalImportCostPln) {
        this.totalImportCostPln = totalImportCostPln;
    }

    public BigDecimal getTotalExportRevenuePln() {
        return totalExportRevenuePln;
    }

    public void setTotalExportRevenuePln(BigDecimal totalExportRevenuePln) {
        this.totalExportRevenuePln = totalExportRevenuePln;
    }

    public BigDecimal getNetCostPln() {
        return netCostPln;
    }

    public void setNetCostPln(BigDecimal netCostPln) {
        this.netCostPln = netCostPln;
    }

    public BigDecimal getNetCostEur() {
        return netCostEur;
    }

    public void setNetCostEur(BigDecimal netCostEur) {
        this.netCostEur = netCostEur;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<ScheduleSlotEntity> getSlots() {
        return slots;
    }

    public List<ScheduleRecommendationEntity> getRecommendations() {
        return recommendations;
    }
}
