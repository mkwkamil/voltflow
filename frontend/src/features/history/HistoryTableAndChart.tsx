import { useMemo } from 'react';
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
import { FileJson, FileSpreadsheet, History, Loader2, TrendingUp } from 'lucide-react';
import type { DailyScheduleResponse, ExportFormat, OptimizationMode } from '../../api/types';

interface HistoryTableAndChartProps {
  schedules: DailyScheduleResponse[];
  onExport: (scheduleId: string, format: ExportFormat) => void;
  exportingKey: string | null;
}

interface TrendPoint {
  date: string;
  mode: OptimizationMode;
  netCostPln: number;
  netCostEur: number;
  pvKwh: number;
  gridImportKwh: number;
  selfConsumptionPct: number;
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
          {fmt(point.netCostPln)} zł ({fmt(point.netCostEur)} €)
        </strong>
      </div>
      <div className="vf-tooltip-row">
        <span>Produkcja PV</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-emerald)' }}>
          {fmt(point.pvKwh)} kWh
        </strong>
      </div>
      <div className="vf-tooltip-row">
        <span>Pobór z sieci</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-amber)' }}>
          {fmt(point.gridImportKwh)} kWh
        </strong>
      </div>
      <div className="vf-tooltip-row">
        <span>Autokonsumpcja</span>
        <strong className="tabular-nums">{fmt(point.selfConsumptionPct, 1)}%</strong>
      </div>
    </div>
  );
}

export function HistoryTableAndChart({
  schedules,
  onExport,
  exportingKey,
}: HistoryTableAndChartProps) {
  const chartData = useMemo<TrendPoint[]>(() => {
    const sorted = [...schedules].sort((a, b) => a.date.localeCompare(b.date));
    return sorted.map((s) => ({
      date: s.date,
      mode: s.mode,
      netCostPln: s.summary.netCostPln,
      netCostEur: s.summary.netCostEur,
      pvKwh: s.summary.totalPvProductionKwh,
      gridImportKwh: s.summary.totalGridImportKwh,
      selfConsumptionPct: Math.round(s.summary.selfConsumptionRatio * 1000) / 10,
    }));
  }, [schedules]);

  const tableRows = useMemo(
    () => [...schedules].sort((a, b) => b.date.localeCompare(a.date)),
    [schedules],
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
        </div>

        <div className="vf-history-chart-box">
          <ResponsiveContainer width="100%" height="100%">
            <ComposedChart data={chartData} margin={{ top: 10, right: 12, left: 0, bottom: 0 }}>
              <CartesianGrid stroke="var(--chart-grid)" strokeDasharray="3 3" vertical={false} />
              <XAxis
                dataKey="date"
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
                stroke="var(--accent-primary)"
                strokeWidth={2.5}
                dot={{ r: 3 }}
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
            {tableRows.length} dni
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
                <th>Eksport</th>
              </tr>
            </thead>
            <tbody>
              {tableRows.map((schedule) => {
                const badge = modeBadge(schedule.mode);
                const selfPct = Math.round(schedule.summary.selfConsumptionRatio * 1000) / 10;
                const csvBusy = exportingKey === `${schedule.id}:CSV`;
                const jsonBusy = exportingKey === `${schedule.id}:JSON`;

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
                          disabled={exportingKey !== null}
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
                          disabled={exportingKey !== null}
                          onClick={() => onExport(schedule.id, 'JSON')}
                        >
                          {jsonBusy ? (
                            <Loader2 size={12} className="vf-spinner" />
                          ) : (
                            <FileJson size={12} />
                          )}
                          JSON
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
