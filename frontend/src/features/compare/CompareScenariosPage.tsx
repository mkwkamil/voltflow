import { useState } from 'react';
import {
  ArrowDownToLine,
  GitCompareArrows,
  Home,
  Loader2,
  Percent,
  Play,
  Sparkles,
  Wallet,
} from 'lucide-react';
import { compareScenarios } from '../../api/client';
import type {
  OptimizationMode,
  ProfileResponse,
  ScenarioComparisonResponse,
} from '../../api/types';
import { ErrorBanner } from '../../components/ErrorBanner';
import { LoadingState } from '../../components/LoadingState';
import { ComparisonChart } from './ComparisonChart';
import './compare.css';

interface CompareScenariosPageProps {
  activeProfile: ProfileResponse | null;
  selectedDate: string;
  onNavigateToProfiles: () => void;
}

interface ScenarioConfig {
  label: string;
  mode: OptimizationMode;
  withoutStorage: boolean;
}

const MODE_OPTIONS: Array<{ value: OptimizationMode; label: string }> = [
  { value: 'LOWEST_COST', label: 'Najniższy koszt (LOWEST_COST)' },
  { value: 'MAX_SELF_CONSUMPTION', label: 'Autokonsumpcja PV (MAX_SELF_CONSUMPTION)' },
  { value: 'GRID_RELIEF', label: 'Odciążenie sieci (GRID_RELIEF)' },
];

function fmt(value: number, digits = 2): string {
  return value.toLocaleString('pl-PL', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function fmtSigned(value: number, digits = 2): string {
  const prefix = value > 0 ? '+' : '';
  return `${prefix}${fmt(value, digits)}`;
}

export function CompareScenariosPage({
  activeProfile,
  selectedDate,
  onNavigateToProfiles,
}: CompareScenariosPageProps) {
  const [baseline, setBaseline] = useState<ScenarioConfig>({
    label: 'Bez magazynu',
    mode: 'LOWEST_COST',
    withoutStorage: true,
  });
  const [alternative, setAlternative] = useState<ScenarioConfig>({
    label: 'Z magazynem',
    mode: 'LOWEST_COST',
    withoutStorage: false,
  });

  const [result, setResult] = useState<ScenarioComparisonResponse | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<unknown>(null);

  const applyPreset = (base: ScenarioConfig, alt: ScenarioConfig) => {
    setBaseline(base);
    setAlternative(alt);
  };

  const handleCompare = async () => {
    if (!activeProfile) {
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const response = await compareScenarios({
        householdProfileId: activeProfile.id,
        date: selectedDate,
        baselineLabel: baseline.label.trim() || 'Scenariusz A',
        baselineMode: baseline.mode,
        baselineWithoutStorage: baseline.withoutStorage,
        alternativeLabel: alternative.label.trim() || 'Scenariusz B',
        alternativeMode: alternative.mode,
        alternativeWithoutStorage: alternative.withoutStorage,
      });
      setResult(response);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  };

  const selfConsDeltaPp = result ? result.selfConsumptionDelta * 100 : 0;

  return (
    <>
      <div className="vf-page-header">
        <div>
          <h1 className="vf-page-title">Porównywarka scenariuszy</h1>
          <p className="vf-page-subtitle">
            {activeProfile
              ? `${activeProfile.name} · ${selectedDate} · Wylicz różnicę kosztów i oszczędności dla tego samego dnia.`
              : 'Wybierz lub utwórz profil domu, aby porównać dwa scenariusze optymalizacji.'}
          </p>
        </div>
      </div>

      {/* Quick Presets + CTA */}
      <section className="vf-card vf-compare-presets" aria-label="Gotowe zestawy porównań">
        <div className="vf-preset-row">
          <button
            type="button"
            className="vf-preset-chip"
            onClick={() =>
              applyPreset(
                { label: 'Bez magazynu', mode: 'LOWEST_COST', withoutStorage: true },
                { label: 'Z magazynem', mode: 'LOWEST_COST', withoutStorage: false },
              )
            }
          >
            Z magazynem vs Bez magazynu
          </button>
          <button
            type="button"
            className="vf-preset-chip"
            onClick={() =>
              applyPreset(
                { label: 'Najniższy koszt', mode: 'LOWEST_COST', withoutStorage: false },
                { label: 'Autokonsumpcja PV', mode: 'MAX_SELF_CONSUMPTION', withoutStorage: false },
              )
            }
          >
            Koszt vs Autokonsumpcja PV
          </button>
          <button
            type="button"
            className="vf-preset-chip"
            onClick={() =>
              applyPreset(
                { label: 'Najniższy koszt', mode: 'LOWEST_COST', withoutStorage: false },
                { label: 'Odciążenie sieci', mode: 'GRID_RELIEF', withoutStorage: false },
              )
            }
          >
            Koszt vs Odciążenie sieci
          </button>
        </div>

        <button
          type="button"
          className="vf-btn vf-btn-primary"
          disabled={!activeProfile || loading}
          onClick={() => void handleCompare()}
        >
          {loading ? (
            <Loader2 size={15} className="vf-spinner" style={{ color: 'var(--text-inverse)' }} />
          ) : (
            <Play size={15} />
          )}
          {loading ? 'Porównywanie...' : 'Porównaj scenariusze'}
        </button>
      </section>

      {/* Scenario A & B configuration */}
      <section className="vf-compare-config-grid" aria-label="Konfiguracja scenariuszy">
        <article className="vf-card vf-compare-card">
          <div className="vf-toggle-row">
            <h2 className="vf-toggle-title">
              <GitCompareArrows size={15} style={{ color: 'var(--accent-amber)' }} />
              Scenariusz bazowy (A)
            </h2>
            <span className="vf-badge vf-badge-amber">Baza</span>
          </div>

          <label className="vf-field">
            <span className="vf-label">Etykieta scenariusza</span>
            <input
              type="text"
              className="vf-input"
              value={baseline.label}
              onChange={(e) => setBaseline((prev) => ({ ...prev, label: e.target.value }))}
            />
          </label>

          <label className="vf-field">
            <span className="vf-label">Tryb optymalizacji</span>
            <select
              className="vf-select"
              value={baseline.mode}
              onChange={(e) =>
                setBaseline((prev) => ({ ...prev, mode: e.target.value as OptimizationMode }))
              }
            >
              {MODE_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </label>

          <div className="vf-toggle-row">
            <span className="vf-label">Symulacja bez magazynu energii</span>
            <button
              type="button"
              className="vf-switch-btn"
              aria-pressed={baseline.withoutStorage}
              onClick={() =>
                setBaseline((prev) => ({ ...prev, withoutStorage: !prev.withoutStorage }))
              }
            >
              {baseline.withoutStorage ? 'Bez magazynu' : 'Z profilu domu'}
            </button>
          </div>
        </article>

        <article className="vf-card vf-compare-card">
          <div className="vf-toggle-row">
            <h2 className="vf-toggle-title">
              <Sparkles size={15} style={{ color: 'var(--accent-emerald)' }} />
              Scenariusz alternatywny (B)
            </h2>
            <span className="vf-badge vf-badge-emerald">Alternatywa</span>
          </div>

          <label className="vf-field">
            <span className="vf-label">Etykieta scenariusza</span>
            <input
              type="text"
              className="vf-input"
              value={alternative.label}
              onChange={(e) => setAlternative((prev) => ({ ...prev, label: e.target.value }))}
            />
          </label>

          <label className="vf-field">
            <span className="vf-label">Tryb optymalizacji</span>
            <select
              className="vf-select"
              value={alternative.mode}
              onChange={(e) =>
                setAlternative((prev) => ({ ...prev, mode: e.target.value as OptimizationMode }))
              }
            >
              {MODE_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </label>

          <div className="vf-toggle-row">
            <span className="vf-label">Symulacja bez magazynu energii</span>
            <button
              type="button"
              className="vf-switch-btn"
              aria-pressed={alternative.withoutStorage}
              onClick={() =>
                setAlternative((prev) => ({ ...prev, withoutStorage: !prev.withoutStorage }))
              }
            >
              {alternative.withoutStorage ? 'Bez magazynu' : 'Z profilu domu'}
            </button>
          </div>
        </article>
      </section>

      {error !== null && (
        <ErrorBanner
          error={error}
          onRetry={activeProfile ? () => void handleCompare() : undefined}
          onDismiss={() => setError(null)}
        />
      )}

      {!activeProfile ? (
        <section className="vf-card vf-empty-card">
          <span className="vf-empty-icon">
            <Home size={20} />
          </span>
          <div>
            <h2 style={{ margin: 0, fontSize: 16, fontWeight: 600 }}>Brak aktywnego profilu domu</h2>
            <p style={{ margin: '6px 0 0', color: 'var(--text-secondary)' }}>
              Aby uruchomić porównanie scenariuszy, utwórz lub wybierz profil domu.
            </p>
          </div>
          <button type="button" className="vf-btn vf-btn-primary" onClick={onNavigateToProfiles}>
            Przejdź do konfiguratora profilu
          </button>
        </section>
      ) : loading ? (
        <LoadingState message="Symulowanie obu scenariuszy dla 96 slotów i liczenie oszczędności..." />
      ) : result ? (
        <>
          <section className="vf-compare-kpi-grid" aria-label="Wyniki porównania scenariuszy">
            <article className="vf-card vf-kpi-card">
              <div className="vf-card-header" style={{ marginBottom: 0 }}>
                <h2 className="vf-card-title">
                  <Wallet size={15} />
                  Oszczędność dobowa
                </h2>
                <span
                  className={`vf-badge tabular-nums ${
                    result.savingsPln >= 0 ? 'vf-badge-emerald' : 'vf-badge-red'
                  }`}
                >
                  {fmtSigned(result.savingsEur)} EUR
                </span>
              </div>
              <div className="vf-kpi-main">
                <span className="vf-kpi-value tabular-nums">{fmtSigned(result.savingsPln)}</span>
                <span className="vf-kpi-unit">PLN</span>
              </div>
              <div className="vf-kpi-foot tabular-nums">
                <span>Względem bazy</span>
                <strong style={{ color: result.savingsPln >= 0 ? 'var(--accent-emerald)' : 'var(--accent-red)' }}>
                  {fmtSigned(result.savingsPercent, 1)}%
                </strong>
              </div>
            </article>

            <article className="vf-card vf-kpi-card">
              <div className="vf-card-header" style={{ marginBottom: 0 }}>
                <h2 className="vf-card-title">
                  <GitCompareArrows size={15} />
                  Koszt alternatywy
                </h2>
                <span className="vf-badge vf-badge-primary">{result.alternativeLabel}</span>
              </div>
              <div className="vf-kpi-main">
                <span className="vf-kpi-value tabular-nums">
                  {fmt(result.alternativeNetCostPln)}
                </span>
                <span className="vf-kpi-unit">PLN</span>
              </div>
              <div className="vf-kpi-foot tabular-nums">
                <span>{result.baselineLabel}</span>
                <span>{fmt(result.baselineNetCostPln)} PLN</span>
              </div>
            </article>

            <article className="vf-card vf-kpi-card">
              <div className="vf-card-header" style={{ marginBottom: 0 }}>
                <h2 className="vf-card-title">
                  <Percent size={15} />
                  Autokonsumpcja PV
                </h2>
                <span
                  className={`vf-badge tabular-nums ${
                    selfConsDeltaPp >= 0 ? 'vf-badge-emerald' : 'vf-badge-amber'
                  }`}
                >
                  {fmtSigned(selfConsDeltaPp, 1)} pp
                </span>
              </div>
              <div className="vf-kpi-main">
                <span className="vf-kpi-value tabular-nums">{fmtSigned(selfConsDeltaPp, 1)}</span>
                <span className="vf-kpi-unit">pp</span>
              </div>
              <div className="vf-kpi-foot">
                <span>Zmiana udziału własnego PV</span>
              </div>
            </article>

            <article className="vf-card vf-kpi-card">
              <div className="vf-card-header" style={{ marginBottom: 0 }}>
                <h2 className="vf-card-title">
                  <ArrowDownToLine size={15} />
                  Pobór z sieci (delta)
                </h2>
                <span className="vf-badge vf-badge-cyan tabular-nums">
                  Szczyt: {fmtSigned(result.peakHoursImportDeltaKwh)} kWh
                </span>
              </div>
              <div className="vf-kpi-main">
                <span className="vf-kpi-value tabular-nums">
                  {fmtSigned(result.gridImportDeltaKwh)}
                </span>
                <span className="vf-kpi-unit">kWh</span>
              </div>
              <div className="vf-kpi-foot">
                <span>Wartość ujemna = mniejszy pobór</span>
              </div>
            </article>
          </section>

          <ComparisonChart comparison={result} />
        </>
      ) : null}
    </>
  );
}
