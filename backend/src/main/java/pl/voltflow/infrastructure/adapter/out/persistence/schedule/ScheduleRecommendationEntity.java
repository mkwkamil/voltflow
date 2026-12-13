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
import java.time.LocalDate;

/**
 * JPA mapping of {@code schedule_recommendations} - one flattened {@code NegativePriceRecommendation}.
 * Variant-specific columns are {@code null} when the variant does not use them.
 */
@Entity
@Table(name = "schedule_recommendations")
public class ScheduleRecommendationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "daily_schedule_id", nullable = false)
    private DailyScheduleEntity schedule;

    @Column(name = "recommendation_order", nullable = false)
    private int recommendationOrder;

    @Column(name = "recommendation_type", nullable = false, length = 32)
    private String recommendationType;

    // --- NegativePriceWindow ---
    @Column(name = "window_date", nullable = false)
    private LocalDate windowDate;

    @Column(name = "start_slot", nullable = false)
    private int startSlot;

    @Column(name = "end_slot", nullable = false)
    private int endSlot;

    @Column(name = "min_rce_pln_per_kwh", nullable = false, precision = 12, scale = 4)
    private BigDecimal minRcePlnPerKwh;

    @Column(name = "avg_rce_pln_per_kwh", nullable = false, precision = 12, scale = 4)
    private BigDecimal avgRcePlnPerKwh;

    @Column(name = "slot_count", nullable = false)
    private int slotCount;

    // --- variant-specific (nullable) ---
    @Column(name = "recommended_charge_kwh", precision = 12, scale = 4)
    private BigDecimal recommendedChargeKwh;

    @Column(name = "appliance_id", length = 128)
    private String applianceId;

    @Column(name = "appliance_name", length = 255)
    private String applianceName;

    @Column(name = "message", nullable = false, columnDefinition = "TEXT")
    private String message;

    public ScheduleRecommendationEntity() {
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

    public int getRecommendationOrder() {
        return recommendationOrder;
    }

    public void setRecommendationOrder(int recommendationOrder) {
        this.recommendationOrder = recommendationOrder;
    }

    public String getRecommendationType() {
        return recommendationType;
    }

    public void setRecommendationType(String recommendationType) {
        this.recommendationType = recommendationType;
    }

    public LocalDate getWindowDate() {
        return windowDate;
    }

    public void setWindowDate(LocalDate windowDate) {
        this.windowDate = windowDate;
    }

    public int getStartSlot() {
        return startSlot;
    }

    public void setStartSlot(int startSlot) {
        this.startSlot = startSlot;
    }

    public int getEndSlot() {
        return endSlot;
    }

    public void setEndSlot(int endSlot) {
        this.endSlot = endSlot;
    }

    public BigDecimal getMinRcePlnPerKwh() {
        return minRcePlnPerKwh;
    }

    public void setMinRcePlnPerKwh(BigDecimal minRcePlnPerKwh) {
        this.minRcePlnPerKwh = minRcePlnPerKwh;
    }

    public BigDecimal getAvgRcePlnPerKwh() {
        return avgRcePlnPerKwh;
    }

    public void setAvgRcePlnPerKwh(BigDecimal avgRcePlnPerKwh) {
        this.avgRcePlnPerKwh = avgRcePlnPerKwh;
    }

    public int getSlotCount() {
        return slotCount;
    }

    public void setSlotCount(int slotCount) {
        this.slotCount = slotCount;
    }

    public BigDecimal getRecommendedChargeKwh() {
        return recommendedChargeKwh;
    }

    public void setRecommendedChargeKwh(BigDecimal recommendedChargeKwh) {
        this.recommendedChargeKwh = recommendedChargeKwh;
    }

    public String getApplianceId() {
        return applianceId;
    }

    public void setApplianceId(String applianceId) {
        this.applianceId = applianceId;
    }

    public String getApplianceName() {
        return applianceName;
    }

    public void setApplianceName(String applianceName) {
        this.applianceName = applianceName;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
