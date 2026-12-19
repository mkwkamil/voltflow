import { useEffect, useMemo, useState } from 'react';
import {
  Activity,
  Banknote,
  Coins,
  Receipt,
  RefreshCw,
  Zap,
} from 'lucide-react';
import { getMarketPrices } from '../../api/client';
import type { MarketPricesResponse, ProfileResponse } from '../../api/types';
import { ErrorBanner } from '../../components/ErrorBanner';
import { LoadingState } from '../../components/LoadingState';
import { MarketPriceChart } from './MarketPriceChart';
import './market.css';

interface MarketPricesPageProps {
  activeProfile: ProfileResponse | null;
  selectedDate: string;
}

interface FetchState {
  key: string;
  data: MarketPricesResponse | null;
  error: unknown;
}

function fmt(value: number, digits = 2): string {
  return value.toLocaleString('pl-PL', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

export function MarketPricesPage({ activeProfile, selectedDate }: MarketPricesPageProps) {
  const [reloadToken, setReloadToken] = useState(0);
  const requestKey = `${selectedDate}:${activeProfile?.id ?? 'default'}:${reloadToken}`;
  const [state, setState] = useState<FetchState>({ key: '', data: null, error: null });

  useEffect(() => {
    let cancelled = false;
    getMarketPrices(selectedDate, activeProfile?.id)
      .then((response) => {
        if (!cancelled) {
          setState({ key: requestKey, data: response, error: null });
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setState({ key: requestKey, data: null, error: err });
        }
      });

    return () => {
      cancelled = true;
    };
  }, [selectedDate, activeProfile?.id, requestKey]);

  const loading = state.key !== requestKey;
  const data = loading ? null : state.data;
  const error = loading ? null : state.error;

  const stats = useMemo(() => {
    if (!data || data.slots.length === 0) {
      return null;
    }
    let minRce = data.slots[0].rcePlnPerKwh;
    let maxRce = data.slots[0].rcePlnPerKwh;
    let sumRce = 0;
    let minGross = data.slots[0].importPriceGrossPlnPerKwh;
    let maxGross = data.slots[0].importPriceGrossPlnPerKwh;
    let peakSlots = 0;

    for (const s of data.slots) {
      if (s.rcePlnPerKwh < minRce) minRce = s.rcePlnPerKwh;
      if (s.rcePlnPerKwh > maxRce) maxRce = s.rcePlnPerKwh;
      sumRce += s.rcePlnPerKwh;
      if (s.importPriceGrossPlnPerKwh < minGross) minGross = s.importPriceGrossPlnPerKwh;
      if (s.importPriceGrossPlnPerKwh > maxGross) maxGross = s.importPriceGrossPlnPerKwh;
      if (
        s.gridLoadStatus === 'SAVING_RECOMMENDED' ||
        s.gridLoadStatus === 'SAVING_REQUIRED'
      ) {
        peakSlots++;
      }
    }

    return {
      minRce,
      maxRce,
      avgRce: sumRce / data.slots.length,
      minGross,
      maxGross,
      peakSlots,
    };
  }, [data]);

  const tariffBadge = activeProfile
    ? `${activeProfile.distributionTariff.name} · VAT ${Math.round(activeProfile.vatRate * 100)}%`
    : 'G11 · VAT 23%';

  const handleRefresh = () => {
    setReloadToken((prev) => prev + 1);
  };

  return (
    <>
      <div className="vf-page-header">
        <div>
          <h1 className="vf-page-title">Rynek energii i Kompas PSE</h1>
          <p className="vf-page-subtitle">
            {selectedDate} ·{' '}
            {activeProfile
              ? `Taryfa z profilu: ${activeProfile.name} (${tariffBadge})`
              : 'Domyślna taryfa G11 (0,35 zł/kWh) · VAT 23%'}
          </p>
        </div>

        <button
          type="button"
          className="vf-btn"
          disabled={loading}
          onClick={handleRefresh}
        >
          <RefreshCw size={15} className={loading ? 'vf-spinner' : undefined} />
          Odśwież
        </button>
      </div>

      {error !== null && <ErrorBanner error={error} onRetry={handleRefresh} />}

      {loading ? (
        <LoadingState message="Pobieranie 15-minutowych cen RCE z PSE i kursu EUR/PLN z NBP..." />
      ) : data && stats ? (
        <>
          <section className="vf-market-kpi-grid" aria-label="Podsumowanie cen rynkowych">
            <article className="vf-card vf-market-kpi-card">
              <div className="vf-card-header" style={{ marginBottom: 0 }}>
                <h2 className="vf-card-title">
                  <Banknote size={15} />
                  Kurs EUR/PLN (NBP)
                </h2>
                <span className="vf-badge vf-badge-primary tabular-nums">
                  Tabela: {data.exchangeRateDate}
                </span>
              </div>
              <div className="vf-kpi-main">
                <span className="vf-kpi-value tabular-nums">{fmt(data.eurToPlnRate, 4)}</span>
                <span className="vf-kpi-unit">PLN</span>
              </div>
            </article>

            <article className="vf-card vf-market-kpi-card">
              <div className="vf-card-header" style={{ marginBottom: 0 }}>
                <h2 className="vf-card-title">
                  <Coins size={15} />
                  Cena giełdowa RCE
                </h2>
                <span className="vf-badge vf-badge-cyan tabular-nums">
                  Śr. {fmt(stats.avgRce, 2)} zł
                </span>
              </div>
              <div className="vf-kpi-main">
                <span className="vf-kpi-value tabular-nums" style={{ fontSize: 22 }}>
                  {fmt(stats.minRce, 2)} – {fmt(stats.maxRce, 2)}
                </span>
                <span className="vf-kpi-unit">zł/kWh</span>
              </div>
            </article>

            <article className="vf-card vf-market-kpi-card">
              <div className="vf-card-header" style={{ marginBottom: 0 }}>
                <h2 className="vf-card-title">
                  <Receipt size={15} />
                  Zakup brutto
                </h2>
                <span className="vf-badge vf-badge-primary tabular-nums">{tariffBadge}</span>
              </div>
              <div className="vf-kpi-main">
                <span className="vf-kpi-value tabular-nums" style={{ fontSize: 22 }}>
                  {fmt(stats.minGross, 2)} – {fmt(stats.maxGross, 2)}
                </span>
                <span className="vf-kpi-unit">zł/kWh</span>
              </div>
            </article>

            <article className="vf-card vf-market-kpi-card">
              <div className="vf-card-header" style={{ marginBottom: 0 }}>
                <h2 className="vf-card-title">
                  <Activity size={15} />
                  Kompas PSE
                </h2>
                <span
                  className={`vf-badge tabular-nums ${
                    data.negativePriceWindows.length > 0 ? 'vf-badge-cyan' : 'vf-badge-emerald'
                  }`}
                >
                  {data.negativePriceWindows.length > 0
                    ? `${data.negativePriceWindows.length} okien ujemnych`
                    : 'Brak cen ujemnych'}
                </span>
              </div>
              <div className="vf-kpi-main">
                <span className="vf-kpi-value tabular-nums">{stats.peakSlots}</span>
                <span className="vf-kpi-unit">slotów szczytu</span>
              </div>
            </article>
          </section>

          {data.negativePriceWindows.length > 0 && (
            <section
              className="vf-card vf-neg-banner"
              aria-label="Wykryte okna ujemnych cen energii"
            >
              <div className="vf-chart-header">
                <h2 className="vf-card-title" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
                  <Zap size={15} style={{ color: 'var(--accent-cyan)' }} />
                  Wykryte okna ujemnych cen RCE
                </h2>
                <span className="vf-badge vf-badge-cyan tabular-nums">
                  {data.negativePriceWindows.length}{' '}
                  {data.negativePriceWindows.length === 1 ? 'okno' : 'okna/okien'}
                </span>
              </div>

              <div className="vf-neg-windows-grid">
                {data.negativePriceWindows.map((win) => (
                  <div key={`${win.startSlot}-${win.endSlot}`} className="vf-neg-chip">
                    <div className="vf-neg-chip-head">
                      <span className="tabular-nums">
                        {win.startTime} – {win.endTime}
                      </span>
                      <span className="vf-badge vf-badge-cyan tabular-nums">
                        {win.slotCount} × 15 min
                      </span>
                    </div>
                    <div className="vf-neg-chip-meta tabular-nums">
                      <span>
                        Min:{' '}
                        <strong style={{ color: 'var(--accent-cyan)' }}>
                          {fmt(win.minRcePlnPerKwh, 4)} zł
                        </strong>
                      </span>
                      <span>
                        Śr.:{' '}
                        <strong style={{ color: 'var(--text-primary)' }}>
                          {fmt(win.avgRcePlnPerKwh, 4)} zł
                        </strong>
                      </span>
                    </div>
                  </div>
                ))}
              </div>
            </section>
          )}

          <MarketPriceChart slots={data.slots} eurToPlnRate={data.eurToPlnRate} />
        </>
      ) : null}
    </>
  );
}
