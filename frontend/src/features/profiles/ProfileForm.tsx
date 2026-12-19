import { useState } from 'react';
import type { FormEvent } from 'react';
import {
  BatteryCharging,
  Car,
  CheckCircle2,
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
  onSaved: (saved: ProfileResponse) => void;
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
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [savedBanner, setSavedBanner] = useState<string | null>(null);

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

  const buildAndValidatePayload = (): { payload?: SaveProfileRequest; validationError?: string } => {
    const trimmedName = name.trim();
    if (!trimmedName) {
      return { validationError: 'Nazwa profilu domu nie może być pusta.' };
    }

    const lat = Number(latitude);
    const lon = Number(longitude);
    if (!Number.isFinite(lat) || lat < -90 || lat > 90) {
      return { validationError: 'Szerokość geograficzna musi mieścić się w zakresie [-90, 90].' };
    }
    if (!Number.isFinite(lon) || lon < -180 || lon > 180) {
      return { validationError: 'Długość geograficzna musi mieścić się w zakresie [-180, 180].' };
    }

    const baseLoad = Number(baseLoadKw);
    if (!Number.isFinite(baseLoad) || baseLoad < 0) {
      return { validationError: 'Zużycie bazowe (kW) musi być liczbą nieujemną.' };
    }

    const vat = Number(vatRatePct) / 100;
    if (!Number.isFinite(vat) || vat < 0 || vat > 1) {
      return { validationError: 'Stawka VAT musi mieścić się w zakresie 0% – 100%.' };
    }

    let pvInstallation: SaveProfileRequest['pvInstallation'] = null;
    if (hasPv) {
      const peak = Number(pvPeakPowerKwp);
      const eff = Number(pvEfficiency);
      const tilt = Number(pvTiltDegrees);
      const az = Number(pvAzimuthDegrees);
      if (!Number.isFinite(peak) || peak <= 0) {
        return { validationError: 'Moc instalacji PV (kWp) musi być większa od 0.' };
      }
      if (!Number.isFinite(eff) || eff <= 0 || eff > 1) {
        return { validationError: 'Sprawność PV musi mieścić się w zakresie (0, 1].' };
      }
      if (!Number.isFinite(tilt) || tilt < 0 || tilt > 90) {
        return { validationError: 'Nachylenie paneli PV musi mieścić się w zakresie 0° – 90°.' };
      }
      if (!Number.isFinite(az) || az < 0 || az > 360) {
        return { validationError: 'Azymut paneli PV musi mieścić się w zakresie 0° – 360°.' };
      }
      pvInstallation = {
        peakPowerKwp: peak,
        efficiency: eff,
        tiltDegrees: Math.round(tilt),
        azimuthDegrees: Math.round(az),
      };
    }

    let energyStorage: SaveProfileRequest['energyStorage'] = null;
    if (hasStorage) {
      const cap = Number(capacityKwh);
      const maxChg = Number(maxChargePowerKw);
      const maxDis = Number(maxDischargePowerKw);
      const minSoc = Number(minSocPercent);
      const maxSoc = Number(maxSocPercent);
      const initSoc = Number(initialSocPercent);
      const rtEff = Number(roundTripEfficiency);
      if (cap <= 0 || maxChg <= 0 || maxDis <= 0) {
        return { validationError: 'Pojemność i moce magazynu energii muszą być większe od 0.' };
      }
      if (minSoc < 0 || maxSoc > 100 || minSoc >= maxSoc) {
        return { validationError: 'Dla magazynu energii musi zachodzić 0 ≤ SoC min < SoC max ≤ 100.' };
      }
      if (initSoc < minSoc || initSoc > maxSoc) {
        return { validationError: 'Początkowy SoC magazynu musi mieścić się między SoC min a SoC max.' };
      }
      if (!Number.isFinite(rtEff) || rtEff <= 0 || rtEff > 1) {
        return { validationError: 'Sprawność magazynu (round-trip) musi mieścić się w zakresie (0, 1].' };
      }
      energyStorage = {
        capacityKwh: cap,
        maxChargePowerKw: maxChg,
        maxDischargePowerKw: maxDis,
        minSocPercent: minSoc,
        maxSocPercent: maxSoc,
        initialSocPercent: initSoc,
        roundTripEfficiency: rtEff,
      };
    }

    let evCharger: SaveProfileRequest['evCharger'] = null;
    if (hasEv) {
      const maxP = Number(evMaxPowerKw);
      const target = Number(evTargetEnergyKwh);
      const start = Math.round(Number(evEarliestSlot));
      const end = Math.round(Number(evLatestSlot));
      if (maxP <= 0 || target <= 0) {
        return { validationError: 'Moc ładowarki EV i docelowa energia muszą być większe od 0.' };
      }
      if (start < 0 || end > 95 || start > end) {
        return { validationError: 'Okno czasowe ładowarki EV musi spełniać 0 ≤ start ≤ koniec ≤ 95.' };
      }
      evCharger = {
        maxPowerKw: maxP,
        targetEnergyKwh: target,
        earliestStartSlot: start,
        latestEndSlot: end,
      };
    }

    const trimmedTariffName = tariffName.trim();
    const defRate = Number(defaultRate);
    if (!trimmedTariffName) {
      return { validationError: 'Nazwa taryfy dystrybucyjnej nie może być pusta.' };
    }
    if (!Number.isFinite(defRate) || defRate < 0) {
      return { validationError: 'Domyślna stawka dystrybucji nie może być ujemna.' };
    }

    if (tariffType === 'ZONE') {
      if (windows.length === 0) {
        return { validationError: 'Taryfa strefowa (ZONE) wymaga co najmniej jednego okna czasowego.' };
      }
      for (let i = 0; i < windows.length; i++) {
        const w = windows[i];
        if (w.startSlot < 0 || w.endSlot > 95 || w.startSlot > w.endSlot) {
          return {
            validationError: `Okno taryfowe #${i + 1} musi mieć sloty w zakresie 0–95 (start ≤ koniec).`,
          };
        }
        if (!Number.isFinite(w.ratePlnPerKwh) || w.ratePlnPerKwh < 0) {
          return { validationError: `Stawka w oknie taryfowym #${i + 1} nie może być ujemna.` };
        }
      }
    }

    for (let i = 0; i < appliances.length; i++) {
      const a = appliances[i];
      if (!a.name.trim()) {
        return { validationError: `Urządzenie #${i + 1} musi mieć nazwę.` };
      }
      if (!Number.isFinite(a.powerKw) || a.powerKw <= 0) {
        return { validationError: `Moc urządzenia „${a.name}” musi być większa od 0.` };
      }
      if (a.durationSlots < 1) {
        return { validationError: `Czas trwania urządzenia „${a.name}” musi wynosić min. 1 slot.` };
      }
      if (a.earliestStartSlot < 0 || a.latestEndSlot > 95 || a.earliestStartSlot > a.latestEndSlot) {
        return {
          validationError: `Okno urządzenia „${a.name}” musi mieć sloty w zakresie 0–95 (start ≤ koniec).`,
        };
      }
      const windowLength = a.latestEndSlot - a.earliestStartSlot + 1;
      if (a.durationSlots > windowLength) {
        return {
          validationError: `Urządzenie „${a.name}” wymaga ${a.durationSlots} slotów, ale okno ma tylko ${windowLength}.`,
        };
      }
    }

    return {
      payload: {
        name: trimmedName,
        location: { latitude: lat, longitude: lon },
        baseLoadKw: baseLoad,
        pvInstallation,
        energyStorage,
        evCharger,
        appliances: appliances.map((a) => ({
          ...a,
          id: a.id.trim() || generateId('app'),
          name: a.name.trim(),
        })),
        distributionTariff: {
          type: tariffType,
          name: trimmedTariffName,
          defaultRatePlnPerKwh: defRate,
          windows: tariffType === 'ZONE' ? windows : [],
        },
        vatRate: vat,
      },
    };
  };

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setError(null);
    setSavedBanner(null);

    const { payload, validationError } = buildAndValidatePayload();
    if (validationError || !payload) {
      setError(new Error(validationError ?? 'Nieprawidłowe dane formularza.'));
      return;
    }

    setSaving(true);
    try {
      const saved = profile
        ? await updateProfile(profile.id, payload)
        : await createProfile(payload);
      setSavedBanner(
        profile
          ? `Zaktualizowano profil „${saved.name}”.`
          : `Utworzono nowy profil „${saved.name}”.`,
      );
      onSaved(saved);
    } catch (err) {
      setError(err);
    } finally {
      setSaving(false);
    }
  };

  return (
    <form className="vf-form-stack" onSubmit={(e) => void handleSubmit(e)} noValidate>
      {error !== null && <ErrorBanner error={error} onDismiss={() => setError(null)} />}

      {savedBanner && (
        <div
          className="vf-card"
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: 10,
            padding: '12px 16px',
            borderColor: 'var(--accent-emerald-border)',
            backgroundColor: 'var(--accent-emerald-soft)',
            color: 'var(--accent-emerald)',
            fontSize: 13,
            fontWeight: 500,
          }}
        >
          <CheckCircle2 size={16} />
          <span>{savedBanner}</span>
        </div>
      )}

      {/* 1. Dane podstawowe */}
      <section className="vf-card vf-form-stack" style={{ gap: 14 }}>
        <div className="vf-toggle-row">
          <h2 className="vf-toggle-title">
            <MapPin size={16} style={{ color: 'var(--accent-primary)' }} />
            Dane podstawowe i lokalizacja
          </h2>
          <div className="vf-preset-row">
            {CITY_PRESETS.map((city) => (
              <button
                key={city.label}
                type="button"
                className="vf-preset-chip"
                onClick={() => {
                  setLatitude(String(city.latitude));
                  setLongitude(String(city.longitude));
                  if (!name.trim()) {
                    setName(`Dom ${city.label}`);
                  }
                }}
              >
                {city.label}
              </button>
            ))}
          </div>
        </div>

        <div className="vf-form-grid">
          <label className="vf-field" style={{ gridColumn: 'span 2' }}>
            <span className="vf-label">Nazwa profilu</span>
            <input
              type="text"
              className="vf-input"
              placeholder="np. Dom Warszawa"
              value={name}
              onChange={(e) => setName(e.target.value)}
            />
          </label>
          <label className="vf-field">
            <span className="vf-label">Szerokość geog. (lat)</span>
            <input
              type="number"
              step="0.0001"
              className="vf-input tabular-nums"
              value={latitude}
              onChange={(e) => setLatitude(e.target.value)}
            />
          </label>
          <label className="vf-field">
            <span className="vf-label">Długość geog. (lon)</span>
            <input
              type="number"
              step="0.0001"
              className="vf-input tabular-nums"
              value={longitude}
              onChange={(e) => setLongitude(e.target.value)}
            />
          </label>
          <label className="vf-field">
            <span className="vf-label">Zużycie bazowe (kW)</span>
            <input
              type="number"
              step="0.05"
              min="0"
              className="vf-input tabular-nums"
              value={baseLoadKw}
              onChange={(e) => setBaseLoadKw(e.target.value)}
            />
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
              onChange={(e) => setVatRatePct(e.target.value)}
            />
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
                onChange={(e) => setPvPeakPowerKwp(e.target.value)}
              />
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
                onChange={(e) => setPvEfficiency(e.target.value)}
              />
            </label>
            <label className="vf-field">
              <span className="vf-label">Nachylenie (°)</span>
              <input
                type="number"
                min="0"
                max="90"
                className="vf-input tabular-nums"
                value={pvTiltDegrees}
                onChange={(e) => setPvTiltDegrees(e.target.value)}
              />
              <span className="vf-field-hint">0° poziom, 90° pion</span>
            </label>
            <label className="vf-field">
              <span className="vf-label">Azymut (°)</span>
              <input
                type="number"
                min="0"
                max="360"
                className="vf-input tabular-nums"
                value={pvAzimuthDegrees}
                onChange={(e) => setPvAzimuthDegrees(e.target.value)}
              />
              <span className="vf-field-hint">180° = południe</span>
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
                onChange={(e) => setCapacityKwh(e.target.value)}
              />
            </label>
            <label className="vf-field">
              <span className="vf-label">Max moc ładowania (kW)</span>
              <input
                type="number"
                step="0.1"
                min="0.1"
                className="vf-input tabular-nums"
                value={maxChargePowerKw}
                onChange={(e) => setMaxChargePowerKw(e.target.value)}
              />
            </label>
            <label className="vf-field">
              <span className="vf-label">Max moc rozład. (kW)</span>
              <input
                type="number"
                step="0.1"
                min="0.1"
                className="vf-input tabular-nums"
                value={maxDischargePowerKw}
                onChange={(e) => setMaxDischargePowerKw(e.target.value)}
              />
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
                onChange={(e) => setRoundTripEfficiency(e.target.value)}
              />
            </label>
            <label className="vf-field">
              <span className="vf-label">SoC min (%)</span>
              <input
                type="number"
                min="0"
                max="99"
                className="vf-input tabular-nums"
                value={minSocPercent}
                onChange={(e) => setMinSocPercent(e.target.value)}
              />
            </label>
            <label className="vf-field">
              <span className="vf-label">SoC max (%)</span>
              <input
                type="number"
                min="1"
                max="100"
                className="vf-input tabular-nums"
                value={maxSocPercent}
                onChange={(e) => setMaxSocPercent(e.target.value)}
              />
            </label>
            <label className="vf-field">
              <span className="vf-label">SoC początkowy (%)</span>
              <input
                type="number"
                min="0"
                max="100"
                className="vf-input tabular-nums"
                value={initialSocPercent}
                onChange={(e) => setInitialSocPercent(e.target.value)}
              />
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
                onChange={(e) => setEvMaxPowerKw(e.target.value)}
              />
            </label>
            <label className="vf-field">
              <span className="vf-label">Docelowa energia (kWh)</span>
              <input
                type="number"
                step="0.5"
                min="0.5"
                className="vf-input tabular-nums"
                value={evTargetEnergyKwh}
                onChange={(e) => setEvTargetEnergyKwh(e.target.value)}
              />
            </label>
            <label className="vf-field">
              <span className="vf-label">Najwcześniej (slot 0–95)</span>
              <input
                type="number"
                min="0"
                max="95"
                className="vf-input tabular-nums"
                value={evEarliestSlot}
                onChange={(e) => setEvEarliestSlot(e.target.value)}
              />
              <span className="vf-field-hint tabular-nums">
                Godzina: {slotToTime(Number(evEarliestSlot))}
              </span>
            </label>
            <label className="vf-field">
              <span className="vf-label">Najpóźniej (slot 0–95)</span>
              <input
                type="number"
                min="0"
                max="95"
                className="vf-input tabular-nums"
                value={evLatestSlot}
                onChange={(e) => setEvLatestSlot(e.target.value)}
              />
              <span className="vf-field-hint tabular-nums">
                Godzina: {slotToTime(Number(evLatestSlot))}
              </span>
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
              onChange={(e) => setTariffName(e.target.value)}
            />
          </label>
          <label className="vf-field">
            <span className="vf-label">Stawka domyślna (PLN/kWh)</span>
            <input
              type="number"
              step="0.01"
              min="0"
              className="vf-input tabular-nums"
              value={defaultRate}
              onChange={(e) => setDefaultRate(e.target.value)}
            />
          </label>
        </div>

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
                      onChange={(e) => updateWindow(idx, { startSlot: Number(e.target.value) })}
                    />
                    <span className="vf-field-hint tabular-nums">{slotToTime(win.startSlot)}</span>
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Slot końcowy</span>
                    <input
                      type="number"
                      min="0"
                      max="95"
                      className="vf-input tabular-nums"
                      value={win.endSlot}
                      onChange={(e) => updateWindow(idx, { endSlot: Number(e.target.value) })}
                    />
                    <span className="vf-field-hint tabular-nums">{slotToTime(win.endSlot)}</span>
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Stawka (PLN/kWh)</span>
                    <input
                      type="number"
                      step="0.01"
                      min="0"
                      className="vf-input tabular-nums"
                      value={win.ratePlnPerKwh}
                      onChange={(e) =>
                        updateWindow(idx, { ratePlnPerKwh: Number(e.target.value) })
                      }
                    />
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
                      onChange={(e) => updateAppliance(idx, { name: e.target.value })}
                    />
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Moc (kW)</span>
                    <input
                      type="number"
                      step="0.1"
                      min="0.1"
                      className="vf-input tabular-nums"
                      value={app.powerKw}
                      onChange={(e) => updateAppliance(idx, { powerKw: Number(e.target.value) })}
                    />
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Czas (sloty 15-min)</span>
                    <input
                      type="number"
                      min="1"
                      max="96"
                      className="vf-input tabular-nums"
                      value={app.durationSlots}
                      onChange={(e) =>
                        updateAppliance(idx, { durationSlots: Number(e.target.value) })
                      }
                    />
                    <span className="vf-field-hint tabular-nums">
                      {app.durationSlots * 15} min
                    </span>
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Start od (slot)</span>
                    <input
                      type="number"
                      min="0"
                      max="95"
                      className="vf-input tabular-nums"
                      value={app.earliestStartSlot}
                      onChange={(e) =>
                        updateAppliance(idx, { earliestStartSlot: Number(e.target.value) })
                      }
                    />
                    <span className="vf-field-hint tabular-nums">
                      {slotToTime(app.earliestStartSlot)}
                    </span>
                  </label>
                  <label className="vf-field">
                    <span className="vf-label">Koniec do (slot)</span>
                    <input
                      type="number"
                      min="0"
                      max="95"
                      className="vf-input tabular-nums"
                      value={app.latestEndSlot}
                      onChange={(e) =>
                        updateAppliance(idx, { latestEndSlot: Number(e.target.value) })
                      }
                    />
                    <span className="vf-field-hint tabular-nums">
                      {slotToTime(app.latestEndSlot)}
                    </span>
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
