import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ReferenceLine,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { BarChart3, Scale } from 'lucide-react';
import type { ScenarioComparisonResponse } from '../../api/types';

interface ComparisonChartProps {
  comparison: ScenarioComparisonResponse;
}

interface ChartPoint {
  name: string;
  value: number;
  unit: string;
  color: string;
}

interface CustomTooltipProps {
  active?: boolean;
  payload?: ReadonlyArray<{ payload: ChartPoint }>;
}

function fmt(value: number, digits = 2): string {
  return value.toLocaleString('pl-PL', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function ComparisonTooltip({ active, payload }: CustomTooltipProps) {
  const point = payload?.[0]?.payload;
  if (!active || !point) {
    return null;
  }

  return (
    <div className="vf-tooltip">
      <div className="vf-tooltip-head">
        <span>{point.name}</span>
      </div>
      <div className="vf-tooltip-row">
        <span>Wartość</span>
        <strong className="tabular-nums" style={{ color: point.color }}>
          {point.value > 0 ? '+' : ''}
          {fmt(point.value, 2)} {point.unit}
        </strong>
      </div>
    </div>
  );
}

export function ComparisonChart({ comparison }: ComparisonChartProps) {
  const altCheaper = comparison.alternativeNetCostPln <= comparison.baselineNetCostPln;

  const costData: ChartPoint[] = [
    {
      name: comparison.baselineLabel,
      value: comparison.baselineNetCostPln,
      unit: 'PLN',
      color: 'var(--accent-amber)',
    },
    {
      name: comparison.alternativeLabel,
      value: comparison.alternativeNetCostPln,
      unit: 'PLN',
      color: altCheaper ? 'var(--accent-emerald)' : 'var(--accent-primary)',
    },
  ];

  const deltaData: ChartPoint[] = [
    {
      name: 'Oszczędność',
      value: comparison.savingsPln,
      unit: 'PLN',
      color: comparison.savingsPln >= 0 ? 'var(--accent-emerald)' : 'var(--accent-red)',
    },
    {
      name: 'Pobór z sieci',
      value: comparison.gridImportDeltaKwh,
      unit: 'kWh',
      color: 'var(--accent-cyan)',
    },
    {
      name: 'Szczyt PSE',
      value: comparison.peakHoursImportDeltaKwh,
      unit: 'kWh',
      color: 'var(--accent-primary)',
    },
    {
      name: 'Autokonsumpcja',
      value: Number((comparison.selfConsumptionDelta * 100).toFixed(2)),
      unit: 'pp',
      color: 'var(--accent-amber)',
    },
  ];

  return (
    <section className="vf-compare-charts-grid" aria-label="Wykresy porównania scenariuszy">
      <article className="vf-card vf-chart-card">
        <div className="vf-chart-header">
          <h2 className="vf-card-title" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
            <Scale size={15} style={{ color: 'var(--accent-emerald)' }} />
            Koszt netto doby (PLN)
          </h2>
          <span className="vf-badge vf-badge-primary">Baza vs Alternatywa</span>
        </div>

        <div className="vf-compare-chart-box">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={costData} margin={{ top: 10, right: 16, left: 0, bottom: 0 }}>
              <CartesianGrid stroke="var(--chart-grid)" strokeDasharray="3 3" vertical={false} />
              <XAxis
                dataKey="name"
                stroke="var(--chart-axis)"
                tick={{ fill: 'var(--chart-axis)', fontSize: 12 }}
                tickLine={false}
              />
              <YAxis
                stroke="var(--chart-axis)"
                tick={{ fill: 'var(--chart-axis)', fontSize: 11 }}
                tickLine={false}
                axisLine={false}
                unit=" zł"
                width={62}
              />
              <ReferenceLine y={0} stroke="var(--border-strong)" />
              <Tooltip
                content={<ComparisonTooltip />}
                cursor={{ fill: 'var(--bg-elevated)', fillOpacity: 0.45 }}
              />
              <Bar dataKey="value" maxBarSize={78} radius={[6, 6, 0, 0]}>
                {costData.map((entry) => (
                  <Cell key={entry.name} fill={entry.color} fillOpacity={0.88} />
                ))}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </article>

      <article className="vf-card vf-chart-card">
        <div className="vf-chart-header">
          <h2 className="vf-card-title" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
            <BarChart3 size={15} style={{ color: 'var(--accent-primary)' }} />
            Różnice metryk (Alternatywa vs Baza)
          </h2>
          <span className="vf-badge vf-badge-cyan">Delta</span>
        </div>

        <div className="vf-compare-chart-box">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={deltaData} margin={{ top: 10, right: 16, left: 0, bottom: 0 }}>
              <CartesianGrid stroke="var(--chart-grid)" strokeDasharray="3 3" vertical={false} />
              <XAxis
                dataKey="name"
                stroke="var(--chart-axis)"
                tick={{ fill: 'var(--chart-axis)', fontSize: 11.5 }}
                tickLine={false}
              />
              <YAxis
                stroke="var(--chart-axis)"
                tick={{ fill: 'var(--chart-axis)', fontSize: 11 }}
                tickLine={false}
                axisLine={false}
                width={52}
              />
              <ReferenceLine y={0} stroke="var(--border-strong)" />
              <Tooltip
                content={<ComparisonTooltip />}
                cursor={{ fill: 'var(--bg-elevated)', fillOpacity: 0.45 }}
              />
              <Bar dataKey="value" maxBarSize={64} radius={[6, 6, 0, 0]}>
                {deltaData.map((entry) => (
                  <Cell key={entry.name} fill={entry.color} fillOpacity={0.88} />
                ))}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </article>
    </section>
  );
}
