import { useMemo } from 'react';
import {
  Area,
  Bar,
  CartesianGrid,
  ComposedChart,
  Line,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Activity } from 'lucide-react';
import type { GridLoadStatus, ScheduleSlotDto } from '../../api/types';

interface EnergyFlowChartProps {
  slots: ScheduleSlotDto[];
}

interface EnergyPoint {
  time: string;
  endTime: string;
  pvKwh: number;
  consumptionKwh: number;
  baseLoadKwh: number;
  appliancesLoadKwh: number;
  evChargeKwh: number;
  gridImportKwh: number;
  gridExportKwh: number;
  netCostPln: number;
  netCostEur: number;
  gridLoadStatus: GridLoadStatus;
  activeAppliances: string[];
}

interface CustomTooltipProps {
  active?: boolean;
  payload?: ReadonlyArray<{ payload: EnergyPoint }>;
}

function fmt(value: number, digits = 3): string {
  return value.toLocaleString('pl-PL', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function statusMeta(status: GridLoadStatus): { label: string; className: string } {
  switch (status) {
    case 'RECOMMENDED_USE':
      return { label: 'Zalecane użycie', className: 'vf-badge-emerald' };
    case 'SAVING_RECOMMENDED':
      return { label: 'Oszczędzaj', className: 'vf-badge-amber' };
    case 'SAVING_REQUIRED':
      return { label: 'Szczyt PSE', className: 'vf-badge-red' };
    default:
      return { label: 'Normalny', className: 'vf-badge-primary' };
  }
}

function EnergyTooltip({ active, payload }: CustomTooltipProps) {
  const point = payload?.[0]?.payload;
  if (!active || !point) {
    return null;
  }
  const badge = statusMeta(point.gridLoadStatus);

  return (
    <div className="vf-tooltip">
      <div className="vf-tooltip-head">
        <span className="tabular-nums">
          {point.time} – {point.endTime}
        </span>
        <span className={`vf-badge ${badge.className}`} style={{ padding: '1px 7px', fontSize: 10.5 }}>
          {badge.label}
        </span>
      </div>

      <div className="vf-tooltip-row">
        <span>Produkcja PV</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-emerald)' }}>
          {fmt(point.pvKwh)} kWh
        </strong>
      </div>
      <div className="vf-tooltip-row">
        <span>Zużycie łączne</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-amber)' }}>
          {fmt(point.consumptionKwh)} kWh
        </strong>
      </div>
      <div className="vf-tooltip-row" style={{ fontSize: 11.5 }}>
        <span style={{ paddingLeft: 8 }}>Baza / Urządzenia / EV</span>
        <span className="tabular-nums">
          {fmt(point.baseLoadKwh, 2)} / {fmt(point.appliancesLoadKwh, 2)} / {fmt(point.evChargeKwh, 2)}
        </span>
      </div>

      <div className="vf-tooltip-divider" />

      <div className="vf-tooltip-row">
        <span>Pobór z sieci</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-primary)' }}>
          {fmt(point.gridImportKwh)} kWh
        </strong>
      </div>
      <div className="vf-tooltip-row">
        <span>Eksport do sieci</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-cyan)' }}>
          {fmt(point.gridExportKwh)} kWh
        </strong>
      </div>

      <div className="vf-tooltip-divider" />

      <div className="vf-tooltip-row">
        <span>Koszt kwadransa</span>
        <strong
          className="tabular-nums"
          style={{ color: point.netCostPln <= 0 ? 'var(--accent-emerald)' : 'var(--text-primary)' }}
        >
          {fmt(point.netCostPln, 2)} zł ({fmt(point.netCostEur, 2)} €)
        </strong>
      </div>

      {point.activeAppliances.length > 0 && (
        <div className="vf-tooltip-appliances">
          {point.activeAppliances.map((name) => (
            <span
              key={name}
              className="vf-badge vf-badge-primary"
              style={{ padding: '1px 7px', fontSize: 10.5 }}
            >
              {name}
            </span>
          ))}
        </div>
      )}
    </div>
  );
}

export function EnergyFlowChart({ slots }: EnergyFlowChartProps) {
  const data = useMemo<EnergyPoint[]>(
    () =>
      slots.map((slot) => ({
        time: slot.startTime,
        endTime: slot.endTime,
        pvKwh: slot.pvProductionKwh,
        consumptionKwh: Number(
          (slot.baseLoadKwh + slot.appliancesLoadKwh + slot.evChargeKwh).toFixed(4),
        ),
        baseLoadKwh: slot.baseLoadKwh,
        appliancesLoadKwh: slot.appliancesLoadKwh,
        evChargeKwh: slot.evChargeKwh,
        gridImportKwh: slot.gridImportKwh,
        gridExportKwh: slot.gridExportKwh,
        netCostPln: slot.netCostPln,
        netCostEur: slot.netCostEur,
        gridLoadStatus: slot.gridLoadStatus,
        activeAppliances: slot.activeAppliances,
      })),
    [slots],
  );

  return (
    <section className="vf-card vf-chart-card" aria-label="Wykres przepływów energii">
      <div className="vf-chart-header">
        <h2 className="vf-card-title" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
          <Activity size={15} style={{ color: 'var(--accent-primary)' }} />
          Przepływy energii (96 slotów × 15 min)
        </h2>

        <div className="vf-chart-legend">
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-emerald)' }} />
            PV (kWh)
          </span>
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-amber)' }} />
            Zużycie domu
          </span>
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-primary)' }} />
            Pobór z sieci
          </span>
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-cyan)' }} />
            Eksport
          </span>
        </div>
      </div>

      <div className="vf-chart-box">
        <ResponsiveContainer width="100%" height="100%">
          <ComposedChart data={data} margin={{ top: 8, right: 12, left: 0, bottom: 0 }}>
            <CartesianGrid stroke="var(--chart-grid)" strokeDasharray="3 3" vertical={false} />
            <XAxis
              dataKey="time"
              interval={7}
              stroke="var(--chart-axis)"
              tick={{ fill: 'var(--chart-axis)', fontSize: 11 }}
              tickLine={false}
            />
            <YAxis
              stroke="var(--chart-axis)"
              tick={{ fill: 'var(--chart-axis)', fontSize: 11 }}
              tickLine={false}
              axisLine={false}
              unit=" kWh"
              width={64}
            />
            <Tooltip
              content={<EnergyTooltip />}
              cursor={{ fill: 'var(--bg-elevated)', fillOpacity: 0.45 }}
            />
            <Bar
              dataKey="gridImportKwh"
              name="Pobór z sieci"
              fill="var(--accent-primary)"
              fillOpacity={0.75}
              radius={[2, 2, 0, 0]}
            />
            <Bar
              dataKey="gridExportKwh"
              name="Eksport"
              fill="var(--accent-cyan)"
              fillOpacity={0.75}
              radius={[2, 2, 0, 0]}
            />
            <Area
              type="monotone"
              dataKey="pvKwh"
              name="Produkcja PV"
              stroke="var(--accent-emerald)"
              fill="var(--accent-emerald)"
              fillOpacity={0.18}
              strokeWidth={2}
            />
            <Line
              type="monotone"
              dataKey="consumptionKwh"
              name="Zużycie domu"
              stroke="var(--accent-amber)"
              strokeWidth={2}
              dot={false}
              activeDot={{ r: 4 }}
            />
          </ComposedChart>
        </ResponsiveContainer>
      </div>
    </section>
  );
}
