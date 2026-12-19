import { useMemo, useState } from 'react';
import { ChevronDown, ChevronUp, Table2 } from 'lucide-react';
import type { GridLoadStatus, ScheduleSlotDto } from '../../api/types';

interface ScheduleTableProps {
  slots: ScheduleSlotDto[];
  hasBattery: boolean;
}

type SlotFilter = 'ALL' | 'ACTIVE_LOADS' | 'PEAK' | 'NEGATIVE_COST';

function fmt(value: number, digits = 2): string {
  return value.toLocaleString('pl-PL', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function isPeakStatus(status: GridLoadStatus): boolean {
  return status === 'SAVING_RECOMMENDED' || status === 'SAVING_REQUIRED';
}

function statusBadge(status: GridLoadStatus): { label: string; className: string } {
  switch (status) {
    case 'RECOMMENDED_USE':
      return { label: 'Zalecane', className: 'vf-badge-emerald' };
    case 'SAVING_RECOMMENDED':
      return { label: 'Oszczędzaj', className: 'vf-badge-amber' };
    case 'SAVING_REQUIRED':
      return { label: 'Szczyt PSE', className: 'vf-badge-red' };
    default:
      return { label: 'Normalny', className: 'vf-badge-primary' };
  }
}

export function ScheduleTable({ slots, hasBattery }: ScheduleTableProps) {
  const [expanded, setExpanded] = useState(true);
  const [filter, setFilter] = useState<SlotFilter>('ALL');

  const counts = useMemo(() => {
    let activeLoads = 0;
    let peak = 0;
    let negativeCost = 0;
    for (const slot of slots) {
      if (slot.activeAppliances.length > 0 || slot.evChargeKwh > 0) {
        activeLoads++;
      }
      if (isPeakStatus(slot.gridLoadStatus)) {
        peak++;
      }
      if (slot.netCostPln <= 0) {
        negativeCost++;
      }
    }
    return { activeLoads, peak, negativeCost };
  }, [slots]);

  const filteredSlots = useMemo(() => {
    switch (filter) {
      case 'ACTIVE_LOADS':
        return slots.filter((s) => s.activeAppliances.length > 0 || s.evChargeKwh > 0);
      case 'PEAK':
        return slots.filter((s) => isPeakStatus(s.gridLoadStatus));
      case 'NEGATIVE_COST':
        return slots.filter((s) => s.netCostPln <= 0);
      default:
        return slots;
    }
  }, [slots, filter]);

  return (
    <section className="vf-card vf-chart-card" aria-label="Tabela 96 slotów harmonogramu">
      <div className="vf-table-controls">
        <div style={{ display: 'inline-flex', alignItems: 'center', gap: 10 }}>
          <h2 className="vf-card-title" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
            <Table2 size={15} style={{ color: 'var(--accent-primary)' }} />
            Tabela slotów 15-minutowych
          </h2>
          <span className="vf-badge vf-badge-primary tabular-nums">
            {filteredSlots.length} / {slots.length}
          </span>
        </div>

        <div style={{ display: 'inline-flex', flexWrap: 'wrap', alignItems: 'center', gap: 8 }}>
          {expanded && (
            <div className="vf-filter-group" role="tablist" aria-label="Filtruj sloty">
              <button
                type="button"
                role="tab"
                aria-selected={filter === 'ALL'}
                className="vf-filter-btn tabular-nums"
                data-active={filter === 'ALL'}
                onClick={() => setFilter('ALL')}
              >
                Wszystkie ({slots.length})
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={filter === 'ACTIVE_LOADS'}
                className="vf-filter-btn tabular-nums"
                data-active={filter === 'ACTIVE_LOADS'}
                onClick={() => setFilter('ACTIVE_LOADS')}
              >
                Urządzenia / EV ({counts.activeLoads})
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={filter === 'PEAK'}
                className="vf-filter-btn tabular-nums"
                data-active={filter === 'PEAK'}
                onClick={() => setFilter('PEAK')}
              >
                Szczyt PSE ({counts.peak})
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={filter === 'NEGATIVE_COST'}
                className="vf-filter-btn tabular-nums"
                data-active={filter === 'NEGATIVE_COST'}
                onClick={() => setFilter('NEGATIVE_COST')}
              >
                Koszt ≤ 0 zł ({counts.negativeCost})
              </button>
            </div>
          )}

          <button
            type="button"
            className="vf-btn"
            style={{ height: 32, padding: '0 12px', fontSize: 12 }}
            aria-expanded={expanded}
            onClick={() => setExpanded((prev) => !prev)}
          >
            {expanded ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
            {expanded ? 'Zwiń' : 'Rozwiń'}
          </button>
        </div>
      </div>

      {expanded && (
        <div className="vf-table-wrap vf-table-scroll">
          <table className="vf-table">
            <thead>
              <tr>
                <th>Godzina</th>
                <th>Status PSE</th>
                <th>PV (kWh)</th>
                <th>Zużycie (kWh)</th>
                <th>EV (kWh)</th>
                {hasBattery && <th>Bateria SoC</th>}
                <th>Sieć pob. / eksp.</th>
                <th>Koszt (PLN)</th>
                <th>Aktywne urządzenia</th>
              </tr>
            </thead>
            <tbody>
              {filteredSlots.length === 0 ? (
                <tr>
                  <td
                    colSpan={hasBattery ? 9 : 8}
                    style={{ textAlign: 'center', color: 'var(--text-secondary)', padding: 24 }}
                  >
                    Brak slotów spełniających wybrany filtr.
                  </td>
                </tr>
              ) : (
                filteredSlots.map((slot) => {
                  const badge = statusBadge(slot.gridLoadStatus);
                  const totalLoad = slot.baseLoadKwh + slot.appliancesLoadKwh + slot.evChargeKwh;
                  return (
                    <tr key={slot.slotIndex}>
                      <td className="tabular-nums" style={{ whiteSpace: 'nowrap', fontWeight: 500 }}>
                        {slot.startTime} – {slot.endTime}
                      </td>
                      <td>
                        <span className={`vf-badge ${badge.className}`}>{badge.label}</span>
                      </td>
                      <td
                        className="tabular-nums"
                        style={{
                          color:
                            slot.pvProductionKwh > 0
                              ? 'var(--accent-emerald)'
                              : 'var(--text-muted)',
                        }}
                      >
                        {fmt(slot.pvProductionKwh, 3)}
                      </td>
                      <td className="tabular-nums">{fmt(totalLoad, 3)}</td>
                      <td
                        className="tabular-nums"
                        style={{
                          color: slot.evChargeKwh > 0 ? 'var(--accent-cyan)' : 'var(--text-muted)',
                        }}
                      >
                        {fmt(slot.evChargeKwh, 3)}
                      </td>
                      {hasBattery && (
                        <td className="tabular-nums">
                          {slot.batterySocPercent !== null
                            ? `${fmt(slot.batterySocPercent, 1)}%`
                            : '—'}
                        </td>
                      )}
                      <td className="tabular-nums" style={{ whiteSpace: 'nowrap' }}>
                        <span
                          style={{
                            color:
                              slot.gridImportKwh > 0
                                ? 'var(--accent-primary)'
                                : 'var(--text-muted)',
                          }}
                        >
                          +{fmt(slot.gridImportKwh, 3)}
                        </span>
                        <span style={{ color: 'var(--text-muted)', margin: '0 4px' }}>/</span>
                        <span
                          style={{
                            color:
                              slot.gridExportKwh > 0 ? 'var(--accent-cyan)' : 'var(--text-muted)',
                          }}
                        >
                          -{fmt(slot.gridExportKwh, 3)}
                        </span>
                      </td>
                      <td
                        className="tabular-nums"
                        style={{
                          fontWeight: 600,
                          color:
                            slot.netCostPln <= 0 ? 'var(--accent-emerald)' : 'var(--text-primary)',
                        }}
                      >
                        {fmt(slot.netCostPln, 2)}
                      </td>
                      <td>
                        {slot.activeAppliances.length === 0 ? (
                          <span style={{ color: 'var(--text-muted)' }}>—</span>
                        ) : (
                          <div className="vf-appliance-list">
                            {slot.activeAppliances.map((name) => (
                              <span
                                key={name}
                                className="vf-badge vf-badge-primary"
                                style={{ padding: '2px 8px', fontSize: 11 }}
                              >
                                {name}
                              </span>
                            ))}
                          </div>
                        )}
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
