import { ArrowDownToLine, Calendar, Coins, Percent, Sun } from 'lucide-react';
import type { HistoricalStatisticsResponse, MetricStatsDto } from '../../api/types';

interface StatisticsSummaryCardsProps {
  stats: HistoricalStatisticsResponse;
}

interface StatConfig {
  label: string;
  unit: string;
  icon: typeof Coins;
  iconColor: string;
  metric: MetricStatsDto;
  digits: number;
  scale: number;
}

function fmt(value: number, digits: number): string {
  return value.toLocaleString('pl-PL', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

export function StatisticsSummaryCards({ stats }: StatisticsSummaryCardsProps) {
  const configs: StatConfig[] = [
    {
      label: 'Koszt netto (PLN)',
      unit: 'PLN',
      icon: Coins,
      iconColor: 'var(--accent-primary)',
      metric: stats.netCostPln,
      digits: 2,
      scale: 1,
    },
    {
      label: 'Koszt netto (EUR)',
      unit: 'EUR',
      icon: Coins,
      iconColor: 'var(--accent-cyan)',
      metric: stats.netCostEur,
      digits: 2,
      scale: 1,
    },
    {
      label: 'Autokonsumpcja PV',
      unit: '%',
      icon: Percent,
      iconColor: 'var(--accent-emerald)',
      metric: stats.selfConsumptionRatio,
      digits: 1,
      scale: 100,
    },
    {
      label: 'Produkcja PV',
      unit: 'kWh',
      icon: Sun,
      iconColor: 'var(--accent-emerald)',
      metric: stats.pvProductionKwh,
      digits: 2,
      scale: 1,
    },
    {
      label: 'Pobór z sieci',
      unit: 'kWh',
      icon: ArrowDownToLine,
      iconColor: 'var(--accent-amber)',
      metric: stats.gridImportKwh,
      digits: 2,
      scale: 1,
    },
  ];

  return (
    <section aria-label="Statystyki historyczne">
      <div className="vf-meta-strip" style={{ marginBottom: 14 }}>
        <div className="vf-meta-group">
          <Calendar size={15} style={{ color: 'var(--accent-primary)' }} />
          <span>
            Okres analizy:{' '}
            <strong className="tabular-nums" style={{ color: 'var(--text-primary)' }}>
              {stats.fromDate} – {stats.toDate}
            </strong>
          </span>
        </div>
        <span className="vf-badge vf-badge-primary tabular-nums">
          Przeanalizowane dni: {stats.daysCount}
        </span>
      </div>

      <div className="vf-stats-grid">
        {configs.map((cfg) => {
          const Icon = cfg.icon;
          return (
            <article key={cfg.label} className="vf-card vf-stat-card">
              <div className="vf-card-header" style={{ marginBottom: 0 }}>
                <h2 className="vf-card-title">
                  <Icon size={15} style={{ color: cfg.iconColor }} />
                  {cfg.label}
                </h2>
                <span className="vf-badge vf-badge-primary" style={{ padding: '1px 7px', fontSize: 10.5 }}>
                  Średnia
                </span>
              </div>

              <div className="vf-kpi-main">
                <span className="vf-kpi-value tabular-nums" style={{ fontSize: 24 }}>
                  {fmt(cfg.metric.average * cfg.scale, cfg.digits)}
                </span>
                <span className="vf-kpi-unit">{cfg.unit}</span>
              </div>

              <div className="vf-stat-subgrid tabular-nums">
                <div className="vf-stat-sub">
                  <span className="vf-stat-sub-label">Mediana</span>
                  <span className="vf-stat-sub-value">
                    {fmt(cfg.metric.median * cfg.scale, cfg.digits)}
                  </span>
                </div>
                <div className="vf-stat-sub">
                  <span className="vf-stat-sub-label">Min</span>
                  <span className="vf-stat-sub-value">
                    {fmt(cfg.metric.min * cfg.scale, cfg.digits)}
                  </span>
                </div>
                <div className="vf-stat-sub">
                  <span className="vf-stat-sub-label">Max</span>
                  <span className="vf-stat-sub-value">
                    {fmt(cfg.metric.max * cfg.scale, cfg.digits)}
                  </span>
                </div>
              </div>
            </article>
          );
        })}
      </div>
    </section>
  );
}
