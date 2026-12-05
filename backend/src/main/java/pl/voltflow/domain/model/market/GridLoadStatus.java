package pl.voltflow.domain.model.market;

/**
 * Grid load status from PSE Energy Compass (Kompas Energetyczny).
 */
public enum GridLoadStatus {
    RECOMMENDED_USE,
    NORMAL,
    SAVING_RECOMMENDED,
    SAVING_REQUIRED;

    /**
     * Returns true when PSE signals peak grid load requiring reduced consumption.
     */
    public boolean isPeakHour() {
        return this == SAVING_RECOMMENDED || this == SAVING_REQUIRED;
    }
}
