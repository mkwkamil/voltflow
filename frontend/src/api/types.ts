// TypeScript contracts matching VoltFlow backend REST DTOs (/api/v1/*) 1:1.

export type OptimizationMode =
  | 'LOWEST_COST'
  | 'MAX_SELF_CONSUMPTION'
  | 'GRID_RELIEF';

export type GridLoadStatus =
  | 'RECOMMENDED_USE'
  | 'NORMAL'
  | 'SAVING_RECOMMENDED'
  | 'SAVING_REQUIRED';

export type ExportFormat = 'CSV' | 'JSON';

export type TariffType = 'FLAT' | 'ZONE';

export type RecommendationType =
  | 'CHARGE_BATTERY'
  | 'CHARGE_EV'
  | 'SHIFT_APPLIANCE'
  | 'INCREASE_CONSUMPTION';

// --- Household Profiles (/api/v1/profiles) ---

export interface GeoLocationDto {
  latitude: number;
  longitude: number;
}

export interface PvInstallationDto {
  peakPowerKwp: number;
  efficiency: number;
  tiltDegrees: number;
  azimuthDegrees: number;
}

export interface EnergyStorageDto {
  capacityKwh: number;
  maxChargePowerKw: number;
  maxDischargePowerKw: number;
  minSocPercent: number;
  maxSocPercent: number;
  initialSocPercent: number;
  roundTripEfficiency: number;
}

export interface EvChargerDto {
  maxPowerKw: number;
  targetEnergyKwh: number;
  earliestStartSlot: number;
  latestEndSlot: number;
}

export interface ApplianceDto {
  id: string;
  name: string;
  powerKw: number;
  durationSlots: number;
  earliestStartSlot: number;
  latestEndSlot: number;
}

export interface TariffWindowDto {
  startSlot: number;
  endSlot: number;
  ratePlnPerKwh: number;
}

export interface TariffDto {
  type: TariffType;
  name: string;
  defaultRatePlnPerKwh: number;
  windows?: TariffWindowDto[] | null;
}

export interface SaveProfileRequest {
  name: string;
  location: GeoLocationDto;
  baseLoadKw: number;
  pvInstallation: PvInstallationDto | null;
  energyStorage: EnergyStorageDto | null;
  evCharger: EvChargerDto | null;
  appliances: ApplianceDto[];
  distributionTariff: TariffDto;
  vatRate: number;
}

export interface ProfileResponse {
  id: string;
  name: string;
  location: GeoLocationDto;
  baseLoadKw: number;
  pvInstallation: PvInstallationDto | null;
  energyStorage: EnergyStorageDto | null;
  evCharger: EvChargerDto | null;
  appliances: ApplianceDto[];
  distributionTariff: TariffDto;
  vatRate: number;
}

// --- Schedules & Scenario Comparison (/api/v1/schedules) ---

export interface OptimizeScheduleRequest {
  householdProfileId: string;
  date: string; // YYYY-MM-DD
  mode: OptimizationMode;
  enabledApplianceIds?: string[];
  includeEvCharger?: boolean;
}

export interface CompareScenariosRequest {
  householdProfileId: string;
  date: string; // YYYY-MM-DD
  baselineLabel?: string;
  baselineMode: OptimizationMode;
  baselineWithoutStorage: boolean;
  alternativeLabel?: string;
  alternativeMode: OptimizationMode;
  alternativeWithoutStorage: boolean;
}

export interface ScheduleSummaryDto {
  totalPvProductionKwh: number;
  totalConsumptionKwh: number;
  totalGridImportKwh: number;
  totalGridExportKwh: number;
  selfConsumptionRatio: number;
  peakHoursImportKwh: number;
  totalImportCostPln: number;
  totalExportRevenuePln: number;
  netCostPln: number;
  netCostEur: number;
}

export interface ScheduleSlotDto {
  slotIndex: number;
  startTime: string; // HH:mm
  endTime: string;   // HH:mm
  pvProductionKwh: number;
  baseLoadKwh: number;
  appliancesLoadKwh: number;
  evChargeKwh: number;
  batteryChargeKwh: number;
  batteryDischargeKwh: number;
  batterySocPercent: number | null;
  gridImportKwh: number;
  gridExportKwh: number;
  importCostPln: number;
  exportRevenuePln: number;
  netCostPln: number;
  netCostEur: number;
  gridLoadStatus: GridLoadStatus;
  activeAppliances: string[];
}

export interface RecommendationDto {
  type: RecommendationType;
  startSlot: number;
  endSlot: number;
  startTime: string;
  endTime: string;
  minRcePlnPerKwh: number;
  avgRcePlnPerKwh: number;
  recommendedChargeKwh: number | null;
  applianceId: string | null;
  applianceName: string | null;
  message: string;
}

export interface DailyScheduleResponse {
  id: string;
  householdProfileId: string;
  date: string;
  mode: OptimizationMode;
  summary: ScheduleSummaryDto;
  slots: ScheduleSlotDto[];
  recommendations: RecommendationDto[];
}

export interface ScenarioComparisonResponse {
  baselineLabel: string;
  alternativeLabel: string;
  baselineNetCostPln: number;
  alternativeNetCostPln: number;
  savingsPln: number;
  savingsEur: number;
  savingsPercent: number;
  selfConsumptionDelta: number;
  gridImportDeltaKwh: number;
  peakHoursImportDeltaKwh: number;
}

// --- Market Prices (/api/v1/market/prices) ---

export interface PriceSlotDto {
  slotIndex: number;
  startTime: string;
  endTime: string;
  gridLoadStatus: GridLoadStatus;
  rcePlnPerKwh: number;
  distributionPlnPerKwh: number;
  importPriceNetPlnPerKwh: number;
  importPriceGrossPlnPerKwh: number;
  importPriceGrossEurPerKwh: number;
  exportPricePlnPerKwh: number;
  exportPriceEurPerKwh: number;
  negativeRce: boolean;
}

export interface NegativeWindowDto {
  startSlot: number;
  endSlot: number;
  startTime: string;
  endTime: string;
  slotCount: number;
  minRcePlnPerKwh: number;
  avgRcePlnPerKwh: number;
}

export interface MarketPricesResponse {
  date: string;
  eurToPlnRate: number;
  exchangeRateDate: string;
  slots: PriceSlotDto[];
  negativePriceWindows: NegativeWindowDto[];
}

// --- Historical Statistics (/api/v1/statistics) ---

export interface MetricStatsDto {
  average: number;
  median: number;
  min: number;
  max: number;
}

export interface HistoricalStatisticsResponse {
  daysCount: number;
  fromDate: string;
  toDate: string;
  netCostPln: MetricStatsDto;
  netCostEur: MetricStatsDto;
  selfConsumptionRatio: MetricStatsDto;
  pvProductionKwh: MetricStatsDto;
  gridImportKwh: MetricStatsDto;
}

// --- RFC 7807 ProblemDetail ---

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  field?: string;
  resource?: string;
  identifier?: string;
  source?: string;
  parameter?: string;
  errors?: Record<string, string>;
}
