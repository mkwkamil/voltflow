import { useMemo } from 'react';
import {
  Area,
  CartesianGrid,
  ComposedChart,
  Line,
  ReferenceArea,
  ReferenceLine,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { TrendingUp } from 'lucide-react';
import type { GridLoadStatus, PriceSlotDto } from '../../api/types';

interface MarketPriceChartProps {
  slots: PriceSlotDto[];
  eurToPlnRate: number;
}

interface StatusBand {
  key: string;
  x1: string;
  x2: string;
  status: Exclude<GridLoadStatus, 'NORMAL'>;
}

interface CustomTooltipProps {
  active?: boolean;
  payload?: ReadonlyArray<{ payload: PriceSlotDto }>;
}

function fmt(value: number, digits = 4): string {
  return value.toLocaleString('pl-PL', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function statusMeta(status: GridLoadStatus): {
  label: string;
  badgeClass: string;
  areaColor: string;
} {
  switch (status) {
    case 'RECOMMENDED_USE':
      return {
        label: 'Zalecane użycie',
        badgeClass: 'vf-badge-emerald',
        areaColor: 'var(--accent-emerald)',
      };
    case 'SAVING_RECOMMENDED':
      return {
        label: 'Oszczędzaj',
        badgeClass: 'vf-badge-amber',
        areaColor: 'var(--accent-amber)',
      };
    case 'SAVING_REQUIRED':
      return {
        label: 'Szczyt PSE',
        badgeClass: 'vf-badge-red',
        areaColor: 'var(--accent-red)',
      };
    default:
      return {
        label: 'Normalny',
        badgeClass: 'vf-badge-primary',
        areaColor: 'transparent',
      };
  }
}

function buildStatusBands(slots: PriceSlotDto[]): StatusBand[] {
  const bands: StatusBand[] = [];
  let current: StatusBand | null = null;

  for (const slot of slots) {
    if (slot.gridLoadStatus === 'NORMAL') {
      if (current) {
        bands.push(current);
        current = null;
      }
      continue;
    }

    if (current && current.status === slot.gridLoadStatus) {
      current.x2 = slot.startTime;
    } else {
      if (current) {
        bands.push(current);
      }
      current = {
        key: `${slot.gridLoadStatus}-${slot.slotIndex}`,
        x1: slot.startTime,
        x2: slot.startTime,
        status: slot.gridLoadStatus,
      };
    }
  }

  if (current) {
    bands.push(current);
  }
  return bands;
}

function MarketTooltip({ active, payload }: CustomTooltipProps) {
  const slot = payload?.[0]?.payload;
  if (!active || !slot) {
    return null;
  }
  const meta = statusMeta(slot.gridLoadStatus);

  return (
    <div className="vf-tooltip">
      <div className="vf-tooltip-head">
        <span className="tabular-nums">
          {slot.startTime} – {slot.endTime}
        </span>
        <span
          className={`vf-badge ${meta.badgeClass}`}
          style={{ padding: '1px 7px', fontSize: 10.5 }}
        >
          {meta.label}
        </span>
      </div>

      {slot.negativeRce && (
        <div style={{ marginBottom: 6 }}>
          <span
            className="vf-badge vf-badge-cyan"
            style={{ padding: '1px 7px', fontSize: 10.5 }}
          >
            Cena ujemna RCE
          </span>
        </div>
      )}

      <div className="vf-tooltip-row">
        <span>Cena RCE</span>
        <strong
          className="tabular-nums"
          style={{ color: slot.negativeRce ? 'var(--accent-cyan)' : 'var(--text-primary)' }}
        >
          {fmt(slot.rcePlnPerKwh, 4)} zł/kWh
        </strong>
      </div>
      <div className="vf-tooltip-row">
        <span>Dystrybucja</span>
        <span className="tabular-nums">{fmt(slot.distributionPlnPerKwh, 4)} zł/kWh</span>
      </div>

      <div className="vf-tooltip-divider" />

      <div className="vf-tooltip-row">
        <span>Zakup brutto (z VAT)</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-primary)' }}>
          {fmt(slot.importPriceGrossPlnPerKwh, 4)} zł
        </strong>
      </div>
      <div className="vf-tooltip-row" style={{ fontSize: 11.5 }}>
        <span style={{ paddingLeft: 8 }}>w przeliczeniu EUR</span>
        <span className="tabular-nums">{fmt(slot.importPriceGrossEurPerKwh, 4)} €</span>
      </div>

      <div className="vf-tooltip-divider" />

      <div className="vf-tooltip-row">
        <span>Eksport (net-billing)</span>
        <strong className="tabular-nums" style={{ color: 'var(--accent-emerald)' }}>
          {fmt(slot.exportPricePlnPerKwh, 4)} zł
        </strong>
      </div>
      <div className="vf-tooltip-row" style={{ fontSize: 11.5 }}>
        <span style={{ paddingLeft: 8 }}>w przeliczeniu EUR</span>
        <span className="tabular-nums">{fmt(slot.exportPriceEurPerKwh, 4)} €</span>
      </div>
    </div>
  );
}

export function MarketPriceChart({ slots, eurToPlnRate }: MarketPriceChartProps) {
  const statusBands = useMemo(() => buildStatusBands(slots), [slots]);

  return (
    <section
      className="vf-card vf-chart-card"
      aria-label="Wykres 15-minutowych cen energii i stref PSE"
    >
      <div className="vf-chart-header">
        <h2 className="vf-card-title" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
          <TrendingUp size={15} style={{ color: 'var(--accent-primary)' }} />
          Ceny energii 15-min (RCE vs zakup brutto vs eksport)
        </h2>

        <div className="vf-chart-legend">
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-cyan)' }} />
            RCE (zł/kWh)
          </span>
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-primary)' }} />
            Zakup brutto z VAT
          </span>
          <span className="vf-legend-item">
            <span className="vf-legend-dot" style={{ backgroundColor: 'var(--accent-emerald)' }} />
            Eksport net-billing
          </span>
        </div>
      </div>

      <div className="vf-market-chart-box">
        <ResponsiveContainer width="100%" height="100%">
          <ComposedChart data={slots} margin={{ top: 10, right: 14, left: 0, bottom: 0 }}>
            <CartesianGrid stroke="var(--chart-grid)" strokeDasharray="3 3" vertical={false} />

            {statusBands.map((band) => (
              <ReferenceArea
                key={band.key}
                x1={band.x1}
                x2={band.x2}
                fill={statusMeta(band.status).areaColor}
                fillOpacity={0.12}
                strokeOpacity={0}
              />
            ))}

            <XAxis
              dataKey="startTime"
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
              unit=" zł"
              width={62}
            />

            <ReferenceLine
              y={0}
              stroke="var(--accent-cyan)"
              strokeDasharray="4 4"
              strokeWidth={1.5}
            />

            <Tooltip
              content={<MarketTooltip />}
              cursor={{ stroke: 'var(--border-strong)', strokeWidth: 1 }}
            />

            <Area
              type="monotone"
              dataKey="rcePlnPerKwh"
              name="RCE"
              stroke="var(--accent-cyan)"
              fill="var(--accent-cyan)"
              fillOpacity={0.14}
              strokeWidth={2}
            />
            <Line
              type="monotone"
              dataKey="importPriceGrossPlnPerKwh"
              name="Zakup brutto"
              stroke="var(--accent-primary)"
              strokeWidth={2}
              dot={false}
              activeDot={{ r: 4 }}
            />
            <Line
              type="monotone"
              dataKey="exportPricePlnPerKwh"
              name="Eksport"
              stroke="var(--accent-emerald)"
              strokeWidth={1.5}
              strokeDasharray="4 3"
              dot={false}
            />
          </ComposedChart>
        </ResponsiveContainer>
      </div>

      <div className="vf-pse-legend">
        <div className="vf-chart-legend">
          <span className="vf-legend-item">
            <span
              className="vf-pse-swatch"
              style={{
                backgroundColor: 'var(--accent-emerald-soft)',
                border: '1px solid var(--accent-emerald-border)',
              }}
            />
            Zalecane użycie (PSE)
          </span>
          <span className="vf-legend-item">
            <span
              className="vf-pse-swatch"
              style={{
                backgroundColor: 'var(--accent-amber-soft)',
                border: '1px solid var(--accent-amber-border)',
              }}
            />
            Oszczędzaj (PSE)
          </span>
          <span className="vf-legend-item">
            <span
              className="vf-pse-swatch"
              style={{
                backgroundColor: 'var(--accent-red-soft)',
                border: '1px solid var(--accent-red-border)',
              }}
            />
            Szczyt PSE
          </span>
          <span className="vf-legend-item">
            <span className="vf-ref-dash" />
            Próg 0 zł/kWh (ceny ujemne poniżej)
          </span>
        </div>

        <span className="tabular-nums">Kurs NBP: 1 EUR = {fmt(eurToPlnRate, 4)} PLN</span>
      </div>
    </section>
  );
}
