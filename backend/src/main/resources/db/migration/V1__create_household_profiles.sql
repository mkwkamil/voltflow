-- VoltFlow: household profiles with optional PV, energy storage, EV charger,
-- distribution tariff (FLAT / ZONE with windows) and appliances.

CREATE TABLE household_profiles (
    id                        UUID           PRIMARY KEY,
    name                      VARCHAR(255)   NOT NULL,
    latitude                  NUMERIC(10, 6) NOT NULL,
    longitude                 NUMERIC(10, 6) NOT NULL,
    base_load_kw              NUMERIC(12, 4) NOT NULL,

    -- PV installation (all NULL when Option.none())
    pv_peak_power_kwp         NUMERIC(12, 4),
    pv_efficiency             NUMERIC(8, 4),
    pv_tilt_degrees           INTEGER,
    pv_azimuth_degrees        INTEGER,

    -- Energy storage (all NULL when Option.none())
    storage_capacity_kwh      NUMERIC(12, 4),
    storage_max_charge_kw     NUMERIC(12, 4),
    storage_max_discharge_kw  NUMERIC(12, 4),
    storage_min_soc           NUMERIC(8, 4),
    storage_max_soc           NUMERIC(8, 4),
    storage_initial_soc       NUMERIC(8, 4),
    storage_efficiency        NUMERIC(8, 4),

    -- EV charger (all NULL when Option.none())
    ev_max_power_kw           NUMERIC(12, 4),
    ev_target_energy_kwh      NUMERIC(12, 4),
    ev_earliest_start_slot    INTEGER,
    ev_latest_end_slot        INTEGER,

    -- Distribution tariff and VAT
    tariff_type               VARCHAR(32)    NOT NULL,
    tariff_name               VARCHAR(128)   NOT NULL,
    tariff_default_rate       NUMERIC(12, 4) NOT NULL,
    vat_rate                  NUMERIC(8, 4)  NOT NULL,

    created_at                TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at                TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

-- Time windows of a ZoneTariff (e.g. G12 night zone)
CREATE TABLE household_tariff_windows (
    id                    BIGSERIAL      PRIMARY KEY,
    household_profile_id  UUID           NOT NULL REFERENCES household_profiles (id) ON DELETE CASCADE,
    start_slot            INTEGER        NOT NULL,
    end_slot              INTEGER        NOT NULL,
    rate_pln_per_kwh      NUMERIC(12, 4) NOT NULL
);

-- Uninterruptible appliances (washing machine, dishwasher, ...)
CREATE TABLE household_appliances (
    id                    BIGSERIAL      PRIMARY KEY,
    household_profile_id  UUID           NOT NULL REFERENCES household_profiles (id) ON DELETE CASCADE,
    appliance_id          VARCHAR(128)   NOT NULL,
    name                  VARCHAR(255)   NOT NULL,
    power_kw              NUMERIC(12, 4) NOT NULL,
    duration_slots        INTEGER        NOT NULL,
    earliest_start_slot   INTEGER        NOT NULL,
    latest_end_slot       INTEGER        NOT NULL,
    CONSTRAINT uq_household_appliance UNIQUE (household_profile_id, appliance_id)
);
