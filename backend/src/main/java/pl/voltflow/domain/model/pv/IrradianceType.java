package pl.voltflow.domain.model.pv;

/**
 * Type of solar irradiance measurement provided by the weather forecast.
 * Prevents double-applying tilt and azimuth orientation factors for tilted forecasts.
 */
public enum IrradianceType {
    GLOBAL_TILTED,
    HORIZONTAL
}
