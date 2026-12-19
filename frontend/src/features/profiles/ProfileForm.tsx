import { useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import {
  BatteryCharging,
  Car,
  Loader2,
  MapPin,
  Plug,
  Plus,
  Receipt,
  Save,
  Sun,
  Trash2,
} from 'lucide-react';
import { createProfile, updateProfile } from '../../api/client';
import type {
  ApplianceDto,
  ProfileResponse,
  SaveProfileRequest,
  TariffType,
  TariffWindowDto,
} from '../../api/types';
import { ErrorBanner } from '../../components/ErrorBanner';

interface ProfileFormProps {
  profile: ProfileResponse | null;
  onSaved: (saved: ProfileResponse, isNew: boolean) => void;
}

const CITY_PRESETS = [
  { label: 'Warszawa', latitude: 52.2297, longitude: 21.0122 },
  { label: 'Kraków', latitude: 50.0647, longitude: 19.945 },
  { label: 'Gdańsk', latitude: 54.352, longitude: 18.6466 },
  { label: 'Wrocław', latitude: 51.1079, longitude: 17.0385 },
];

const G12_WINDOWS: TariffWindowDto[] = [
  { startSlot: 0, endSlot: 23, ratePlnPerKwh: 0.18 },
  { startSlot: 52, endSlot: 59, ratePlnPerKwh: 0.18 },
  { startSlot: 88, endSlot: 95, ratePlnPerKwh: 0.18 },
];

function slotToTime(slot: number): string {
  if (!Number.isFinite(slot) || slot < 0 || slot > 95) {
    return '--:--';
  }
  const totalMinutes = Math.floor(slot) * 15;
  const hh = String(Math.floor(totalMinutes / 60)).padStart(2, '0');
  const mm = String(totalMinutes % 60).padStart(2, '0');
  return `${hh}:${mm}`;
}

function generateId(prefix: string): string {
  return `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 6)}`;
}

interface ValidationInput {
  name: string;
  latitude: string;
  longitude: string;
  baseLoadKw: string;
  vatRatePct: string;
  hasPv: boolean;
  pvPeakPowerKwp: string;
  pvEfficiency: string;
  pvTiltDegrees: string;
  pvAzimuthDegrees: string;
  hasStorage: boolean;
  capacityKwh: string;
  maxChargePowerKw: string;
  maxDischargePowerKw: string;
  minSocPercent: string;
  maxSocPercent: string;
  initialSocPercent: string;
  roundTripEfficiency: string;
  hasEv: boolean;
  evMaxPowerKw: string;
  evTargetEnergyKwh: string;
  evEarliestSlot: string;
  evLatestSlot: string;
  tariffType: TariffType;
  tariffName: string;
  defaultRate: string;
  windows: TariffWindowDto[];
  appliances: ApplianceDto[];
  includeEmptyText: boolean;
}

function collectFieldErrors(input: ValidationInput): Record<string, string> {
  const errors: Record<string, string> = {};

  if (input.includeEmptyText && !input.name.trim()) {
    errors.name = 'Nazwa profilu nie może być pusta.';
  }

  const lat = Number(input.latitude);
  if (input.latitude === '' || !Number.isFinite(lat) || lat < -90 || lat > 90) {
    errors.latitude = 'Zakres: -90 do 90';
  }

  const lon = Number(input.longitude);
  if (input.longitude === '' || !Number.isFinite(lon) || lon < -180 || lon > 180) {
    errors.longitude = 'Zakres: -180 do 180';
  }

  const baseLoad = Number(input.baseLoadKw);
  if (input.baseLoadKw === '' || !Number.isFinite(baseLoad) || baseLoad < 0) {
    errors.baseLoadKw = 'Musi być ≥ 0';
  }

  const vatPct = Number(input.vatRatePct);
  if (input.vatRatePct === '' || !Number.isFinite(vatPct) || vatPct < 0 || vatPct > 100) {
    errors.vatRatePct = 'Zakres: 0–100%';
  }

  if (input.hasPv) {
    const peak = Number(input.pvPeakPowerKwp);
    if (input.pvPeakPowerKwp === '' || !Number.isFinite(peak) || peak <= 0) {
      errors.pvPeakPowerKwp = 'Musi być > 0';
    }
    const eff = Number(input.pvEfficiency);
    if (input.pvEfficiency === '' || !Number.isFinite(eff) || eff <= 0 || eff > 1) {
      errors.pvEfficiency = 'Zakres: (0, 1]';
    }
    const tilt = Number(input.pvTiltDegrees);
    if (input.pvTiltDegrees === '' || !Number.isFinite(tilt) || tilt < 0 || tilt > 90) {
      errors.pvTiltDegrees = 'Zakres: 0°–90°';
    }
    const az = Number(input.pvAzimuthDegrees);
    if (input.pvAzimuthDegrees === '' || !Number.isFinite(az) || az < 0 || az > 360) {
      errors.pvAzimuthDegrees = 'Zakres: 0°–360°';
    }
  }

  if (input.hasStorage) {
    const cap = Number(input.capacityKwh);
    const maxChg = Number(input.maxChargePowerKw);
    const maxDis = Number(input.maxDischargePowerKw);
    const minSoc = Number(input.minSocPercent);
    const maxSoc = Number(input.maxSocPercent);
    const initSoc = Number(input.initialSocPercent);
    const rtEff = Number(input.roundTripEfficiency);

    if (input.capacityKwh === '' || !Number.isFinite(cap) || cap <= 0) {
      errors.capacityKwh = 'Musi być > 0';
    }
    if (input.maxChargePowerKw === '' || !Number.isFinite(maxChg) || maxChg <= 0) {
      errors.maxChargePowerKw = 'Musi być > 0';
    }
    if (input.maxDischargePowerKw === '' || !Number.isFinite(maxDis) || maxDis <= 0) {
      errors.maxDischargePowerKw = 'Musi być > 0';
    }
    if (input.roundTripEfficiency === '' || !Number.isFinite(rtEff) || rtEff <= 0 || rtEff > 1) {
      errors.roundTripEfficiency = 'Zakres: (0, 1]';
    }
    if (input.minSocPercent === '' || !Number.isFinite(minSoc) || minSoc < 0 || minSoc > 99) {
      errors.minSocPercent = 'Zakres: 0–99%';
    } else if (Number.isFinite(maxSoc) && minSoc >= maxSoc) {
      errors.minSocPercent = 'Musi być < SoC max';
    }
    if (input.maxSocPercent === '' || !Number.isFinite(maxSoc) || maxSoc < 1 || maxSoc > 100) {
      errors.maxSocPercent = 'Zakres: 1–100%';
    } else if (Number.isFinite(minSoc) && maxSoc <= minSoc) {
      errors.maxSocPercent = 'Musi być > SoC min';
    }
    if (
      input.initialSocPercent === '' ||
      !Number.isFinite(initSoc) ||
      initSoc < minSoc ||
      initSoc > maxSoc
    ) {
      errors.initialSocPercent = 'Musi być między min a max';
    }
  }

  if (input.hasEv) {
    const maxP = Number(input.evMaxPowerKw);
    const target = Number(input.evTargetEnergyKwh);
    const start = Math.round(Number(input.evEarliestSlot));
    const end = Math.round(Number(input.evLatestSlot));

    if (input.evMaxPowerKw === '' || !Number.isFinite(maxP) || maxP <= 0) {
      errors.evMaxPowerKw = 'Musi być > 0';
    }
    if (input.evTargetEnergyKwh === '' || !Number.isFinite(target) || target <= 0) {
      errors.evTargetEnergyKwh = 'Musi być > 0';
    }
    if (input.evEarliestSlot === '' || !Number.isFinite(start) || start < 0 || start > 95) {
      errors.evEarliestSlot = 'Zakres: 0–95';
    } else if (Number.isFinite(end) && start > end) {
      errors.evEarliestSlot = 'Musi być ≤ koniec';
    }
    if (input.evLatestSlot === '' || !Number.isFinite(end) || end < 0 || end > 95) {
      errors.evLatestSlot = 'Zakres: 0–95';
    } else if (Number.isFinite(start) && end < start) {
      errors.evLatestSlot = 'Musi być ≥ start';
    }
  }

  if (input.includeEmptyText && !input.tariffName.trim()) {
    errors.tariffName = 'Nazwa taryfy nie może być pusta.';
  }

  const defRate = Number(input.defaultRate);
  if (input.defaultRate === '' || !Number.isFinite(defRate) || defRate < 0) {
    errors.defaultRate = 'Musi być ≥ 0';
  }

  if (input.tariffType === 'ZONE') {
    if (input.includeEmptyText && input.windows.length === 0) {
      errors.tariffWindows = 'Taryfa strefowa wymaga co najmniej jednego okna.';
    }
    for (let i = 0; i < input.windows.length; i++) {
      const w = input.windows[i];
      if (!Number.isFinite(w.startSlot) || w.startSlot < 0 || w.startSlot > 95) {
        errors[`windows.${i}.startSlot`] = 'Zakres: 0–95';
      } else if (w.startSlot > w.endSlot) {
        errors[`windows.${i}.startSlot`] = 'Musi być ≤ koniec';
      }
      if (!Number.isFinite(w.endSlot) || w.endSlot < 0 || w.endSlot > 95) {
        errors[`windows.${i}.endSlot`] = 'Zakres: 0–95';
      } else if (w.endSlot < w.startSlot) {
        errors[`windows.${i}.endSlot`] = 'Musi być ≥ start';
      }
      if (!Number.isFinite(w.ratePlnPerKwh) || w.ratePlnPerKwh < 0) {
        errors[`windows.${i}.ratePlnPerKwh`] = 'Musi być ≥ 0';
      }
    }
  }

  for (let i = 0; i < input.appliances.length; i++) {
    const a = input.appliances[i];
    if (input.includeEmptyText && !a.name.trim()) {
      errors[`appliances.${i}.name`] = 'Podaj nazwę';
    }
    if (!Number.isFinite(a.powerKw) || a.powerKw <= 0) {
      errors[`appliances.${i}.powerKw`] = 'Musi być > 0';
    }
    const windowLength = a.latestEndSlot - a.earliestStartSlot + 1;
    if (!Number.isFinite(a.durationSlots) || a.durationSlots < 1) {
      errors[`appliances.${i}.durationSlots`] = 'Min. 1 slot';
    } else if (windowLength >= 1 && a.durationSlots > windowLength) {
      errors[`appliances.${i}.durationSlots`] = `Max ${windowLength} w oknie`;
    }
    if (
      !Number.isFinite(a.earliestStartSlot) ||
      a.earliestStartSlot < 0 ||
      a.earliestStartSlot > 95
    ) {
      errors[`appliances.${i}.earliestStartSlot`] = 'Zakres: 0–95';
    } else if (a.earliestStartSlot > a.latestEndSlot) {
      errors[`appliances.${i}.earliestStartSlot`] = 'Musi być ≤ koniec';
    }
    if (!Number.isFinite(a.latestEndSlot) || a.latestEndSlot < 0 || a.latestEndSlot > 95) {
      errors[`appliances.${i}.latestEndSlot`] = 'Zakres: 0–95';
    } else if (a.latestEndSlot < a.earliestStartSlot) {
      errors[`appliances.${i}.latestEndSlot`] = 'Musi być ≥ start';
    }
  }

  return errors;
}

export function ProfileForm({ profile, onSaved }: ProfileFormProps) {
  // Basic info
  const [name, setName] = useState(profile?.name ?? '');
  const [latitude, setLatitude] = useState(String(profile?.location.latitude ?? 52.2297));
  const [longitude, setLongitude] = useState(String(profile?.location.longitude ?? 21.0122));
  const [baseLoadKw, setBaseLoadKw] = useState(String(profile?.baseLoadKw ?? 0.6));
  const [vatRatePct, setVatRatePct] = useState(
    String(profile ? Math.round(profile.vatRate * 10000) / 100 : 23),
  );

  // PV installation
  const [hasPv, setHasPv] = useState(profile ? profile.pvInstallation !== null : true);
  const [pvPeakPowerKwp, setPvPeakPowerKwp] = useState(
    String(profile?.pvInstallation?.peakPowerKwp ?? 6.5),
  );
  const [pvEfficiency, setPvEfficiency] = useState(
    String(profile?.pvInstallation?.efficiency ?? 0.85),
  );
  const [pvTiltDegrees, setPvTiltDegrees] = useState(
    String(profile?.pvInstallation?.tiltDegrees ?? 35),
  );
  const [pvAzimuthDegrees, setPvAzimuthDegrees] = useState(
    String(profile?.pvInstallation?.azimuthDegrees ?? 180),
  );

  // Energy storage
  const [hasStorage, setHasStorage] = useState(profile ? profile.energyStorage !== null : true);
  const [capacityKwh, setCapacityKwh] = useState(
    String(profile?.energyStorage?.capacityKwh ?? 10.0),
  );
  const [maxChargePowerKw, setMaxChargePowerKw] = useState(
    String(profile?.energyStorage?.maxChargePowerKw ?? 5.0),
  );
  const [maxDischargePowerKw, setMaxDischargePowerKw] = useState(
    String(profile?.energyStorage?.maxDischargePowerKw ?? 5.0),
  );
  const [minSocPercent, setMinSocPercent] = useState(
    String(profile?.energyStorage?.minSocPercent ?? 10),
  );
  const [maxSocPercent, setMaxSocPercent] = useState(
    String(profile?.energyStorage?.maxSocPercent ?? 90),
  );
  const [initialSocPercent, setInitialSocPercent] = useState(
    String(profile?.energyStorage?.initialSocPercent ?? 50),
  );
  const [roundTripEfficiency, setRoundTripEfficiency] = useState(
    String(profile?.energyStorage?.roundTripEfficiency ?? 0.9),
  );

  // EV charger
  const [hasEv, setHasEv] = useState(profile ? profile.evCharger !== null : false);
  const [evMaxPowerKw, setEvMaxPowerKw] = useState(String(profile?.evCharger?.maxPowerKw ?? 7.4));
  const [evTargetEnergyKwh, setEvTargetEnergyKwh] = useState(
    String(profile?.evCharger?.targetEnergyKwh ?? 15.0),
  );
  const [evEarliestSlot, setEvEarliestSlot] = useState(
    String(profile?.evCharger?.earliestStartSlot ?? 0),
  );
  const [evLatestSlot, setEvLatestSlot] = useState(
    String(profile?.evCharger?.latestEndSlot ?? 95),
  );

  // Distribution tariff
  const [tariffType, setTariffType] = useState<TariffType>(
    profile?.distributionTariff.type === 'ZONE' ? 'ZONE' : 'FLAT',
  );
  const [tariffName, setTariffName] = useState(profile?.distributionTariff.name ?? 'G11');
  const [defaultRate, setDefaultRate] = useState(
    String(profile?.distributionTariff.defaultRatePlnPerKwh ?? 0.35),
  );
  const [windows, setWindows] = useState<TariffWindowDto[]>(
    profile?.distributionTariff.windows ? [...profile.distributionTariff.windows] : [],
  );

  // Appliances
  const [appliances, setAppliances] = useState<ApplianceDto[]>(
    profile?.appliances ? [...profile.appliances] : [],
  );

  // UI state
  const [submitted, setSubmitted] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<unknown>(null);

  const fieldErrors = useMemo(
    () =>
      collectFieldErrors({
        name,
        latitude,
        longitude,
        baseLoadKw,
        vatRatePct,
        hasPv,
        pvPeakPowerKwp,
        pvEfficiency,
        pvTiltDegrees,
        pvAzimuthDegrees,
        hasStorage,
        capacityKwh,
        maxChargePowerKw,
        maxDischargePowerKw,
        minSocPercent,
        maxSocPercent,
        initialSocPercent,
        roundTripEfficiency,
        hasEv,
        evMaxPowerKw,
        evTargetEnergyKwh,
        evEarliestSlot,
        evLatestSlot,
        tariffType,
        tariffName,
        defaultRate,
        windows,
        appliances,
        includeEmptyText: submitted,
      }),
    [
      name,
      latitude,
      longitude,
      baseLoadKw,
      vatRatePct,
      hasPv,
      pvPeakPowerKwp,
      pvEfficiency,
      pvTiltDegrees,
      pvAzimuthDegrees,
      hasStorage,
      capacityKwh,
      maxChargePowerKw,
      maxDischargePowerKw,
      minSocPercent,
      maxSocPercent,
      initialSocPercent,
      roundTripEfficiency,
      hasEv,
      evMaxPowerKw,
      evTargetEnergyKwh,
      evEarliestSlot,
      evLatestSlot,
      tariffType,
      tariffName,
      defaultRate,
      windows,
      appliances,
      submitted,
    ],
  );

  const handleTariffTypeChange = (nextType: TariffType) => {
    setTariffType(nextType);
    if (nextType === 'FLAT' && tariffName === 'G12') {
      setTariffName('G11');
    } else if (nextType === 'ZONE' && tariffName === 'G11') {
      setTariffName('G12');
    }
  };

  const applyG12Preset = () => {
    setTariffType('ZONE');
    setTariffName('G12');
    setDefaultRate('0.42');
    setWindows(G12_WINDOWS.map((w) => ({ ...w })));
  };

  const addWindow = () => {
    setWindows((prev) => [...prev, { startSlot: 0, endSlot: 23, ratePlnPerKwh: 0.18 }]);
  };

  const updateWindow = (index: number, patch: Partial<TariffWindowDto>) => {
    setWindows((prev) => prev.map((w, i) => (i === index ? { ...w, ...patch } : w)));
  };

  const removeWindow = (index: number) => {
    setWindows((prev) => prev.filter((_, i) => i !== index));
  };

  const addAppliance = (preset?: {
    name: string;
    powerKw: number;
    durationSlots: number;
    earliestStartSlot: number;
    latestEndSlot: number;
  }) => {
    setAppliances((prev) => [
      ...prev,
      {
        id: generateId('app'),
        name: preset?.name ?? 'Nowe urządzenie',
        powerKw: preset?.powerKw ?? 1.5,
        durationSlots: preset?.durationSlots ?? 4,
        earliestStartSlot: preset?.earliestStartSlot ?? 28,
        latestEndSlot: preset?.latestEndSlot ?? 84,
      },
    ]);
  };

  const updateAppliance = (index: number, patch: Partial<ApplianceDto>) => {
    setAppliances((prev) => prev.map((a, i) => (i === index ? { ...a, ...patch } : a)));
  };

  const removeAppliance = (index: number) => {
    setAppliances((prev) => prev.filter((_, i) => i !== index));
  };

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setSubmitted(true);
    setError(null);

    const submitErrors = collectFieldErrors({
      name,
      latitude,
      longitude,
      baseLoadKw,
      vatRatePct,
      hasPv,
      pvPeakPowerKwp,
      pvEfficiency,
      pvTiltDegrees,
      pvAzimuthDegrees,
      hasStorage,
      capacityKwh,
      maxChargePowerKw,
      maxDischargePowerKw,
      minSocPercent,
      maxSocPercent,
      initialSocPercent,
      roundTripEfficiency,
      hasEv,
      evMaxPowerKw,
      evTargetEnergyKwh,
      evEarliestSlot,
      evLatestSlot,
      tariffType,
      tariffName,
      defaultRate,
      windows,
      appliances,
      includeEmptyText: true,
    });

    const errorCount = Object.keys(submitErrors).length;
    if (errorCount > 0) {
      setError(
        new Error(
          errorCount === 1
            ? 'Popraw podświetlone pole przed zapisaniem profilu.'
            : `Popraw podświetlone pola (${errorCount}) przed zapisaniem profilu.`,
        ),
      );
      window.scrollTo({ top: 0, behavior: 'smooth' });
      return;
    }

    const payload: SaveProfileRequest = {
      name: name.trim(),
      location: { latitude: Number(latitude), longitude: Number(longitude) },
      baseLoadKw: Number(baseLoadKw),
      pvInstallation: hasPv
        ? {
            peakPowerKwp: Number(pvPeakPowerKwp),
            efficiency: Number(pvEfficiency),
            tiltDegrees: Math.round(Number(pvTiltDegrees)),
            azimuthDegrees: Math.round(Number(pvAzimuthDegrees)),
          }
        : null,
      energyStorage: hasStorage
        ? {
            capacityKwh: Number(capacityKwh),
            maxChargePowerKw: Number(maxChargePowerKw),
            maxDischargePowerKw: Number(maxDischargePowerKw),
            minSocPercent: Number(minSocPercent),
            maxSocPercent: Number(maxSocPercent),
            initialSocPercent: Number(initialSocPercent),
            roundTripEfficiency: Number(roundTripEfficiency),
          }
        : null,
      evCharger: hasEv
        ? {
            maxPowerKw: Number(evMaxPowerKw),
            targetEnergyKwh: Number(evTargetEnergyKwh),
            earliestStartSlot: Math.round(Number(evEarliestSlot)),
            latestEndSlot: Math.round(Number(evLatestSlot)),
          }
        : null,
      appliances: appliances.map((a) => ({
        ...a,
        id: a.id.trim() || generateId('app'),
        name: a.name.trim(),
      })),
      distributionTariff: {
        type: tariffType,
        name: tariffName.trim(),
        defaultRatePlnPerKwh: Number(defaultRate),
        windows: tariffType === 'ZONE' ? windows : [],
      },
      vatRate: Number(vatRatePct) / 100,
    };

    const isNew = profile === null;
    setSaving(true);
    try {
      const saved = profile
        ? await updateProfile(profile.id, payload)
        : await createProfile(payload);
      onSaved(saved, isNew);
    } catch (err) {
      setError(err);
    } finally {
      setSaving(false);
    }
  };

  return (
    <form className="vf-form-stack" onSubmit={(e) => void handleSubmit(e)} noValidate>
      {error !== null && <ErrorBanner error={error} onDismiss={() => setError(null)} />}

      {/* 1. Dane podstawowe */}
      <section className="vf-card vf-form-stack" style={{ gap: 14 }}>
        <div className="vf-toggle-row">
          <h2 className="vf-toggle-title">
            <MapPin size={16} style={{ color: 'var(--accent-primary)' }} />
            Dane podstawowe i lokalizacja
          </h2>
          <div className="vf-preset-row">
            {CITY_PRESETS.map((city) => {
              const isSelected =
                Number(latitude) === city.latitude && Number(longitude) === city.longitude;
              return (
                <button
                  key={city.label}
                  type="button"
                  className="vf-preset-chip"
                  data-active={isSelected}
                  onClick={() => {
                    setLatitude(String(city.latitude));
                    setLongitude(String(city.longitude));
                    const trimmed = name.trim();
                    const isPresetName =
                      trimmed === '' ||
                      CITY_PRESETS.some((preset) => `Dom ${preset.label}` === trimmed);
                    if (isPresetName) {
                      setName(`Dom ${city.label}`);
                    }
                  }}
                >
                  {city.label}
                </button>
              );
            })}
          </div>
        </div>

        <div className="vf-basic-grid">
          <label className="vf-field">
            <span className="vf-label">Nazwa profilu</span>
            <input
              type="text"
              className="vf-input"
              placeholder="np. Dom Warszawa"
              value={name}
              aria-invalid={Boolean(fieldErrors.name)}
              onChange={(e) => setName(e.target.value)}
            />
            {fieldErrors.name && <span className="vf-field-error">{fieldErrors.name}</span>}
          </label>
          <label className="vf-field">
            <span className="vf-label">Szerokość geog. (lat)</span>
            <input
              type="number"
              step="0.0001"
              className="vf-input tabular-nums"
              value={latitude}
              aria-invalid={Boolean(fieldErrors.latitude)}
              onChange={(e) => setLatitude(e.target.value)}
            />
            {fieldErrors.latitude && <span className="vf-field-error">{fieldErrors.latitude}</span>}
          </label>
          <label className="vf-field">
            <span className="vf-label">Długość geog. (lon)</span>
            <input
              type="number"
              step="0.0001"
              className="vf-input tabular-nums"
              value={longitude}
              aria-invalid={Boolean(fieldErrors.longitude)}
              onChange={(e) => setLongitude(e.target.value)}
            />
            {fieldErrors.longitude && (
              <span className="vf-field-error">{fieldErrors.longitude}</span>
            )}
          </label>
          <label className="vf-field">
            <span className="vf-label">Zużycie bazowe (kW)</span>
            <input
              type="number"
              step="0.05"
              min="0"
              className="vf-input tabular-nums"
              value={baseLoadKw}
              aria-invalid={Boolean(fieldErrors.baseLoadKw)}
              onChange={(e) => setBaseLoadKw(e.target.value)}
            />
            {fieldErrors.baseLoadKw && (
              <span className="vf-field-error">{fieldErrors.baseLoadKw}</span>
            )}
          </label>
          <label className="vf-field">
            <span className="vf-label">Stawka VAT (%)</span>
            <input
              type="number"
              step="1"
              min="0"
              max="100"
              className="vf-input tabular-nums"
              value={vatRatePct}
              aria-invalid={Boolean(fieldErrors.vatRatePct)}
              onChange={(e) => setVatRatePct(e.target.value)}
            />
            {fieldErrors.vatRatePct && (
              <span className="vf-field-error">{fieldErrors.vatRatePct}</span>
            )}
          </label>
        </div>
      </section>

      {/* 2. Instalacja PV */}
      <section className="vf-card vf-form-stack" style={{ gap: 14 }}>
        <div className="vf-toggle-row">
          <h2 className="vf-toggle-title">
            <Sun size={16} style={{ color: 'var(--accent-emerald)' }} />
            Instalacja fotowoltaiczna (PV)
          </h2>
          <button
            type="button"
            className="vf-switch-btn"
            aria-pressed={hasPv}
            onClick={() => setHasPv((prev) => !prev)}
          >
            {hasPv ? 'Włączona' : 'Wyłączona'}
          </button>
        </div>

        {hasPv && (
          <div className="vf-form-grid">
            <label className="vf-field">
              <span className="vf-label">Moc szczytowa (kWp)</span>
              <input
                type="number"
                step="0.1"
                min="0.1"
                className="vf-input tabular-nums"
                value={pvPeakPowerKwp}
                aria-invalid={Boolean(fieldErrors.pvPeakPowerKwp)}
                onChange={(e) => setPvPeakPowerKwp(e.target.value)}
              />
              {fieldErrors.pvPeakPowerKwp && (
                <span className="vf-field-error">{fieldErrors.pvPeakPowerKwp}</span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">Sprawność (0–1)</span>
              <input
                type="number"
                step="0.01"
                min="0.01"
                max="1"
                className="vf-input tabular-nums"
                value={pvEfficiency}
                aria-invalid={Boolean(fieldErrors.pvEfficiency)}
                onChange={(e) => setPvEfficiency(e.target.value)}
              />
              {fieldErrors.pvEfficiency && (
                <span className="vf-field-error">{fieldErrors.pvEfficiency}</span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">Nachylenie (°)</span>
              <input
                type="number"
                min="0"
                max="90"
                className="vf-input tabular-nums"
                value={pvTiltDegrees}
                aria-invalid={Boolean(fieldErrors.pvTiltDegrees)}
                onChange={(e) => setPvTiltDegrees(e.target.value)}
              />
              {fieldErrors.pvTiltDegrees ? (
                <span className="vf-field-error">{fieldErrors.pvTiltDegrees}</span>
              ) : (
                <span className="vf-field-hint">0° poziom, 90° pion</span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">Azymut (°)</span>
              <input
                type="number"
                min="0"
                max="360"
                className="vf-input tabular-nums"
                value={pvAzimuthDegrees}
                aria-invalid={Boolean(fieldErrors.pvAzimuthDegrees)}
                onChange={(e) => setPvAzimuthDegrees(e.target.value)}
              />
              {fieldErrors.pvAzimuthDegrees ? (
                <span className="vf-field-error">{fieldErrors.pvAzimuthDegrees}</span>
              ) : (
                <span className="vf-field-hint">180° = południe</span>
              )}
            </label>
          </div>
        )}
      </section>

      {/* 3. Magazyn energii */}
      <section className="vf-card vf-form-stack" style={{ gap: 14 }}>
        <div className="vf-toggle-row">
          <h2 className="vf-toggle-title">
            <BatteryCharging size={16} style={{ color: 'var(--accent-amber)' }} />
            Magazyn energii
          </h2>
          <button
            type="button"
            className="vf-switch-btn"
            aria-pressed={hasStorage}
            onClick={() => setHasStorage((prev) => !prev)}
          >
            {hasStorage ? 'Włączony' : 'Wyłączony'}
          </button>
        </div>

        {hasStorage && (
          <div className="vf-form-grid">
            <label className="vf-field">
              <span className="vf-label">Pojemność (kWh)</span>
              <input
                type="number"
                step="0.5"
                min="0.5"
                className="vf-input tabular-nums"
                value={capacityKwh}
                aria-invalid={Boolean(fieldErrors.capacityKwh)}
                onChange={(e) => setCapacityKwh(e.target.value)}
              />
              {fieldErrors.capacityKwh && (
                <span className="vf-field-error">{fieldErrors.capacityKwh}</span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">Max moc ładowania (kW)</span>
              <input
                type="number"
                step="0.1"
                min="0.1"
                className="vf-input tabular-nums"
                value={maxChargePowerKw}
                aria-invalid={Boolean(fieldErrors.maxChargePowerKw)}
                onChange={(e) => setMaxChargePowerKw(e.target.value)}
              />
              {fieldErrors.maxChargePowerKw && (
                <span className="vf-field-error">{fieldErrors.maxChargePowerKw}</span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">Max moc rozład. (kW)</span>
              <input
                type="number"
                step="0.1"
                min="0.1"
                className="vf-input tabular-nums"
                value={maxDischargePowerKw}
                aria-invalid={Boolean(fieldErrors.maxDischargePowerKw)}
                onChange={(e) => setMaxDischargePowerKw(e.target.value)}
              />
              {fieldErrors.maxDischargePowerKw && (
                <span className="vf-field-error">{fieldErrors.maxDischargePowerKw}</span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">Sprawność round-trip</span>
              <input
                type="number"
                step="0.01"
                min="0.01"
                max="1"
                className="vf-input tabular-nums"
                value={roundTripEfficiency}
                aria-invalid={Boolean(fieldErrors.roundTripEfficiency)}
                onChange={(e) => setRoundTripEfficiency(e.target.value)}
              />
              {fieldErrors.roundTripEfficiency && (
                <span className="vf-field-error">{fieldErrors.roundTripEfficiency}</span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">SoC min (%)</span>
              <input
                type="number"
                min="0"
                max="99"
                className="vf-input tabular-nums"
                value={minSocPercent}
                aria-invalid={Boolean(fieldErrors.minSocPercent)}
                onChange={(e) => setMinSocPercent(e.target.value)}
              />
              {fieldErrors.minSocPercent && (
                <span className="vf-field-error">{fieldErrors.minSocPercent}</span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">SoC max (%)</span>
              <input
                type="number"
                min="1"
                max="100"
                className="vf-input tabular-nums"
                value={maxSocPercent}
                aria-invalid={Boolean(fieldErrors.maxSocPercent)}
                onChange={(e) => setMaxSocPercent(e.target.value)}
              />
              {fieldErrors.maxSocPercent && (
                <span className="vf-field-error">{fieldErrors.maxSocPercent}</span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">SoC początkowy (%)</span>
              <input
                type="number"
                min="0"
                max="100"
                className="vf-input tabular-nums"
                value={initialSocPercent}
                aria-invalid={Boolean(fieldErrors.initialSocPercent)}
                onChange={(e) => setInitialSocPercent(e.target.value)}
              />
              {fieldErrors.initialSocPercent && (
                <span className="vf-field-error">{fieldErrors.initialSocPercent}</span>
              )}
            </label>
          </div>
        )}
      </section>

      {/* 4. Ładowarka EV */}
      <section className="vf-card vf-form-stack" style={{ gap: 14 }}>
        <div className="vf-toggle-row">
          <h2 className="vf-toggle-title">
            <Car size={16} style={{ color: 'var(--accent-cyan)' }} />
            Ładowarka samochodu EV (przerywalna)
          </h2>
          <button
            type="button"
            className="vf-switch-btn"
            aria-pressed={hasEv}
            onClick={() => setHasEv((prev) => !prev)}
          >
            {hasEv ? 'Włączona' : 'Wyłączona'}
          </button>
        </div>

        {hasEv && (
          <div className="vf-form-grid">
            <label className="vf-field">
              <span className="vf-label">Moc max (kW)</span>
              <input
                type="number"
                step="0.1"
                min="0.1"
                className="vf-input tabular-nums"
                value={evMaxPowerKw}
                aria-invalid={Boolean(fieldErrors.evMaxPowerKw)}
                onChange={(e) => setEvMaxPowerKw(e.target.value)}
              />
              {fieldErrors.evMaxPowerKw && (
                <span className="vf-field-error">{fieldErrors.evMaxPowerKw}</span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">Docelowa energia (kWh)</span>
              <input
                type="number"
                step="0.5"
                min="0.5"
                className="vf-input tabular-nums"
                value={evTargetEnergyKwh}
                aria-invalid={Boolean(fieldErrors.evTargetEnergyKwh)}
                onChange={(e) => setEvTargetEnergyKwh(e.target.value)}
              />
              {fieldErrors.evTargetEnergyKwh && (
                <span className="vf-field-error">{fieldErrors.evTargetEnergyKwh}</span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">Najwcześniej (slot 0–95)</span>
              <input
                type="number"
                min="0"
                max="95"
                className="vf-input tabular-nums"
                value={evEarliestSlot}
                aria-invalid={Boolean(fieldErrors.evEarliestSlot)}
                onChange={(e) => setEvEarliestSlot(e.target.value)}
              />
              {fieldErrors.evEarliestSlot ? (
                <span className="vf-field-error">{fieldErrors.evEarliestSlot}</span>
              ) : (
                <span className="vf-field-hint tabular-nums">
                  Godzina: {slotToTime(Number(evEarliestSlot))}
                </span>
              )}
            </label>
            <label className="vf-field">
              <span className="vf-label">Najpóźniej (slot 0–95)</span>
              <input
                type="number"
                min="0"
                max="95"
                className="vf-input tabular-nums"
                value={evLatestSlot}
                aria-invalid={Boolean(fieldErrors.evLatestSlot)}
                onChange={(e) => setEvLatestSlot(e.target.value)}
              />
              {fieldErrors.evLatestSlot ? (
                <span className="vf-field-error">{fieldErrors.evLatestSlot}</span>
              ) : (
                <span className="vf-field-hint tabular-nums">
                  Godzina: {slotToTime(Number(evLatestSlot))}
                </span>
              )}
            </label>
          </div>
        )}
      </section>

      {/* 5. Taryfa dystrybucyjna */}
      <section className="vf-card vf-form-stack" style={{ gap: 14 }}>
        <div className="vf-toggle-row">
          <h2 className="vf-toggle-title">
            <Receipt size={16} style={{ color: 'var(--accent-primary)' }} />
            Taryfa dystrybucyjna
          </h2>
          <div className="vf-preset-row">
            <button
              type="button"
              className="vf-preset-chip"
              data-active={tariffType === 'FLAT'}
              onClick={() => handleTariffTypeChange('FLAT')}
            >
              FLAT (G11)
            </button>
            <button
              type="button"
              className="vf-preset-chip"
              data-active={tariffType === 'ZONE'}
              onClick={() => handleTariffTypeChange('ZONE')}
            >
              ZONE (G12/G12w)
            </button>
            <button type="button" className="vf-preset-chip" onClick={applyG12Preset}>
              Wypełnij G12
            </button>
          </div>
        </div>

        <div className="vf-form-grid">
          <label className="vf-field">
            <span className="vf-label">Nazwa taryfy</span>
            <input
              type="text"
              className="vf-input"
              value={tariffName}
              aria-invalid={Boolean(fieldErrors.tariffName)}
              onChange={(e) => setTariffName(e.target.value)}
            />
            {fieldErrors.tariffName && (
              <span className="vf-field-error">{fieldErrors.tariffName}</span>
            )}
          </label>
          <label className="vf-field">
            <span className="vf-label">Stawka domyślna (PLN/kWh)</span>
            <input
              type="number"
              step="0.01"
              min="0"
              className="vf-input tabular-nums"
              value={defaultRate}
              aria-invalid={Boolean(fieldErrors.defaultRate)}
              onChange={(e) => setDefaultRate(e.target.value)}
            />
            {fieldErrors.defaultRate && (
              <span className="vf-field-error">{fieldErrors.defaultRate}</span>
            )}
          </label>
        </div>

        {fieldErrors.tariffWindows && (
          <span className="vf-field-error">{fieldErrors.tariffWindows}</span>
        )}

        {tariffType === 'ZONE' && (
          <div className="vf-subitem-list">
            {windows.map((win, idx) => (
              <div key={`win-${idx}`} className="vf-subitem-card">
                <div className="vf-subitem-head">
                  <span>Okno taryfowe #{idx + 1}</span>
                  <button
                    type="button"
                    className="vf-icon-btn"
                    style={{ width: 30, height: 30 }}
                    aria-label={`Usuń okno #${idx + 1}`}
                    onClick={() => removeWindow(idx)}
                  >
                    <Trash2 size={14} />
                  </button>
                </div>
                <div className="vf-form-grid">
                  <label className="vf-field">
                    <span className="vf-label">Slot początkowy</span>
                    <input
                      type="number"
                      min="0"
                      max="95"
                      className="vf-input tabular-nums"
                      value={win.startSlot}
                      aria-invalid={Boolean(fieldErrors[`windows.${idx}.startSlot`])}
                      onChange={(e) => updateWindow(idx, { startSlot: Number(e.target.value) })}
                    />
                    {fieldErrors[`windows.${idx}.startSlot`] ? (
                      <span className="vf-field-error">
                        {fieldErrors[`windows.${idx}.startSlot`]}
                      </span>
                    ) : (
                      <span className="vf-field-hint tabular-nums">{slotToTime(win.startSlot)}</span>
                    )}
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Slot końcowy</span>
                    <input
                      type="number"
                      min="0"
                      max="95"
                      className="vf-input tabular-nums"
                      value={win.endSlot}
                      aria-invalid={Boolean(fieldErrors[`windows.${idx}.endSlot`])}
                      onChange={(e) => updateWindow(idx, { endSlot: Number(e.target.value) })}
                    />
                    {fieldErrors[`windows.${idx}.endSlot`] ? (
                      <span className="vf-field-error">
                        {fieldErrors[`windows.${idx}.endSlot`]}
                      </span>
                    ) : (
                      <span className="vf-field-hint tabular-nums">{slotToTime(win.endSlot)}</span>
                    )}
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Stawka (PLN/kWh)</span>
                    <input
                      type="number"
                      step="0.01"
                      min="0"
                      className="vf-input tabular-nums"
                      value={win.ratePlnPerKwh}
                      aria-invalid={Boolean(fieldErrors[`windows.${idx}.ratePlnPerKwh`])}
                      onChange={(e) =>
                        updateWindow(idx, { ratePlnPerKwh: Number(e.target.value) })
                      }
                    />
                    {fieldErrors[`windows.${idx}.ratePlnPerKwh`] && (
                      <span className="vf-field-error">
                        {fieldErrors[`windows.${idx}.ratePlnPerKwh`]}
                      </span>
                    )}
                  </label>
                </div>
              </div>
            ))}

            <div>
              <button type="button" className="vf-btn" onClick={addWindow}>
                <Plus size={15} />
                Dodaj okno taryfowe
              </button>
            </div>
          </div>
        )}
      </section>

      {/* 6. Urządzenia domowe */}
      <section className="vf-card vf-form-stack" style={{ gap: 14 }}>
        <div className="vf-toggle-row">
          <h2 className="vf-toggle-title">
            <Plug size={16} style={{ color: 'var(--accent-primary)' }} />
            Urządzenia domowe (nieprzerywalne)
          </h2>
          <div className="vf-preset-row">
            <button
              type="button"
              className="vf-preset-chip"
              onClick={() =>
                addAppliance({
                  name: 'Pralka',
                  powerKw: 1.8,
                  durationSlots: 6,
                  earliestStartSlot: 28,
                  latestEndSlot: 84,
                })
              }
            >
              + Pralka
            </button>
            <button
              type="button"
              className="vf-preset-chip"
              onClick={() =>
                addAppliance({
                  name: 'Zmywarka',
                  powerKw: 1.5,
                  durationSlots: 8,
                  earliestStartSlot: 32,
                  latestEndSlot: 92,
                })
              }
            >
              + Zmywarka
            </button>
            <button type="button" className="vf-preset-chip" onClick={() => addAppliance()}>
              + Inne
            </button>
          </div>
        </div>

        {appliances.length === 0 ? (
          <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)' }}>
            Brak dodanych urządzeń sterowalnych. Użyj przycisków powyżej, aby dodać pralkę,
            zmywarkę lub inne urządzenie.
          </p>
        ) : (
          <div className="vf-subitem-list">
            {appliances.map((app, idx) => (
              <div key={app.id} className="vf-subitem-card">
                <div className="vf-subitem-head">
                  <span>{app.name || `Urządzenie #${idx + 1}`}</span>
                  <button
                    type="button"
                    className="vf-icon-btn"
                    style={{ width: 30, height: 30 }}
                    aria-label={`Usuń urządzenie ${app.name}`}
                    onClick={() => removeAppliance(idx)}
                  >
                    <Trash2 size={14} />
                  </button>
                </div>

                <div className="vf-form-grid">
                  <label className="vf-field">
                    <span className="vf-label">Nazwa</span>
                    <input
                      type="text"
                      className="vf-input"
                      value={app.name}
                      aria-invalid={Boolean(fieldErrors[`appliances.${idx}.name`])}
                      onChange={(e) => updateAppliance(idx, { name: e.target.value })}
                    />
                    {fieldErrors[`appliances.${idx}.name`] && (
                      <span className="vf-field-error">
                        {fieldErrors[`appliances.${idx}.name`]}
                      </span>
                    )}
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Moc (kW)</span>
                    <input
                      type="number"
                      step="0.1"
                      min="0.1"
                      className="vf-input tabular-nums"
                      value={app.powerKw}
                      aria-invalid={Boolean(fieldErrors[`appliances.${idx}.powerKw`])}
                      onChange={(e) => updateAppliance(idx, { powerKw: Number(e.target.value) })}
                    />
                    {fieldErrors[`appliances.${idx}.powerKw`] && (
                      <span className="vf-field-error">
                        {fieldErrors[`appliances.${idx}.powerKw`]}
                      </span>
                    )}
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Czas (sloty 15-min)</span>
                    <input
                      type="number"
                      min="1"
                      max="96"
                      className="vf-input tabular-nums"
                      value={app.durationSlots}
                      aria-invalid={Boolean(fieldErrors[`appliances.${idx}.durationSlots`])}
                      onChange={(e) =>
                        updateAppliance(idx, { durationSlots: Number(e.target.value) })
                      }
                    />
                    {fieldErrors[`appliances.${idx}.durationSlots`] ? (
                      <span className="vf-field-error">
                        {fieldErrors[`appliances.${idx}.durationSlots`]}
                      </span>
                    ) : (
                      <span className="vf-field-hint tabular-nums">
                        {app.durationSlots * 15} min
                      </span>
                    )}
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Start od (slot)</span>
                    <input
                      type="number"
                      min="0"
                      max="95"
                      className="vf-input tabular-nums"
                      value={app.earliestStartSlot}
                      aria-invalid={Boolean(fieldErrors[`appliances.${idx}.earliestStartSlot`])}
                      onChange={(e) =>
                        updateAppliance(idx, { earliestStartSlot: Number(e.target.value) })
                      }
                    />
                    {fieldErrors[`appliances.${idx}.earliestStartSlot`] ? (
                      <span className="vf-field-error">
                        {fieldErrors[`appliances.${idx}.earliestStartSlot`]}
                      </span>
                    ) : (
                      <span className="vf-field-hint tabular-nums">
                        {slotToTime(app.earliestStartSlot)}
                      </span>
                    )}
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Koniec do (slot)</span>
                    <input
                      type="number"
                      min="0"
                      max="95"
                      className="vf-input tabular-nums"
                      value={app.latestEndSlot}
                      aria-invalid={Boolean(fieldErrors[`appliances.${idx}.latestEndSlot`])}
                      onChange={(e) =>
                        updateAppliance(idx, { latestEndSlot: Number(e.target.value) })
                      }
                    />
                    {fieldErrors[`appliances.${idx}.latestEndSlot`] ? (
                      <span className="vf-field-error">
                        {fieldErrors[`appliances.${idx}.latestEndSlot`]}
                      </span>
                    ) : (
                      <span className="vf-field-hint tabular-nums">
                        {slotToTime(app.latestEndSlot)}
                      </span>
                    )}
                  </label>
                </div>
              </div>
            ))}
          </div>
        )}
      </section>

      {/* Footer Save Bar */}
      <div className="vf-form-footer">
        <span style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
          {profile
            ? `Edytujesz istniejący profil (ID: ${profile.id.slice(0, 8)}…)`
            : 'Tworzysz nowy profil domu w PostgreSQL.'}
        </span>
        <button type="submit" className="vf-btn vf-btn-primary" disabled={saving}>
          {saving ? (
            <Loader2 size={15} className="vf-spinner" style={{ color: 'var(--text-inverse)' }} />
          ) : (
            <Save size={15} />
          )}
          {saving ? 'Zapisywanie...' : profile ? 'Zapisz zmiany' : 'Utwórz profil'}
        </button>
      </div>
    </form>
  );
}
