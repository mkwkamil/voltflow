package pl.voltflow.domain.model.schedule;

/**
 * Available 24-hour energy optimization strategies.
 */
public enum OptimizationMode {
    LOWEST_COST,
    MAX_SELF_CONSUMPTION,
    GRID_RELIEF
}
