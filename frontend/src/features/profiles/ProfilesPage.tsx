import { useState } from 'react';
import { CheckCircle2, Home, Plus, X } from 'lucide-react';
import type { ProfileResponse } from '../../api/types';
import { ProfileForm } from './ProfileForm';
import './profiles.css';

interface ProfilesPageProps {
  profiles: ProfileResponse[];
  activeProfileId: string | null;
  onSelectProfile: (profileId: string) => void;
  onProfileSaved: (saved: ProfileResponse) => void;
}

export function ProfilesPage({
  profiles,
  activeProfileId,
  onSelectProfile,
  onProfileSaved,
}: ProfilesPageProps) {
  const [creatingNew, setCreatingNew] = useState(profiles.length === 0);
  const [savedBanner, setSavedBanner] = useState<string | null>(null);

  const selectedProfile = creatingNew
    ? null
    : profiles.find((p) => p.id === activeProfileId) ?? profiles[0] ?? null;

  const formKey = creatingNew ? 'new' : (selectedProfile?.id ?? 'new');

  return (
    <>
      <div className="vf-page-header">
        <div>
          <h1 className="vf-page-title">Konfigurator profilu domu</h1>
          <p className="vf-page-subtitle">
            Zarządzaj instalacją PV, magazynem energii, ładowarką EV, urządzeniami oraz taryfą
            dystrybucyjną.
          </p>
        </div>

        <button
          type="button"
          className="vf-btn vf-btn-primary"
          onClick={() => {
            setSavedBanner(null);
            setCreatingNew(true);
          }}
        >
          <Plus size={15} />
          Nowy profil
        </button>
      </div>

      {savedBanner && (
        <div
          className="vf-card"
          role="status"
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 12,
            padding: '12px 16px',
            borderColor: 'var(--accent-emerald-border)',
            backgroundColor: 'var(--accent-emerald-soft)',
            color: 'var(--accent-emerald)',
            fontSize: 13,
            fontWeight: 500,
          }}
        >
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: 10 }}>
            <CheckCircle2 size={16} />
            <span>{savedBanner}</span>
          </span>
          <button
            type="button"
            className="vf-icon-btn"
            style={{ width: 28, height: 28, background: 'transparent', borderColor: 'transparent', color: 'var(--accent-emerald)' }}
            aria-label="Zamknij komunikat"
            onClick={() => setSavedBanner(null)}
          >
            <X size={15} />
          </button>
        </div>
      )}

      <div className="vf-profiles-layout">
        {/* Left: Saved profiles list */}
        <aside className="vf-card vf-profile-sidebar" aria-label="Zapisane profile domu">
          <div className="vf-card-header" style={{ marginBottom: 0 }}>
            <h2 className="vf-card-title" style={{ color: 'var(--text-primary)', fontWeight: 600 }}>
              <Home size={15} style={{ color: 'var(--accent-primary)' }} />
              Zapisane profile
            </h2>
            <span className="vf-badge vf-badge-primary tabular-nums">{profiles.length}</span>
          </div>

          {profiles.length === 0 ? (
            <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)' }}>
              Nie masz jeszcze żadnego profilu domu. Wypełnij formularz obok, aby utworzyć pierwszy.
            </p>
          ) : (
            <div className="vf-profile-list">
              {profiles.map((p) => {
                const isActive = !creatingNew && selectedProfile?.id === p.id;
                return (
                  <button
                    key={p.id}
                    type="button"
                    className="vf-profile-item"
                    data-active={isActive}
                    onClick={() => {
                      setSavedBanner(null);
                      setCreatingNew(false);
                      onSelectProfile(p.id);
                    }}
                  >
                    <span className="vf-profile-item-title">{p.name}</span>
                    <span className="vf-profile-item-meta tabular-nums">
                      Baza {p.baseLoadKw} kW · {p.distributionTariff.name} · VAT{' '}
                      {Math.round(p.vatRate * 100)}%
                    </span>
                    <div className="vf-profile-tags">
                      {p.pvInstallation && (
                        <span className="vf-badge vf-badge-emerald" style={{ padding: '1px 7px', fontSize: 10.5 }}>
                          PV {p.pvInstallation.peakPowerKwp} kWp
                        </span>
                      )}
                      {p.energyStorage && (
                        <span className="vf-badge vf-badge-amber" style={{ padding: '1px 7px', fontSize: 10.5 }}>
                          {p.energyStorage.capacityKwh} kWh
                        </span>
                      )}
                      {p.evCharger && (
                        <span className="vf-badge vf-badge-cyan" style={{ padding: '1px 7px', fontSize: 10.5 }}>
                          EV {p.evCharger.maxPowerKw} kW
                        </span>
                      )}
                      {p.appliances.length > 0 && (
                        <span className="vf-badge vf-badge-primary" style={{ padding: '1px 7px', fontSize: 10.5 }}>
                          {p.appliances.length} urz.
                        </span>
                      )}
                    </div>
                  </button>
                );
              })}
            </div>
          )}
        </aside>

        {/* Right: Create/Edit Profile Form */}
        <ProfileForm
          key={formKey}
          profile={selectedProfile}
          onSaved={(saved, isNew) => {
            setCreatingNew(false);
            setSavedBanner(
              isNew
                ? `Utworzono nowy profil „${saved.name}”.`
                : `Zaktualizowano profil „${saved.name}”.`,
            );
            onProfileSaved(saved);
            window.scrollTo({ top: 0, behavior: 'smooth' });
          }}
        />
      </div>
    </>
  );
}
