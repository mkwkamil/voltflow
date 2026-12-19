import { ArrowDownToLine, ArrowUpFromLine, Coins, Sun } from 'lucide-react';
import type { ScheduleSummaryDto } from '../../api/types';

interface ScheduleKpiCardsProps {
  summary: ScheduleSummaryDto;
}

function formatNumber(value: number, fractionDigits = 2): string {
  return value.toLocaleString('pl-PL', {
    minimumFractionDigits: fractionDigits,
    maximumFractionDigits: fractionDigits,
  });
}

export function ScheduleKpiCards({ summary }: ScheduleKpiCardsProps) {
  const selfConsumptionPct = Math.round(summary.selfConsumptionRatio * 1000) / 10;
  const hasPeakImport = summary.peakHoursImportKwh > 0.001;
  const isNetRevenue = summary.netCostPln < 0;

  return (
    <section className="vf-kpi-grid" aria-label="Podsumowanie dobowe harmonogramu">
      {/* 1. Koszt netto PLN / EUR */}
      <article className="vf-card vf-kpi-card">
        <div className="vf-card-header" style={{ marginBottom: 0 }}>
          <h2 className="vf-card-title">
            <Coins size={15} />
            Koszt netto doby
          </h2>
          <span className={`vf-badge tabular-nums ${isNetRevenue ? 'vf-badge-emerald' : 'vf-badge-primary'}`}>
            {formatNumber(summary.netCostEur, 2)} EUR
          </span>
        </div>

        <div className="vf-kpi-main">
          <span className="vf-kpi-value tabular-nums">
            {formatNumber(summary.netCostPln, 2)}
          </span>
          <span className="vf-kpi-unit">PLN</span>
        </div>

        <div className="vf-kpi-foot tabular-nums">
          <span>Zakup: {formatNumber(summary.totalImportCostPln, 2)} zł</span>
          <span>Eksport: -{formatNumber(summary.totalExportRevenuePln, 2)} zł</span>
        </div>
      </article>

      {/* 2. Produkcja PV & Autokonsumpcja */}
      <article className="vf-card vf-kpi-card">
        <div className="vf-card-header" style={{ marginBottom: 0 }}>
          <h2 className="vf-card-title">
            <Sun size={15} />
            Produkcja PV
          </h2>
          <span className="vf-badge vf-badge-emerald tabular-nums">
            {formatNumber(selfConsumptionPct, 1)}% auto
          </span>
        </div>

        <div className="vf-kpi-main">
          <span className="vf-kpi-value tabular-nums">
            {formatNumber(summary.totalPvProductionKwh, 2)}
          </span>
          <span className="vf-kpi-unit">kWh</span>
        </div>

        <div className="vf-kpi-foot">
          <span>Wskaźnik autokonsumpcji</span>
          <span className="tabular-nums" style={{ color: 'var(--accent-emerald)', fontWeight: 600 }}>
            {formatNumber(selfConsumptionPct, 1)}%
          </span>
        </div>
      </article>

      {/* 3. Pobór z sieci & Szczyt PSE */}
      <article className="vf-card vf-kpi-card">
        <div className="vf-card-header" style={{ marginBottom: 0 }}>
          <h2 className="vf-card-title">
            <ArrowDownToLine size={15} />
            Pobór z sieci
          </h2>
          <span className={`vf-badge tabular-nums ${hasPeakImport ? 'vf-badge-amber' : 'vf-badge-emerald'}`}>
            {hasPeakImport
              ? `Szczyt: ${formatNumber(summary.peakHoursImportKwh, 2)} kWh`
              : '0 kWh w szczycie'}
          </span>
        </div>

        <div className="vf-kpi-main">
          <span className="vf-kpi-value tabular-nums">
            {formatNumber(summary.totalGridImportKwh, 2)}
          </span>
          <span className="vf-kpi-unit">kWh</span>
        </div>

        <div className="vf-kpi-foot">
          <span>Zużycie całkowite domu</span>
          <span className="tabular-nums" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
            {formatNumber(summary.totalConsumptionKwh, 2)} kWh
          </span>
        </div>
      </article>

      {/* 4. Eksport do sieci */}
      <article className="vf-card vf-kpi-card">
        <div className="vf-card-header" style={{ marginBottom: 0 }}>
          <h2 className="vf-card-title">
            <ArrowUpFromLine size={15} />
            Eksport nadwyżek
          </h2>
          <span className="vf-badge vf-badge-cyan tabular-nums">
            +{formatNumber(summary.totalExportRevenuePln, 2)} zł
          </span>
        </div>

        <div className="vf-kpi-main">
          <span className="vf-kpi-value tabular-nums">
            {formatNumber(summary.totalGridExportKwh, 2)}
          </span>
          <span className="vf-kpi-unit">kWh</span>
        </div>

        <div className="vf-kpi-foot">
          <span>Rozliczenie net-billing</span>
          <span>max(0, RCE)</span>
        </div>
      </article>
    </section>
  );
}
