import { useState } from 'react';
import {
  BatteryCharging,
  Coins,
  FileJson,
  FileSpreadsheet,
  Home,
  Loader2,
  Play,
  ShieldCheck,
  SlidersHorizontal,
  Sparkles,
  Sun,
  Zap,
} from 'lucide-react';
import { downloadScheduleExport, optimizeSchedule } from '../../api/client';
import type {
  DailyScheduleResponse,
  ExportFormat,
  OptimizationMode,
  ProfileResponse,
} from '../../api/types';
import { ErrorBanner } from '../../components/ErrorBanner';
import { LoadingState } from '../../components/LoadingState';
import { useToast } from '../../components/toastContext';
import { BatterySocChart } from './BatterySocChart';
import { EnergyFlowChart } from './EnergyFlowChart';
import { RecommendationsPanel } from './RecommendationsPanel';
import { ScheduleKpiCards } from './ScheduleKpiCards';
import { ScheduleTable } from './ScheduleTable';
import './dashboard.css';

interface DashboardPageProps {
  activeProfile: ProfileResponse | null;
  selectedDate: string;
  onNavigateToProfiles: () => void;
}

const OPTIMIZATION_MODES: Array<{
  id: OptimizationMode;
  label: string;
  description: string;
  icon: typeof Coins;
}> = [
  {
    id: 'LOWEST_COST',
    label: 'Najniższy koszt',
    description: 'Minimalizacja rachunku PLN (RCE + taryfa + VAT)',
    icon: Coins,
  },
  {
    id: 'MAX_SELF_CONSUMPTION',
    label: 'Autokonsumpcja PV',
    description: 'Maksymalne zużycie własnej energii z fotowoltaiki',
    icon: Sun,
  },
  {
    id: 'GRID_RELIEF',
    label: 'Odciążenie sieci',
    description: 'Unikanie godzin szczytu z Kompasu PSE',
    icon: ShieldCheck,
  },
];

function modeLabel(mode: OptimizationMode): string {
  return OPTIMIZATION_MODES.find((m) => m.id === mode)?.label ?? mode;
}

export function DashboardPage({
  activeProfile,
  selectedDate,
  onNavigateToProfiles,
}: DashboardPageProps) {
  const { showToast } = useToast();
  const [mode, setMode] = useState<OptimizationMode>('LOWEST_COST');
  const [schedule, setSchedule] = useState<DailyScheduleResponse | null>(null);
  const [loading, setLoading] = useState<boolean>(false);
  const [error, setError] = useState<unknown>(null);

  const [exportingFormat, setExportingFormat] = useState<ExportFormat | null>(null);
  const [disabledKeysByProfile, setDisabledKeysByProfile] = useState<Record<string, string[]>>({});

  const disabledKeys = activeProfile ? (disabledKeysByProfile[activeProfile.id] ?? []) : [];
  const disabledSet = new Set(disabledKeys);

  const toggleDeviceKey = (key: string) => {
    if (!activeProfile) {
      return;
    }
    const profileId = activeProfile.id;
    setDisabledKeysByProfile((prev) => {
      const current = prev[profileId] ?? [];
      const exists = current.includes(key);
      const next = exists ? current.filter((k) => k !== key) : [...current, key];
      return { ...prev, [profileId]: next };
    });
  };

  const hasSelectableDevices =
    activeProfile !== null &&
    (activeProfile.appliances.length > 0 || activeProfile.evCharger !== null);

  const allDeviceKeys = activeProfile
    ? [
        ...activeProfile.appliances.map((a) => `app:${a.id}`),
        ...(activeProfile.evCharger ? ['ev'] : []),
      ]
    : [];
  const totalDeviceCount = allDeviceKeys.length;
  const enabledAppliancesCount = activeProfile
    ? activeProfile.appliances.filter((a) => !disabledSet.has(`app:${a.id}`)).length
    : 0;
  const evEnabled = activeProfile?.evCharger !== null && activeProfile?.evCharger !== undefined && !disabledSet.has('ev');
  const activeDeviceCount = enabledAppliancesCount + (evEnabled ? 1 : 0);
  const allDevicesEnabled = totalDeviceCount > 0 && activeDeviceCount === totalDeviceCount;

  const toggleAllDevices = () => {
    if (!activeProfile) {
      return;
    }
    const profileId = activeProfile.id;
    setDisabledKeysByProfile((prev) => ({
      ...prev,
      [profileId]: allDevicesEnabled ? allDeviceKeys : [],
    }));
  };

  const handleOptimize = async () => {
    if (!activeProfile) {
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const result = await optimizeSchedule({
        householdProfileId: activeProfile.id,
        date: selectedDate,
        mode,
        enabledApplianceIds: activeProfile.appliances
          .filter((a) => !disabledSet.has(`app:${a.id}`))
          .map((a) => a.id),
        includeEvCharger: activeProfile.evCharger !== null && !disabledSet.has('ev'),
      });
      setSchedule(result);
      showToast(`Wygenerowano harmonogram na ${result.date}.`);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  };

  const handleExport = async (format: ExportFormat) => {
    if (!schedule) {
      return;
    }
    setExportingFormat(format);
    setError(null);
    try {
      const filename = await downloadScheduleExport(schedule.id, format);
      showToast(`Wyeksportowano plik ${filename}`);
    } catch (err) {
      setError(err);
    } finally {
      setExportingFormat(null);
    }
  };

  const activeModeInfo = OPTIMIZATION_MODES.find((m) => m.id === mode);

  return (
    <>
      <div className="vf-page-header">
        <div>
          <h1 className="vf-page-title">Dashboard optymalizacji 24h</h1>
          <p className="vf-page-subtitle">
            {activeProfile
              ? `${activeProfile.name} · ${selectedDate} · ${activeModeInfo?.description ?? ''}`
              : 'Wybierz lub utwórz profil domu, aby wygenerować 24-godzinny harmonogram (96 slotów 15-min).'}
          </p>
        </div>

        {schedule && (
          <div className="vf-toolbar-actions">
            <button
              type="button"
              className="vf-btn"
              disabled={exportingFormat !== null}
              onClick={() => void handleExport('CSV')}
            >
              {exportingFormat === 'CSV' ? (
                <Loader2 size={15} className="vf-spinner" />
              ) : (
                <FileSpreadsheet size={15} />
              )}
              Pobierz CSV
            </button>
            <button
              type="button"
              className="vf-btn"
              disabled={exportingFormat !== null}
              onClick={() => void handleExport('JSON')}
            >
              {exportingFormat === 'JSON' ? (
                <Loader2 size={15} className="vf-spinner" />
              ) : (
                <FileJson size={15} />
              )}
              Pobierz JSON
            </button>
          </div>
        )}
      </div>

      {/* Mode Selector + Optimize Action Toolbar */}
      <section className="vf-dashboard-toolbar" aria-label="Sterowanie optymalizacją">
        <div className="vf-toolbar-top">
          <div className="vf-mode-group" role="radiogroup" aria-label="Tryb optymalizacji">
            {OPTIMIZATION_MODES.map((item) => {
              const Icon = item.icon;
              const isActive = mode === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  role="radio"
                  aria-checked={isActive}
                  className="vf-mode-btn"
                  data-active={isActive}
                  title={item.description}
                  onClick={() => setMode(item.id)}
                >
                  <Icon size={15} className="vf-mode-icon" />
                  <span>{item.label}</span>
                </button>
              );
            })}
          </div>

          <div className="vf-toolbar-actions">
            <button
              type="button"
              className="vf-btn vf-btn-primary"
              disabled={!activeProfile || loading}
              onClick={() => void handleOptimize()}
            >
              {loading ? (
                <Loader2 size={15} className="vf-spinner" style={{ color: 'var(--text-inverse)' }} />
              ) : (
                <Play size={15} />
              )}
              {loading ? 'Optymalizowanie...' : 'Optymalizuj 24h'}
            </button>
          </div>
        </div>

        {hasSelectableDevices && activeProfile && (
          <div className="vf-device-picker-row" role="group" aria-label="Urządzenia planowane dzisiaj">
            <div className="vf-device-picker-head">
              <span className="vf-device-picker-label">
                Planowane dzisiaj{' '}
                <span className="vf-device-picker-count tabular-nums">
                  {activeDeviceCount}/{totalDeviceCount}
                </span>
              </span>
              <button
                type="button"
                className="vf-device-toggle-all"
                onClick={toggleAllDevices}
              >
                {allDevicesEnabled ? 'Odznacz wszystkie' : 'Zaznacz wszystkie'}
              </button>
            </div>

            <div className="vf-device-chip-list">
              {activeProfile.appliances.map((appliance) => {
                const key = `app:${appliance.id}`;
                const enabled = !disabledSet.has(key);
                return (
                  <button
                    key={key}
                    type="button"
                    aria-pressed={enabled}
                    className="vf-device-chip"
                    data-enabled={enabled}
                    onClick={() => toggleDeviceKey(key)}
                  >
                    <span className="vf-device-dot" aria-hidden="true" />
                    <span>{appliance.name}</span>
                    <span className="vf-device-chip-meta tabular-nums">{appliance.powerKw} kW</span>
                  </button>
                );
              })}

              {activeProfile.evCharger && (
                <button
                  type="button"
                  aria-pressed={evEnabled}
                  className="vf-device-chip"
                  data-enabled={evEnabled}
                  onClick={() => toggleDeviceKey('ev')}
                >
                  <span className="vf-device-dot" aria-hidden="true" />
                  <span>Ładowarka EV</span>
                  <span className="vf-device-chip-meta tabular-nums">
                    {activeProfile.evCharger.targetEnergyKwh} kWh
                  </span>
                </button>
              )}
            </div>
          </div>
        )}
      </section>

      {error !== null && (
        <ErrorBanner
          error={error}
          onRetry={activeProfile ? () => void handleOptimize() : undefined}
          onDismiss={() => setError(null)}
        />
      )}

      {!activeProfile ? (
        <section className="vf-card vf-empty-card">
          <span className="vf-empty-icon">
            <Home size={20} />
          </span>
          <div>
            <h2 style={{ margin: 0, fontSize: 16, fontWeight: 600 }}>Brak aktywnego profilu domu</h2>
            <p style={{ margin: '6px 0 0', color: 'var(--text-secondary)', maxWidth: 520 }}>
              Skonfiguruj najpierw profil domu (lokalizację, taryfę dystrybucyjną oraz opcjonalnie PV,
              magazyn energii, ładowarkę EV i urządzenia), aby uruchomić silnik optymalizacji 24h.
            </p>
          </div>
          <button type="button" className="vf-btn vf-btn-primary" onClick={onNavigateToProfiles}>
            Przejdź do konfiguratora profilu
          </button>
        </section>
      ) : loading ? (
        <LoadingState message="Pobieranie cen PSE, nasłonecznienia Open-Meteo, kursu NBP i układanie harmonogramu 96 slotów..." />
      ) : !schedule ? (
        <section className="vf-card vf-ready-card" aria-label="Podsumowanie gotowości do optymalizacji">
          <div className="vf-ready-head">
            <div className="vf-ready-title-wrap">
              <span className="vf-empty-icon">
                <Sparkles size={19} />
              </span>
              <div>
                <h2 className="vf-ready-title">
                  Gotowy do optymalizacji dla <span className="tabular-nums">{selectedDate}</span>
                </h2>
                <p className="vf-ready-subtitle">
                  Silnik pobierze 15-min ceny RCE i Kompas z PSE, prognozę PV z Open-Meteo oraz kurs
                  EUR/PLN z NBP.
                </p>
              </div>
            </div>
            <span className="vf-badge vf-badge-primary">{modeLabel(mode)}</span>
          </div>

          <div className="vf-ready-grid">
            <div className="vf-ready-tile">
              <div className="vf-ready-tile-label">
                <Sun size={14} style={{ color: 'var(--accent-emerald)' }} />
                <span>Fotowoltaika (PV)</span>
              </div>
              <div className="vf-ready-tile-value tabular-nums">
                {activeProfile.pvInstallation
                  ? `${activeProfile.pvInstallation.peakPowerKwp} kWp`
                  : 'Brak instalacji'}
              </div>
              <div className="vf-ready-tile-meta tabular-nums">
                {activeProfile.pvInstallation
                  ? `Sprawność ${Math.round(activeProfile.pvInstallation.efficiency * 100)}% · ${activeProfile.pvInstallation.tiltDegrees}°`
                  : 'Symulacja bez produkcji PV'}
              </div>
            </div>

            <div className="vf-ready-tile">
              <div className="vf-ready-tile-label">
                <BatteryCharging size={14} style={{ color: 'var(--accent-amber)' }} />
                <span>Magazyn energii</span>
              </div>
              <div className="vf-ready-tile-value tabular-nums">
                {activeProfile.energyStorage
                  ? `${activeProfile.energyStorage.capacityKwh} kWh`
                  : 'Brak magazynu'}
              </div>
              <div className="vf-ready-tile-meta tabular-nums">
                {activeProfile.energyStorage
                  ? `SoC ${activeProfile.energyStorage.minSocPercent}–${activeProfile.energyStorage.maxSocPercent}%`
                  : 'Bilansowanie bezpośrednio z siecią'}
              </div>
            </div>

            <div className="vf-ready-tile">
              <div className="vf-ready-tile-label">
                <Zap size={14} style={{ color: 'var(--accent-primary)' }} />
                <span>Taryfa i baza</span>
              </div>
              <div className="vf-ready-tile-value tabular-nums">
                {activeProfile.distributionTariff.name} · VAT {Math.round(activeProfile.vatRate * 100)}%
              </div>
              <div className="vf-ready-tile-meta tabular-nums">
                Zużycie bazowe {activeProfile.baseLoadKw} kW
              </div>
            </div>

            <div className="vf-ready-tile">
              <div className="vf-ready-tile-label">
                <SlidersHorizontal size={14} style={{ color: 'var(--accent-cyan)' }} />
                <span>Wybrane urządzenia</span>
              </div>
              <div className="vf-ready-tile-value tabular-nums">
                {totalDeviceCount > 0
                  ? `${activeDeviceCount} z ${totalDeviceCount} aktywnych`
                  : 'Brak urządzeń'}
              </div>
              <div className="vf-ready-tile-meta tabular-nums">
                {activeDeviceCount === 0
                  ? 'Tylko zużycie bazowe'
                  : evEnabled && activeProfile.evCharger
                    ? `w tym EV ${activeProfile.evCharger.targetEnergyKwh} kWh`
                    : `${enabledAppliancesCount} sterowanych`}
              </div>
            </div>
          </div>
        </section>
      ) : (
        <>
          <ScheduleKpiCards summary={schedule.summary} />

          <div className="vf-meta-strip">
            <div className="vf-meta-group">
              <span className="vf-badge vf-badge-primary">{modeLabel(schedule.mode)}</span>
              <span className="tabular-nums">Data: {schedule.date}</span>
              <span className="tabular-nums">Sloty: {schedule.slots.length} × 15 min</span>
              {schedule.recommendations.length > 0 && (
                <span className="vf-badge vf-badge-cyan tabular-nums">
                  Zalecenia cen ujemnych: {schedule.recommendations.length}
                </span>
              )}
            </div>
            <span className="tabular-nums" style={{ fontFamily: 'var(--font-mono)', fontSize: 11.5 }}>
              ID: {schedule.id}
            </span>
          </div>

          <RecommendationsPanel recommendations={schedule.recommendations} />

          <div className="vf-charts-stack">
            <EnergyFlowChart slots={schedule.slots} />
            {activeProfile.energyStorage !== null && <BatterySocChart slots={schedule.slots} />}
            <ScheduleTable
              slots={schedule.slots}
              hasBattery={activeProfile.energyStorage !== null}
            />
          </div>
        </>
      )}
    </>
  );
}
