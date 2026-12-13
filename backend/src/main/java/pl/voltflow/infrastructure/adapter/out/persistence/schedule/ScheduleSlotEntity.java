package pl.voltflow.infrastructure.adapter.out.persistence.schedule;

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
 * JPA mapping of {@code schedule_slots} - full state of one 15-minute slot ({@code slot_index} 0..95).
 */
@Entity
@Table(name = "schedule_slots")
public class ScheduleSlotEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "daily_schedule_id", nullable = false)
    private DailyScheduleEntity schedule;

    @Column(name = "slot_index", nullable = false)
    private int slotIndex;

    // --- energy flows ---
    @Column(name = "pv_production_kwh", nullable = false, precision = 12, scale = 4)
    private BigDecimal pvProductionKwh;

    @Column(name = "base_load_kwh", nullable = false, precision = 12, scale = 4)
    private BigDecimal baseLoadKwh;

    @Column(name = "appliances_load_kwh", nullable = false, precision = 12, scale = 4)
    private BigDecimal appliancesLoadKwh;

    @Column(name = "ev_charge_kwh", nullable = false, precision = 12, scale = 4)
    private BigDecimal evChargeKwh;

    @Column(name = "battery_charge_kwh", nullable = false, precision = 12, scale = 4)
    private BigDecimal batteryChargeKwh;

    @Column(name = "battery_discharge_kwh", nullable = false, precision = 12, scale = 4)
    private BigDecimal batteryDischargeKwh;

    @Column(name = "battery_soc_percent", nullable = false, precision = 12, scale = 4)
    private BigDecimal batterySocPercent;

    @Column(name = "grid_import_kwh", nullable = false, precision = 12, scale = 4)
    private BigDecimal gridImportKwh;

    @Column(name = "grid_export_kwh", nullable = false, precision = 12, scale = 4)
    private BigDecimal gridExportKwh;

    // --- money ---
    @Column(name = "import_cost_pln", nullable = false, precision = 14, scale = 2)
    private BigDecimal importCostPln;

    @Column(name = "export_revenue_pln", nullable = false, precision = 14, scale = 2)
    private BigDecimal exportRevenuePln;

    @Column(name = "net_cost_pln", nullable = false, precision = 14, scale = 2)
    private BigDecimal netCostPln;

    @Column(name = "net_cost_eur", nullable = false, precision = 14, scale = 2)
    private BigDecimal netCostEur;

    @Column(name = "grid_load_status", nullable = false, length = 32)
    private String gridLoadStatus;

    /** Encoded {@code List<String>}, see {@link DailySchedulePersistenceMapper#encodeAppliances}. */
    @Column(name = "active_appliances", nullable = false, columnDefinition = "TEXT")
    private String activeAppliances = "";

    public ScheduleSlotEntity() {
        // required by JPA, also used by the mapper
    }

    public Long getId() {
        return id;
    }

    public DailyScheduleEntity getSchedule() {
        return schedule;
    }

    void setSchedule(DailyScheduleEntity schedule) {
        this.schedule = schedule;
    }

    public int getSlotIndex() {
        return slotIndex;
    }

    public void setSlotIndex(int slotIndex) {
        this.slotIndex = slotIndex;
    }

    public BigDecimal getPvProductionKwh() {
        return pvProductionKwh;
    }

    public void setPvProductionKwh(BigDecimal pvProductionKwh) {
        this.pvProductionKwh = pvProductionKwh;
    }

    public BigDecimal getBaseLoadKwh() {
        return baseLoadKwh;
    }

    public void setBaseLoadKwh(BigDecimal baseLoadKwh) {
        this.baseLoadKwh = baseLoadKwh;
    }

    public BigDecimal getAppliancesLoadKwh() {
        return appliancesLoadKwh;
    }

    public void setAppliancesLoadKwh(BigDecimal appliancesLoadKwh) {
        this.appliancesLoadKwh = appliancesLoadKwh;
    }

    public BigDecimal getEvChargeKwh() {
        return evChargeKwh;
    }

    public void setEvChargeKwh(BigDecimal evChargeKwh) {
        this.evChargeKwh = evChargeKwh;
    }

    public BigDecimal getBatteryChargeKwh() {
        return batteryChargeKwh;
    }

    public void setBatteryChargeKwh(BigDecimal batteryChargeKwh) {
        this.batteryChargeKwh = batteryChargeKwh;
    }

    public BigDecimal getBatteryDischargeKwh() {
        return batteryDischargeKwh;
    }

    public void setBatteryDischargeKwh(BigDecimal batteryDischargeKwh) {
        this.batteryDischargeKwh = batteryDischargeKwh;
    }

    public BigDecimal getBatterySocPercent() {
        return batterySocPercent;
    }

    public void setBatterySocPercent(BigDecimal batterySocPercent) {
        this.batterySocPercent = batterySocPercent;
    }

    public BigDecimal getGridImportKwh() {
        return gridImportKwh;
    }

    public void setGridImportKwh(BigDecimal gridImportKwh) {
        this.gridImportKwh = gridImportKwh;
    }

    public BigDecimal getGridExportKwh() {
        return gridExportKwh;
    }

    public void setGridExportKwh(BigDecimal gridExportKwh) {
        this.gridExportKwh = gridExportKwh;
    }

    public BigDecimal getImportCostPln() {
        return importCostPln;
    }

    public void setImportCostPln(BigDecimal importCostPln) {
        this.importCostPln = importCostPln;
    }

    public BigDecimal getExportRevenuePln() {
        return exportRevenuePln;
    }

    public void setExportRevenuePln(BigDecimal exportRevenuePln) {
        this.exportRevenuePln = exportRevenuePln;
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

    public String getGridLoadStatus() {
        return gridLoadStatus;
    }

    public void setGridLoadStatus(String gridLoadStatus) {
        this.gridLoadStatus = gridLoadStatus;
    }

    public String getActiveAppliances() {
        return activeAppliances;
    }

    public void setActiveAppliances(String activeAppliances) {
        this.activeAppliances = activeAppliances;
    }
}
