import { useState } from 'react';
import {
  CheckCircle2,
  Coins,
  Download,
  FileJson,
  FileSpreadsheet,
  Home,
  Loader2,
  Play,
  ShieldCheck,
  Sparkles,
  Sun,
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
  const [mode, setMode] = useState<OptimizationMode>('LOWEST_COST');
  const [schedule, setSchedule] = useState<DailyScheduleResponse | null>(null);
  const [loading, setLoading] = useState<boolean>(false);
  const [error, setError] = useState<unknown>(null);

  const [exportingFormat, setExportingFormat] = useState<ExportFormat | null>(null);
  const [lastExportFile, setLastExportFile] = useState<string | null>(null);

  const handleOptimize = async () => {
    if (!activeProfile) {
      return;
    }
    setLoading(true);
    setError(null);
    setLastExportFile(null);
    try {
      const result = await optimizeSchedule({
        householdProfileId: activeProfile.id,
        date: selectedDate,
        mode,
      });
      setSchedule(result);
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
      setLastExportFile(filename);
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
      </section>

      {error !== null && (
        <ErrorBanner
          error={error}
          onRetry={activeProfile ? () => void handleOptimize() : undefined}
          onDismiss={() => setError(null)}
        />
      )}

      {lastExportFile && (
        <div className="vf-meta-strip">
          <span className="vf-meta-group" style={{ color: 'var(--accent-emerald)' }}>
            <CheckCircle2 size={15} />
            <span>
              Wyeksportowano plik <strong>{lastExportFile}</strong>
            </span>
          </span>
          <Download size={14} />
        </div>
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
        <section className="vf-card vf-empty-card">
          <span className="vf-empty-icon">
            <Sparkles size={20} />
          </span>
          <div>
            <h2 style={{ margin: 0, fontSize: 16, fontWeight: 600 }}>
              Gotowy do optymalizacji dla {selectedDate}
            </h2>
            <p style={{ margin: '6px 0 0', color: 'var(--text-secondary)', maxWidth: 580 }}>
              Wybierz tryb optymalizacji powyżej i kliknij <strong>Optymalizuj 24h</strong>. Backend
              pobierze 15-minutowe ceny RCE z PSE, prognozę PV z Open-Meteo oraz kurs EUR/PLN z NBP, a
              następnie zapisze zoptymalizowany harmonogram w bazie PostgreSQL.
            </p>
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
