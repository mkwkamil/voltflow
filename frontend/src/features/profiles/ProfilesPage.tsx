import { useState } from 'react';
import { Home, Loader2, Plus, Trash2 } from 'lucide-react';
import { deleteProfile } from '../../api/client';
import type { ProfileResponse } from '../../api/types';
import { ErrorBanner } from '../../components/ErrorBanner';
import { useToast } from '../../components/toastContext';
import { ProfileForm } from './ProfileForm';
import './profiles.css';

interface ProfilesPageProps {
  profiles: ProfileResponse[];
  activeProfileId: string | null;
  onSelectProfile: (profileId: string) => void;
  onProfileSaved: (saved: ProfileResponse) => void;
  onProfileDeleted: (deletedId: string) => void;
}

export function ProfilesPage({
  profiles,
  activeProfileId,
  onSelectProfile,
  onProfileSaved,
  onProfileDeleted,
}: ProfilesPageProps) {
  const { showToast } = useToast();
  const [creatingNew, setCreatingNew] = useState(profiles.length === 0);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);
  const [deleteError, setDeleteError] = useState<unknown>(null);

  const selectedProfile = creatingNew
    ? null
    : profiles.find((p) => p.id === activeProfileId) ?? profiles[0] ?? null;

  const formKey = creatingNew ? 'new' : (selectedProfile?.id ?? 'new');

  const handleConfirmDelete = async (profile: ProfileResponse) => {
    setDeletingId(profile.id);
    setDeleteError(null);
    try {
      await deleteProfile(profile.id);
      setConfirmDeleteId(null);
      if (profiles.length <= 1) {
        setCreatingNew(true);
      }
      showToast(`Usunięto profil „${profile.name}”.`);
      onProfileDeleted(profile.id);
    } catch (err) {
      setDeleteError(err);
    } finally {
      setDeletingId(null);
    }
  };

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
            setConfirmDeleteId(null);
            setCreatingNew(true);
          }}
        >
          <Plus size={15} />
          Nowy profil
        </button>
      </div>

      {deleteError !== null && (
        <ErrorBanner error={deleteError} onDismiss={() => setDeleteError(null)} />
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
                const isConfirming = confirmDeleteId === p.id;
                const isDeleting = deletingId === p.id;

                return (
                  <div key={p.id} className="vf-profile-item" data-active={isActive}>
                    <div className="vf-profile-item-top">
                      <button
                        type="button"
                        className="vf-profile-select-btn"
                        onClick={() => {
                          setConfirmDeleteId(null);
                          setCreatingNew(false);
                          onSelectProfile(p.id);
                        }}
                      >
                        <span className="vf-profile-item-title">{p.name}</span>
                        <span className="vf-profile-item-meta tabular-nums">
                          Baza {p.baseLoadKw} kW · {p.distributionTariff.name} · VAT{' '}
                          {Math.round(p.vatRate * 100)}%
                        </span>
                      </button>

                      <div className="vf-profile-actions">
                        {isConfirming ? (
                          <>
                            <button
                              type="button"
                              className="vf-confirm-delete-btn"
                              disabled={isDeleting}
                              onClick={() => void handleConfirmDelete(p)}
                            >
                              {isDeleting && <Loader2 size={11} className="vf-spinner" />}
                              Usuń
                            </button>
                            <button
                              type="button"
                              className="vf-cancel-delete-btn"
                              disabled={isDeleting}
                              onClick={() => setConfirmDeleteId(null)}
                            >
                              Anuluj
                            </button>
                          </>
                        ) : (
                          <button
                            type="button"
                            className="vf-delete-btn"
                            title={`Usuń profil ${p.name}`}
                            aria-label={`Usuń profil ${p.name}`}
                            onClick={() => setConfirmDeleteId(p.id)}
                          >
                            <Trash2 size={14} />
                          </button>
                        )}
                      </div>
                    </div>

                    <div className="vf-profile-tags">
                      {p.pvInstallation && (
                        <span className="vf-badge vf-badge-emerald vf-profile-tag">
                          PV {p.pvInstallation.peakPowerKwp} kWp
                        </span>
                      )}
                      {p.energyStorage && (
                        <span className="vf-badge vf-badge-amber vf-profile-tag">
                          {p.energyStorage.capacityKwh} kWh
                        </span>
                      )}
                      {p.evCharger && (
                        <span className="vf-badge vf-badge-cyan vf-profile-tag">
                          EV {p.evCharger.maxPowerKw} kW
                        </span>
                      )}
                      {p.appliances.length > 0 && (
                        <span className="vf-badge vf-badge-primary vf-profile-tag">
                          {p.appliances.length} urz.
                        </span>
                      )}
                    </div>
                  </div>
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
            showToast(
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
