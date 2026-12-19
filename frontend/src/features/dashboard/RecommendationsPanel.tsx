import {
  BatteryCharging,
  Car,
  CheckCircle2,
  Clock,
  TrendingDown,
  Zap,
} from 'lucide-react';
import type { RecommendationDto, RecommendationType } from '../../api/types';

interface RecommendationsPanelProps {
  recommendations: RecommendationDto[];
}

interface RecommendationMeta {
  icon: typeof BatteryCharging;
  badgeClass: string;
  badgeLabel: string;
  iconColor: string;
  title: string;
}

function fmt(value: number, digits = 4): string {
  return value.toLocaleString('pl-PL', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function getRecommendationMeta(
  type: RecommendationType,
  applianceName: string | null,
): RecommendationMeta {
  switch (type) {
    case 'CHARGE_BATTERY':
      return {
        icon: BatteryCharging,
        badgeClass: 'vf-badge-amber',
        badgeLabel: 'Magazyn',
        iconColor: 'var(--accent-amber)',
        title: 'Naładuj magazyn energii',
      };
    case 'CHARGE_EV':
      return {
        icon: Car,
        badgeClass: 'vf-badge-cyan',
        badgeLabel: 'EV',
        iconColor: 'var(--accent-cyan)',
        title: 'Naładuj samochód EV',
      };
    case 'SHIFT_APPLIANCE':
      return {
        icon: Clock,
        badgeClass: 'vf-badge-primary',
        badgeLabel: 'Przesunięcie',
        iconColor: 'var(--accent-primary)',
        title: applianceName ? `Przesuń: ${applianceName}` : 'Przesuń urządzenie',
      };
    case 'INCREASE_CONSUMPTION':
      return {
        icon: TrendingDown,
        badgeClass: 'vf-badge-emerald',
        badgeLabel: 'Zużycie',
        iconColor: 'var(--accent-emerald)',
        title: 'Zwiększ zużycie własne',
      };
  }
}

export function RecommendationsPanel({ recommendations }: RecommendationsPanelProps) {
  if (recommendations.length === 0) {
    return (
      <section className="vf-card vf-rec-empty" aria-label="Alerty cen ujemnych">
        <CheckCircle2 size={16} style={{ color: 'var(--accent-emerald)', flexShrink: 0 }} />
        <span>
          Brak ujemnych cen RCE w wybranej dobie — detektor cen ujemnych nie wykrył okien
          wymagających dodatkowego obciążenia.
        </span>
      </section>
    );
  }

  return (
    <section
      className="vf-card vf-rec-section"
      aria-label="Alerty ujemnych cen energii i zalecenia"
    >
      <div className="vf-chart-header">
        <h2 className="vf-card-title" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
          <Zap size={15} style={{ color: 'var(--accent-cyan)' }} />
          Alerty ujemnych cen energii i zalecenia
        </h2>
        <span className="vf-badge vf-badge-cyan tabular-nums">
          {recommendations.length} {recommendations.length === 1 ? 'zalecenie' : 'zaleceń'}
        </span>
      </div>

      <div className="vf-rec-grid">
        {recommendations.map((rec, idx) => {
          const meta = getRecommendationMeta(rec.type, rec.applianceName);
          const Icon = meta.icon;
          const slotCount = rec.endSlot - rec.startSlot + 1;
          const key = `${rec.type}-${rec.startSlot}-${rec.endSlot}-${rec.applianceId ?? idx}`;

          return (
            <article key={key} className="vf-rec-card">
              <div className="vf-rec-card-head">
                <div className="vf-rec-title-group">
                  <span className="vf-rec-icon" style={{ color: meta.iconColor }}>
                    <Icon size={16} />
                  </span>
                  <h3 className="vf-rec-title">{meta.title}</h3>
                </div>
                <span className={`vf-badge ${meta.badgeClass}`}>{meta.badgeLabel}</span>
              </div>

              <div className="vf-rec-metrics">
                <span className="vf-rec-metric tabular-nums">
                  <span>Okno:</span>
                  <strong>
                    {rec.startTime} – {rec.endTime}
                  </strong>
                  <span>({slotCount} × 15 min)</span>
                </span>
                <span className="vf-rec-metric tabular-nums">
                  <span>Min RCE:</span>
                  <strong style={{ color: 'var(--accent-cyan)' }}>
                    {fmt(rec.minRcePlnPerKwh, 4)} zł/kWh
                  </strong>
                </span>
                <span className="vf-rec-metric tabular-nums">
                  <span>Śr. RCE:</span>
                  <strong>{fmt(rec.avgRcePlnPerKwh, 4)} zł/kWh</strong>
                </span>
                {rec.recommendedChargeKwh !== null && (
                  <span className="vf-rec-metric tabular-nums">
                    <span>Zalecana energia:</span>
                    <strong style={{ color: 'var(--accent-emerald)' }}>
                      {fmt(rec.recommendedChargeKwh, 2)} kWh
                    </strong>
                  </span>
                )}
              </div>

              <p className="vf-rec-message">{rec.message}</p>
            </article>
          );
        })}
      </div>
    </section>
  );
}
