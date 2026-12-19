import { useMemo } from 'react';
import {
  Area,
  Bar,
  CartesianGrid,
  ComposedChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { BatteryCharging } from 'lucide-react';
import type { ScheduleSlotDto } from '../../api/types';

interface BatterySocChartProps {
  slots: ScheduleSlotDto[];
}

interface BatteryPoint {
  time: string;
  endTime: string;
  socPercent: number;
  chargeKwh: number;
  dischargeKwh: number;
}

interface CustomTooltipProps {
  active?: boolean;
  payload?: ReadonlyArray<{ payload: BatteryPoint }>;
}

function fmt(value: number, digits = 2): string {
  return value.toLocaleString('pl-PL', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function BatteryTooltip({ active, payload }: CustomTooltipProps) {
  const point = payload?.[0]?.payload;
  if (!active || !point) {
    return null;
  }

  return (
    <div className="vf-tooltip">
      <div className="vf-tooltip-head">
        <span className="tabular-nums">
          {point.time} – {point.endTime}
        </span>
      </div>
      <div className="vf-tooltip-row">
        <span>Stan naładowania (SoC)</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-amber)' }}>
          {fmt(point.socPercent, 1)}%
        </strong>
      </div>
      <div className="vf-tooltip-row">
        <span>Ładowanie</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-emerald)' }}>
          {fmt(point.chargeKwh, 3)} kWh
        </strong>
      </div>
      <div className="vf-tooltip-row">
        <span>Rozładowanie</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-red)' }}>
          {fmt(point.dischargeKwh, 3)} kWh
        </strong>
      </div>
    </div>
  );
}

export function BatterySocChart({ slots }: BatterySocChartProps) {
  const hasSocData = useMemo(
    () => slots.some((slot) => slot.batterySocPercent !== null),
    [slots],
  );

  const data = useMemo<BatteryPoint[]>(
    () =>
      slots.map((slot) => ({
        time: slot.startTime,
        endTime: slot.endTime,
        socPercent: slot.batterySocPercent ?? 0,
        chargeKwh: slot.batteryChargeKwh,
        dischargeKwh: slot.batteryDischargeKwh,
      })),
    [slots],
  );

  if (!hasSocData) {
    return null;
  }

  return (
    <section className="vf-card vf-chart-card" aria-label="Wykres magazynu energii">
      <div className="vf-chart-header">
        <h2 className="vf-card-title" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
          <BatteryCharging size={15} style={{ color: 'var(--accent-amber)' }} />
          Magazyn energii — SoC (%) i przepływy
        </h2>

        <div className="vf-chart-legend">
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-amber)' }} />
            SoC (%)
          </span>
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-emerald)' }} />
            Ładowanie (kWh)
          </span>
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-red)' }} />
            Rozładowanie (kWh)
          </span>
        </div>
      </div>

      <div className="vf-chart-box-sm">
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
              yAxisId="soc"
              domain={[0, 100]}
              stroke="var(--chart-axis)"
              tick={{ fill: 'var(--chart-axis)', fontSize: 11 }}
              tickLine={false}
              axisLine={false}
              unit="%"
              width={50}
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
              content={<BatteryTooltip />}
              cursor={{ fill: 'var(--bg-elevated)', fillOpacity: 0.45 }}
            />
            <Bar
              yAxisId="kwh"
              dataKey="chargeKwh"
              name="Ładowanie"
              fill="var(--accent-emerald)"
              fillOpacity={0.8}
              radius={[2, 2, 0, 0]}
            />
            <Bar
              yAxisId="kwh"
              dataKey="dischargeKwh"
              name="Rozładowanie"
              fill="var(--accent-red)"
              fillOpacity={0.75}
              radius={[2, 2, 0, 0]}
            />
            <Area
              yAxisId="soc"
              type="monotone"
              dataKey="socPercent"
              name="SoC"
              stroke="var(--accent-amber)"
              fill="var(--accent-amber)"
              fillOpacity={0.18}
              strokeWidth={2}
            />
          </ComposedChart>
        </ResponsiveContainer>
      </div>
    </section>
  );
}
