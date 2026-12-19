import { useEffect, useState } from 'react';
import { CheckCircle2, Download, History, Home, RefreshCw } from 'lucide-react';
import {
  ApiError,
  downloadScheduleExport,
  getHistoricalStatistics,
  listSchedules,
} from '../../api/client';
import type {
  DailyScheduleResponse,
  ExportFormat,
  HistoricalStatisticsResponse,
  ProfileResponse,
} from '../../api/types';
import { DatePicker } from '../../components/DatePicker';
import { ErrorBanner } from '../../components/ErrorBanner';
import { LoadingState } from '../../components/LoadingState';
import { HistoryTableAndChart } from './HistoryTableAndChart';
import { StatisticsSummaryCards } from './StatisticsSummaryCards';
import './history.css';

interface HistoryStatsPageProps {
  activeProfile: ProfileResponse | null;
  onNavigateToDashboard: () => void;
  onNavigateToProfiles: () => void;
}

interface FetchState {
  key: string;
  schedules: DailyScheduleResponse[];
  stats: HistoricalStatisticsResponse | null;
  error: unknown;
}

function formatIsoOffset(daysOffset: number): string {
  const date = new Date();
  date.setDate(date.getDate() + daysOffset);
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function HistoryStatsPage({
  activeProfile,
  onNavigateToDashboard,
  onNavigateToProfiles,
}: HistoryStatsPageProps) {
  const [fromDate, setFromDate] = useState<string>(() => formatIsoOffset(-30));
  const [toDate, setToDate] = useState<string>(() => formatIsoOffset(0));
  const [reloadToken, setReloadToken] = useState(0);

  const [exportingKey, setExportingKey] = useState<string | null>(null);
  const [exportError, setExportError] = useState<unknown>(null);
  const [lastExportFile, setLastExportFile] = useState<string | null>(null);

  const requestKey = activeProfile
    ? `${activeProfile.id}:${fromDate}:${toDate}:${reloadToken}`
    : 'none';

  const [state, setState] = useState<FetchState>({
    key: 'none',
    schedules: [],
    stats: null,
    error: null,
  });

  useEffect(() => {
    if (!activeProfile) {
      return;
    }

    let cancelled = false;
    Promise.allSettled([
      listSchedules(activeProfile.id, fromDate, toDate),
      getHistoricalStatistics(activeProfile.id, fromDate, toDate),
    ]).then(([schedulesRes, statsRes]) => {
      if (cancelled) {
        return;
      }

      if (schedulesRes.status === 'rejected') {
        setState({ key: requestKey, schedules: [], stats: null, error: schedulesRes.reason });
        return;
      }

      const loadedSchedules = schedulesRes.value;
      if (statsRes.status === 'fulfilled') {
        setState({
          key: requestKey,
          schedules: loadedSchedules,
          stats: statsRes.value,
          error: null,
        });
        return;
      }

      // 422 from statistics endpoint when no schedules exist in range is a normal empty state
      const isEmptyStatsError =
        statsRes.reason instanceof ApiError &&
        statsRes.reason.status === 422 &&
        loadedSchedules.length === 0;

      setState({
        key: requestKey,
        schedules: loadedSchedules,
        stats: null,
        error: isEmptyStatsError ? null : statsRes.reason,
      });
    });

    return () => {
      cancelled = true;
    };
  }, [activeProfile, fromDate, toDate, requestKey]);

  const loading = activeProfile !== null && state.key !== requestKey;
  const schedules = loading ? [] : state.schedules;
  const stats = loading ? null : state.stats;
  const error = loading ? null : state.error;

  const applyRangePreset = (days: number) => {
    setFromDate(formatIsoOffset(-days));
    setToDate(formatIsoOffset(0));
  };

  const handleRefresh = () => {
    setReloadToken((prev) => prev + 1);
  };

  const handleExport = async (scheduleId: string, format: ExportFormat) => {
    const key = `${scheduleId}:${format}`;
    setExportingKey(key);
    setExportError(null);
    setLastExportFile(null);
    try {
      const filename = await downloadScheduleExport(scheduleId, format);
      setLastExportFile(filename);
    } catch (err) {
      setExportError(err);
    } finally {
      setExportingKey(null);
    }
  };

  return (
    <>
      <div className="vf-page-header">
        <div>
          <h1 className="vf-page-title">Historia i statystyki</h1>
          <p className="vf-page-subtitle">
            {activeProfile
              ? `${activeProfile.name} · Zapisane harmonogramy z PostgreSQL oraz metryki: średnia, mediana, min i max.`
              : 'Wybierz lub utwórz profil domu, aby przeglądać historię i statystyki.'}
          </p>
        </div>

        <button
          type="button"
          className="vf-btn"
          disabled={!activeProfile || loading}
          onClick={handleRefresh}
        >
          <RefreshCw size={15} className={loading ? 'vf-spinner' : undefined} />
          Odśwież
        </button>
      </div>

      {/* Date Range Toolbar */}
      <section className="vf-card vf-history-toolbar" aria-label="Zakres dat historii">
        <div className="vf-date-range-group">
          <div className="vf-date-range-label">
            <span>Od:</span>
            <DatePicker value={fromDate} onChange={setFromDate} />
          </div>
          <div className="vf-date-range-label">
            <span>Do:</span>
            <DatePicker value={toDate} onChange={setToDate} />
          </div>
        </div>

        <div className="vf-preset-row">
          <button type="button" className="vf-preset-chip" onClick={() => applyRangePreset(7)}>
            Ostatnie 7 dni
          </button>
          <button type="button" className="vf-preset-chip" onClick={() => applyRangePreset(30)}>
            Ostatnie 30 dni
          </button>
          <button type="button" className="vf-preset-chip" onClick={() => applyRangePreset(90)}>
            Ostatnie 90 dni
          </button>
        </div>
      </section>

      {error !== null && <ErrorBanner error={error} onRetry={handleRefresh} />}
      {exportError !== null && (
        <ErrorBanner error={exportError} onDismiss={() => setExportError(null)} />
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
            <p style={{ margin: '6px 0 0', color: 'var(--text-secondary)' }}>
              Utwórz lub wybierz profil domu, aby wyświetlić zapisane dni i statystyki historyczne.
            </p>
          </div>
          <button type="button" className="vf-btn vf-btn-primary" onClick={onNavigateToProfiles}>
            Przejdź do konfiguratora profilu
          </button>
        </section>
      ) : loading ? (
        <LoadingState message="Pobieranie historii harmonogramów i liczenie statystyk..." />
      ) : schedules.length === 0 ? (
        <section className="vf-card vf-empty-card">
          <span className="vf-empty-icon">
            <History size={20} />
          </span>
          <div>
            <h2 style={{ margin: 0, fontSize: 16, fontWeight: 600 }}>
              Brak zapisanych harmonogramów w tym zakresie
            </h2>
            <p style={{ margin: '6px 0 0', color: 'var(--text-secondary)', maxWidth: 560 }}>
              Dla okresu <strong className="tabular-nums">{fromDate} – {toDate}</strong> nie znaleziono
              żadnego zapisanego dnia. Wygeneruj pierwszy harmonogram na Dashboardzie, aby zobaczyć
              trendy i statystyki.
            </p>
          </div>
          <button type="button" className="vf-btn vf-btn-primary" onClick={onNavigateToDashboard}>
            Przejdź do Dashboardu
          </button>
        </section>
      ) : (
        <>
          {stats && <StatisticsSummaryCards stats={stats} />}
          <HistoryTableAndChart
            schedules={schedules}
            onExport={(id, format) => void handleExport(id, format)}
            exportingKey={exportingKey}
          />
        </>
      )}
    </>
  );
}
