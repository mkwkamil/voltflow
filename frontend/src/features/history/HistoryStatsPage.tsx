import { useEffect, useState } from 'react';
import { History, Home, Loader2, RefreshCw, Trash2 } from 'lucide-react';
import {
  ApiError,
  deleteSchedule,
  deleteSchedulesByProfile,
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
import { useToast } from '../../components/toastContext';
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
  const { showToast } = useToast();
  const [fromDate, setFromDate] = useState<string>(() => formatIsoOffset(-30));
  const [toDate, setToDate] = useState<string>(() => formatIsoOffset(0));
  const [reloadToken, setReloadToken] = useState(0);

  const [exportingKey, setExportingKey] = useState<string | null>(null);
  const [exportError, setExportError] = useState<unknown>(null);

  const [confirmClear, setConfirmClear] = useState(false);
  const [clearing, setClearing] = useState(false);
  const [deletingScheduleId, setDeletingScheduleId] = useState<string | null>(null);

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
    setConfirmClear(false);
    setReloadToken((prev) => prev + 1);
  };

  const handleDeleteSchedule = async (scheduleId: string) => {
    setDeletingScheduleId(scheduleId);
    setConfirmClear(false);
    setExportError(null);
    try {
      await deleteSchedule(scheduleId);
      showToast('Usunięto harmonogram z historii.');
      setReloadToken((prev) => prev + 1);
    } catch (err) {
      setExportError(err);
    } finally {
      setDeletingScheduleId(null);
    }
  };

  const handleClearSchedules = async () => {
    if (!activeProfile) {
      return;
    }
    setClearing(true);
    setExportError(null);
    try {
      await deleteSchedulesByProfile(activeProfile.id);
      setConfirmClear(false);
      showToast(`Wyczyszczono historię harmonogramów dla profilu „${activeProfile.name}”.`);
      setReloadToken((prev) => prev + 1);
    } catch (err) {
      setExportError(err);
    } finally {
      setClearing(false);
    }
  };

  const handleExport = async (scheduleId: string, format: ExportFormat) => {
    const key = `${scheduleId}:${format}`;
    setExportingKey(key);
    setExportError(null);
    try {
      const filename = await downloadScheduleExport(scheduleId, format);
      showToast(`Wyeksportowano plik ${filename}`);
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

        <div style={{ display: 'inline-flex', flexWrap: 'wrap', alignItems: 'center', gap: 8 }}>
          {activeProfile && schedules.length > 0 && (
            confirmClear ? (
              <>
                <button
                  type="button"
                  className="vf-btn"
                  disabled={clearing}
                  style={{
                    borderColor: 'var(--accent-red-border)',
                    backgroundColor: 'var(--accent-red-soft)',
                    color: 'var(--accent-red)',
                  }}
                  onClick={() => void handleClearSchedules()}
                >
                  {clearing ? (
                    <Loader2 size={15} className="vf-spinner" style={{ color: 'var(--accent-red)' }} />
                  ) : (
                    <Trash2 size={15} />
                  )}
                  Potwierdź usunięcie
                </button>
                <button
                  type="button"
                  className="vf-btn"
                  disabled={clearing}
                  onClick={() => setConfirmClear(false)}
                >
                  Anuluj
                </button>
              </>
            ) : (
              <button
                type="button"
                className="vf-btn"
                disabled={loading}
                onClick={() => setConfirmClear(true)}
              >
                <Trash2 size={15} />
                Wyczyść harmonogramy
              </button>
            )
          )}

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
      </div>

      {/* Date Range Toolbar */}
      <section className="vf-card vf-history-toolbar" aria-label="Zakres dat historii">
        <div className="vf-date-range-group">
          <div className="vf-date-range-label">
            <span>Od:</span>
            <DatePicker value={fromDate} onChange={setFromDate} align="left" />
          </div>
          <div className="vf-date-range-label">
            <span>Do:</span>
            <DatePicker value={toDate} onChange={setToDate} align="left" />
          </div>
        </div>

        <div className="vf-preset-row">
          <button
            type="button"
            className="vf-preset-chip"
            data-active={fromDate === formatIsoOffset(-7) && toDate === formatIsoOffset(0)}
            onClick={() => applyRangePreset(7)}
          >
            Ostatnie 7 dni
          </button>
          <button
            type="button"
            className="vf-preset-chip"
            data-active={fromDate === formatIsoOffset(-30) && toDate === formatIsoOffset(0)}
            onClick={() => applyRangePreset(30)}
          >
            Ostatnie 30 dni
          </button>
          <button
            type="button"
            className="vf-preset-chip"
            data-active={fromDate === formatIsoOffset(-90) && toDate === formatIsoOffset(0)}
            onClick={() => applyRangePreset(90)}
          >
            Ostatnie 90 dni
          </button>
        </div>
      </section>

      {error !== null && <ErrorBanner error={error} onRetry={handleRefresh} />}
      {exportError !== null && (
        <ErrorBanner error={exportError} onDismiss={() => setExportError(null)} />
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
            onDelete={(id) => void handleDeleteSchedule(id)}
            deletingId={deletingScheduleId}
          />
        </>
      )}
    </>
  );
}
