-- VoltFlow: optimized 24h schedules (96 x 15-min slots), their summary
-- and negative price recommendations.

CREATE TABLE daily_schedules (
    id                        UUID           PRIMARY KEY,
    household_profile_id      UUID           NOT NULL REFERENCES household_profiles (id) ON DELETE CASCADE,
    schedule_date             DATE           NOT NULL,
    optimization_mode         VARCHAR(32)    NOT NULL,

    -- ScheduleSummary
    total_pv_production_kwh   NUMERIC(14, 4) NOT NULL,
    total_consumption_kwh     NUMERIC(14, 4) NOT NULL,
    total_grid_import_kwh     NUMERIC(14, 4) NOT NULL,
    total_grid_export_kwh     NUMERIC(14, 4) NOT NULL,
    self_consumption_ratio    NUMERIC(8, 4)  NOT NULL,
    peak_hours_import_kwh     NUMERIC(14, 4) NOT NULL,
    total_import_cost_pln     NUMERIC(14, 2) NOT NULL,
    total_export_revenue_pln  NUMERIC(14, 2) NOT NULL,
    net_cost_pln              NUMERIC(14, 2) NOT NULL,
    net_cost_eur              NUMERIC(14, 2) NOT NULL,

    created_at                TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_daily_schedules_profile_date ON daily_schedules (household_profile_id, schedule_date);

-- One row per 15-minute slot (slot_index 0..95)
CREATE TABLE schedule_slots (
    id                     BIGSERIAL      PRIMARY KEY,
    daily_schedule_id      UUID           NOT NULL REFERENCES daily_schedules (id) ON DELETE CASCADE,
    slot_index             INTEGER        NOT NULL,

    -- Energy flows
    pv_production_kwh      NUMERIC(12, 4) NOT NULL,
    base_load_kwh          NUMERIC(12, 4) NOT NULL,
    appliances_load_kwh    NUMERIC(12, 4) NOT NULL,
    ev_charge_kwh          NUMERIC(12, 4) NOT NULL,
    battery_charge_kwh     NUMERIC(12, 4) NOT NULL,
    battery_discharge_kwh  NUMERIC(12, 4) NOT NULL,
    battery_soc_percent    NUMERIC(12, 4) NOT NULL,
    grid_import_kwh        NUMERIC(12, 4) NOT NULL,
    grid_export_kwh        NUMERIC(12, 4) NOT NULL,

    -- Money
    import_cost_pln        NUMERIC(14, 2) NOT NULL,
    export_revenue_pln     NUMERIC(14, 2) NOT NULL,
    net_cost_pln           NUMERIC(14, 2) NOT NULL,
    net_cost_eur           NUMERIC(14, 2) NOT NULL,

    grid_load_status       VARCHAR(32)    NOT NULL,
    active_appliances      TEXT           NOT NULL DEFAULT '',
    CONSTRAINT uq_schedule_slot_index UNIQUE (daily_schedule_id, slot_index)
);

-- Flattened sealed interface NegativePriceRecommendation (4 variants)
CREATE TABLE schedule_recommendations (
    id                      BIGSERIAL      PRIMARY KEY,
    daily_schedule_id       UUID           NOT NULL REFERENCES daily_schedules (id) ON DELETE CASCADE,
    recommendation_order    INTEGER        NOT NULL,
    recommendation_type     VARCHAR(32)    NOT NULL,

    -- NegativePriceWindow
    window_date             DATE           NOT NULL,
    start_slot              INTEGER        NOT NULL,
    end_slot                INTEGER        NOT NULL,
    min_rce_pln_per_kwh     NUMERIC(12, 4) NOT NULL,
    avg_rce_pln_per_kwh     NUMERIC(12, 4) NOT NULL,
    slot_count              INTEGER        NOT NULL,

    -- Variant-specific (nullable)
    recommended_charge_kwh  NUMERIC(12, 4),
    appliance_id            VARCHAR(128),
    appliance_name          VARCHAR(255),

    message                 TEXT           NOT NULL
);
