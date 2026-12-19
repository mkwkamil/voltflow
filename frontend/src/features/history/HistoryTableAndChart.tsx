import { useMemo, useState } from 'react';
import {
  Bar,
  CartesianGrid,
  ComposedChart,
  Line,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { FileJson, FileSpreadsheet, History, Loader2, Trash2, TrendingUp } from 'lucide-react';
import type { DailyScheduleResponse, ExportFormat, OptimizationMode } from '../../api/types';

interface HistoryTableAndChartProps {
  schedules: DailyScheduleResponse[];
  onExport: (scheduleId: string, format: ExportFormat) => void;
  exportingKey: string | null;
  onDelete: (scheduleId: string) => void;
  deletingId: string | null;
}

interface TrendPoint {
  date: string;
  shortDate: string;
  hasData: boolean;
  sameDayCount: number;
  mode: OptimizationMode | null;
  netCostPln: number | null;
  netCostEur: number | null;
  pvKwh: number | null;
  gridImportKwh: number | null;
  selfConsumptionPct: number | null;
}

type ModeFilter = 'ALL' | OptimizationMode;

const MODE_FILTER_OPTIONS: Array<{ value: ModeFilter; label: string }> = [
  { value: 'ALL', label: 'Wszystkie' },
  { value: 'LOWEST_COST', label: 'Najniższy koszt' },
  { value: 'MAX_SELF_CONSUMPTION', label: 'Autokonsumpcja' },
  { value: 'GRID_RELIEF', label: 'Odciążenie sieci' },
];

function toShortDate(iso: string): string {
  const [, month, day] = iso.split('-');
  return month && day ? `${day}.${month}` : iso;
}

function parseUtcDate(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d));
}

function toIsoUtc(date: Date): string {
  const y = date.getUTCFullYear();
  const m = String(date.getUTCMonth() + 1).padStart(2, '0');
  const d = String(date.getUTCDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

interface CustomTooltipProps {
  active?: boolean;
  payload?: ReadonlyArray<{ payload: TrendPoint }>;
}

function fmt(value: number, digits = 2): string {
  return value.toLocaleString('pl-PL', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function modeBadge(mode: OptimizationMode): { label: string; className: string } {
  switch (mode) {
    case 'LOWEST_COST':
      return { label: 'Najniższy koszt', className: 'vf-badge-primary' };
    case 'MAX_SELF_CONSUMPTION':
      return { label: 'Autokonsumpcja', className: 'vf-badge-emerald' };
    case 'GRID_RELIEF':
      return { label: 'Odciążenie sieci', className: 'vf-badge-amber' };
  }
}

function TrendTooltip({ active, payload }: CustomTooltipProps) {
  const point = payload?.[0]?.payload;
  if (!active || !point) {
    return null;
  }

  if (!point.hasData || point.mode === null || point.netCostPln === null) {
    return (
      <div className="vf-tooltip">
        <div className="vf-tooltip-head" style={{ marginBottom: 4 }}>
          <span className="tabular-nums">{point.date}</span>
        </div>
        <div style={{ color: 'var(--text-muted)', fontSize: 12 }}>
          Brak zapisanego harmonogramu
        </div>
      </div>
    );
  }

  const badge = modeBadge(point.mode);

  return (
    <div className="vf-tooltip">
      <div className="vf-tooltip-head">
        <span className="tabular-nums">{point.date}</span>
        <span className={`vf-badge ${badge.className}`} style={{ padding: '1px 7px', fontSize: 10.5 }}>
          {badge.label}
        </span>
      </div>
      <div className="vf-tooltip-row">
        <span>Koszt netto</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-primary)' }}>
          {fmt(point.netCostPln)} zł ({fmt(point.netCostEur ?? 0)} €)
        </strong>
      </div>
      <div className="vf-tooltip-row">
        <span>Produkcja PV</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-emerald)' }}>
          {fmt(point.pvKwh ?? 0)} kWh
        </strong>
      </div>
      <div className="vf-tooltip-row">
        <span>Pobór z sieci</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-amber)' }}>
          {fmt(point.gridImportKwh ?? 0)} kWh
        </strong>
      </div>
      <div className="vf-tooltip-row">
        <span>Autokonsumpcja</span>
        <strong className="tabular-nums">{fmt(point.selfConsumptionPct ?? 0, 1)}%</strong>
      </div>
      {point.sameDayCount > 1 && (
        <div
          style={{
            marginTop: 6,
            paddingTop: 6,
            borderTop: '1px solid var(--border-subtle)',
            fontSize: 11,
            color: 'var(--text-muted)',
          }}
        >
          Wyświetlono najnowszy z {point.sameDayCount} zapisów dla tej daty
        </div>
      )}
    </div>
  );
}

function formatScheduleCount(count: number): string {
  if (count === 1) return '1 harmonogram';
  if (count >= 2 && count <= 4) return `${count} harmonogramy`;
  return `${count} harmonogramów`;
}

export function HistoryTableAndChart({
  schedules,
  onExport,
  exportingKey,
  onDelete,
  deletingId,
}: HistoryTableAndChartProps) {
  const [modeFilter, setModeFilter] = useState<ModeFilter>('ALL');

  const filteredSchedules = useMemo(
    () =>
      modeFilter === 'ALL'
        ? schedules
        : schedules.filter((s) => s.mode === modeFilter),
    [schedules, modeFilter],
  );

  const chartData = useMemo<TrendPoint[]>(() => {
    if (filteredSchedules.length === 0) {
      return [];
    }
    const sorted = [...filteredSchedules].sort((a, b) => a.date.localeCompare(b.date));
    const byDate = new Map<string, DailyScheduleResponse>();
    const countsByDate = new Map<string, number>();
    for (const s of sorted) {
      byDate.set(s.date, s);
      countsByDate.set(s.date, (countsByDate.get(s.date) ?? 0) + 1);
    }

    const toPoint = (date: string, s?: DailyScheduleResponse): TrendPoint => {
      if (!s) {
        return {
          date,
          shortDate: toShortDate(date),
          hasData: false,
          sameDayCount: 0,
          mode: null,
          netCostPln: null,
          netCostEur: null,
          pvKwh: null,
          gridImportKwh: null,
          selfConsumptionPct: null,
        };
      }
      return {
        date,
        shortDate: toShortDate(date),
        hasData: true,
        sameDayCount: countsByDate.get(date) ?? 1,
        mode: s.mode,
        netCostPln: s.summary.netCostPln,
        netCostEur: s.summary.netCostEur,
        pvKwh: s.summary.totalPvProductionKwh,
        gridImportKwh: s.summary.totalGridImportKwh,
        selfConsumptionPct: Math.round(s.summary.selfConsumptionRatio * 1000) / 10,
      };
    };

    const firstDate = parseUtcDate(sorted[0].date);
    const lastDate = parseUtcDate(sorted[sorted.length - 1].date);
    const spanDays = Math.round((lastDate.getTime() - firstDate.getTime()) / 86_400_000);

    if (spanDays > 120) {
      return Array.from(byDate.entries()).map(([date, s]) => toPoint(date, s));
    }

    const points: TrendPoint[] = [];
    const cursor = new Date(firstDate);
    while (cursor <= lastDate) {
      const iso = toIsoUtc(cursor);
      points.push(toPoint(iso, byDate.get(iso)));
      cursor.setUTCDate(cursor.getUTCDate() + 1);
    }
    return points;
  }, [filteredSchedules]);

  const tableRows = useMemo(
    () => [...filteredSchedules].sort((a, b) => b.date.localeCompare(a.date)),
    [filteredSchedules],
  );

  return (
    <div className="vf-charts-stack">
      {/* Trend Chart */}
      <section className="vf-card vf-chart-card" aria-label="Trend kosztów i produkcji PV">
        <div className="vf-chart-header">
          <h2 className="vf-card-title" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
            <TrendingUp size={15} style={{ color: 'var(--accent-primary)' }} />
            Trend dzienny: koszt netto, produkcja PV i pobór z sieci
          </h2>

          <div className="vf-filter-group" role="tablist" aria-label="Filtruj po trybie">
            {MODE_FILTER_OPTIONS.map((opt) => (
              <button
                key={opt.value}
                type="button"
                role="tab"
                aria-selected={modeFilter === opt.value}
                className="vf-filter-btn"
                data-active={modeFilter === opt.value}
                onClick={() => setModeFilter(opt.value)}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>

        <div className="vf-chart-legend">
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-primary)' }} />
            Koszt (PLN)
          </span>
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-emerald)' }} />
            Produkcja PV (kWh)
          </span>
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-amber)' }} />
            Pobór z sieci (kWh)
          </span>
        </div>

        <div className="vf-history-chart-box">
          <ResponsiveContainer width="100%" height="100%">
            <ComposedChart data={chartData} margin={{ top: 10, right: 12, left: 0, bottom: 0 }}>
              <CartesianGrid stroke="var(--chart-grid)" strokeDasharray="3 3" vertical={false} />
              <XAxis
                dataKey="shortDate"
                minTickGap={16}
                stroke="var(--chart-axis)"
                tick={{ fill: 'var(--chart-axis)', fontSize: 11 }}
                tickLine={false}
              />
              <YAxis
                yAxisId="pln"
                stroke="var(--chart-axis)"
                tick={{ fill: 'var(--chart-axis)', fontSize: 11 }}
                tickLine={false}
                axisLine={false}
                unit=" zł"
                width={62}
              />
              <YAxis
                yAxisId="kwh"
                orientation="right"
                stroke="var(--chart-axis)"
                tick={{ fill: 'var(--chart-axis)', fontSize: 11 }}
                tickLine={false}
                axisLine={false}
                unit=" kWh"
                width={64}
              />
              <Tooltip
                content={<TrendTooltip />}
                cursor={{ fill: 'var(--bg-elevated)', fillOpacity: 0.45 }}
              />
              <Bar
                yAxisId="kwh"
                dataKey="pvKwh"
                name="Produkcja PV"
                fill="var(--accent-emerald)"
                fillOpacity={0.65}
                maxBarSize={36}
                radius={[4, 4, 0, 0]}
              />
              <Bar
                yAxisId="kwh"
                dataKey="gridImportKwh"
                name="Pobór z sieci"
                fill="var(--accent-amber)"
                fillOpacity={0.55}
                maxBarSize={36}
                radius={[4, 4, 0, 0]}
              />
              <Line
                yAxisId="pln"
                type="monotone"
                dataKey="netCostPln"
                name="Koszt netto"
                connectNulls={false}
                stroke="var(--accent-primary)"
                strokeWidth={2.5}
                dot={{ r: 3.5 }}
                activeDot={{ r: 5 }}
              />
            </ComposedChart>
          </ResponsiveContainer>
        </div>
      </section>

      {/* Saved Days Table */}
      <section className="vf-card vf-chart-card" aria-label="Tabela zapisanych harmonogramów">
        <div className="vf-chart-header">
          <h2 className="vf-card-title" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
            <History size={15} style={{ color: 'var(--accent-primary)' }} />
            Zapisane harmonogramy
          </h2>
          <span className="vf-badge vf-badge-primary tabular-nums">
            {formatScheduleCount(tableRows.length)}
          </span>
        </div>

        <div className="vf-table-wrap">
          <table className="vf-table">
            <thead>
              <tr>
                <th>Data</th>
                <th>Tryb</th>
                <th>Koszt netto</th>
                <th>PV (kWh)</th>
                <th>Autokonsumpcja</th>
                <th>Pobór z sieci</th>
                <th>Akcje</th>
              </tr>
            </thead>
            <tbody>
              {tableRows.map((schedule) => {
                const badge = modeBadge(schedule.mode);
                const selfPct = Math.round(schedule.summary.selfConsumptionRatio * 1000) / 10;
                const csvBusy = exportingKey === `${schedule.id}:CSV`;
                const jsonBusy = exportingKey === `${schedule.id}:JSON`;
                const isDeletingThis = deletingId === schedule.id;
                const rowBusy = exportingKey !== null || deletingId !== null;

                return (
                  <tr key={schedule.id}>
                    <td className="tabular-nums" style={{ fontWeight: 600, whiteSpace: 'nowrap' }}>
                      {schedule.date}
                    </td>
                    <td>
                      <span className={`vf-badge ${badge.className}`}>{badge.label}</span>
                    </td>
                    <td className="tabular-nums" style={{ whiteSpace: 'nowrap' }}>
                      <strong>{fmt(schedule.summary.netCostPln)} zł</strong>
                      <span style={{ color: 'var(--text-secondary)', marginLeft: 6, fontSize: 12 }}>
                        ({fmt(schedule.summary.netCostEur)} €)
                      </span>
                    </td>
                    <td className="tabular-nums" style={{ color: 'var(--accent-emerald)' }}>
                      {fmt(schedule.summary.totalPvProductionKwh)}
                    </td>
                    <td className="tabular-nums">{fmt(selfPct, 1)}%</td>
                    <td className="tabular-nums">{fmt(schedule.summary.totalGridImportKwh)} kWh</td>
                    <td>
                      <div className="vf-export-cell">
                        <button
                          type="button"
                          className="vf-btn vf-btn-xs"
                          disabled={rowBusy}
                          onClick={() => onExport(schedule.id, 'CSV')}
                        >
                          {csvBusy ? (
                            <Loader2 size={12} className="vf-spinner" />
                          ) : (
                            <FileSpreadsheet size={12} />
                          )}
                          CSV
                        </button>
                        <button
                          type="button"
                          className="vf-btn vf-btn-xs"
                          disabled={rowBusy}
                          onClick={() => onExport(schedule.id, 'JSON')}
                        >
                          {jsonBusy ? (
                            <Loader2 size={12} className="vf-spinner" />
                          ) : (
                            <FileJson size={12} />
                          )}
                          JSON
                        </button>
                        <button
                          type="button"
                          className="vf-history-delete-btn"
                          disabled={rowBusy}
                          aria-label={`Usuń harmonogram z ${schedule.date}`}
                          title="Usuń harmonogram"
                          onClick={() => onDelete(schedule.id)}
                        >
                          {isDeletingThis ? (
                            <Loader2 size={14} className="vf-spinner" />
                          ) : (
                            <Trash2 size={14} />
                          )}
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
