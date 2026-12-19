import { useCallback, useEffect, useState } from 'react';
import { Activity, BatteryCharging, Calendar, Cpu, SlidersHorizontal, Zap } from 'lucide-react';
import { listProfiles } from './api/client';
import type { ProfileResponse } from './api/types';
import { ErrorBanner } from './components/ErrorBanner';
import { Layout } from './components/Layout';
import type { NavTab, ThemeMode } from './components/Layout';
import { LoadingState } from './components/LoadingState';
import { DashboardPage } from './features/dashboard/DashboardPage';
import { MarketPricesPage } from './features/market/MarketPricesPage';
import { ProfilesPage } from './features/profiles/ProfilesPage';

const THEME_STORAGE_KEY = 'voltflow-theme';

function getInitialTheme(): ThemeMode {
  const stored = window.localStorage.getItem(THEME_STORAGE_KEY);
  if (stored === 'light' || stored === 'dark') {
    return stored;
  }
  return 'dark';
}

function getTodayIsoDate(): string {
  const now = new Date();
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

interface PlaceholderViewProps {
  title: string;
  subtitle: string;
  pathBadge: string;
  activeProfile: ProfileResponse | null;
  selectedDate: string;
}

function PlaceholderView({
  title,
  subtitle,
  pathBadge,
  activeProfile,
  selectedDate,
}: PlaceholderViewProps) {
  return (
    <>
      <div className="vf-page-header">
        <div>
          <h1 className="vf-page-title">{title}</h1>
          <p className="vf-page-subtitle">{subtitle}</p>
        </div>
        <span className="vf-badge vf-badge-primary">{pathBadge}</span>
      </div>

      <section className="vf-bento-grid">
        <div className="vf-card">
          <div className="vf-card-header">
            <h2 className="vf-card-title">
              <Zap size={15} />
              Aktywny profil domu
            </h2>
            <span className={`vf-badge ${activeProfile ? 'vf-badge-emerald' : 'vf-badge-amber'}`}>
              {activeProfile ? 'Połączono' : 'Brak'}
            </span>
          </div>
          <div className="vf-kpi-value" style={{ fontSize: 20 }}>
            {activeProfile ? activeProfile.name : 'Utwórz pierwszy profil'}
          </div>
        </div>

        <div className="vf-card">
          <div className="vf-card-header">
            <h2 className="vf-card-title">
              <Calendar size={15} />
              Wybrana doba
            </h2>
            <span className="vf-badge vf-badge-cyan">96 slotów · 15 min</span>
          </div>
          <div className="vf-kpi-value tabular-nums" style={{ fontSize: 22 }}>
            {selectedDate}
          </div>
        </div>

        <div className="vf-card">
          <div className="vf-card-header">
            <h2 className="vf-card-title">
              <BatteryCharging size={15} />
              Status modułu
            </h2>
            <span className="vf-badge vf-badge-primary">Gotowy na implementację</span>
          </div>
          <p style={{ margin: 0, color: 'var(--text-secondary)', fontSize: 13 }}>
            Ten widok zostanie podpięty w ramach <strong>{pathBadge}</strong> zgodnie z{' '}
            <code>TODO_stage4.md</code>.
          </p>
        </div>
      </section>
    </>
  );
}

export default function App() {
  const [theme, setTheme] = useState<ThemeMode>(getInitialTheme);
  const [activeTab, setActiveTab] = useState<NavTab>('dashboard');
  const [selectedDate, setSelectedDate] = useState<string>(getTodayIsoDate);

  const [profiles, setProfiles] = useState<ProfileResponse[]>([]);
  const [activeProfileId, setActiveProfileId] = useState<string | null>(null);
  const [loadingProfiles, setLoadingProfiles] = useState<boolean>(true);
  const [profilesError, setProfilesError] = useState<unknown>(null);

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    window.localStorage.setItem(THEME_STORAGE_KEY, theme);
  }, [theme]);

  const loadProfiles = useCallback(async () => {
    setLoadingProfiles(true);
    setProfilesError(null);
    try {
      const data = await listProfiles();
      setProfiles(data);
      setActiveProfileId((current) => {
        if (current && data.some((p) => p.id === current)) {
          return current;
        }
        return data[0]?.id ?? null;
      });
    } catch (err) {
      setProfilesError(err);
    } finally {
      setLoadingProfiles(false);
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    listProfiles()
      .then((data) => {
        if (cancelled) return;
        setProfiles(data);
        setActiveProfileId((current) => {
          if (current && data.some((p) => p.id === current)) {
            return current;
          }
          return data[0]?.id ?? null;
        });
      })
      .catch((err) => {
        if (!cancelled) {
          setProfilesError(err);
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoadingProfiles(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, []);

  const activeProfile = profiles.find((p) => p.id === activeProfileId) ?? null;

  const handleProfileSaved = useCallback((saved: ProfileResponse) => {
    setProfiles((prev) => {
      const exists = prev.some((p) => p.id === saved.id);
      if (exists) {
        return prev.map((p) => (p.id === saved.id ? saved : p));
      }
      return [...prev, saved];
    });
    setActiveProfileId(saved.id);
  }, []);

  const toggleTheme = () => {
    setTheme((prev) => (prev === 'dark' ? 'light' : 'dark'));
  };

  return (
    <Layout
      activeTab={activeTab}
      onTabChange={setActiveTab}
      theme={theme}
      onToggleTheme={toggleTheme}
      selectedDate={selectedDate}
      onDateChange={setSelectedDate}
      profiles={profiles}
      activeProfile={activeProfile}
      onSelectProfile={setActiveProfileId}
    >
      {profilesError !== null && (
        <ErrorBanner
          error={profilesError}
          onRetry={() => void loadProfiles()}
          onDismiss={() => setProfilesError(null)}
        />
      )}

      {loadingProfiles && profiles.length === 0 ? (
        <LoadingState message="Łączenie z backendem VoltFlow i pobieranie profili domu..." />
      ) : (
        <>
          {activeTab === 'dashboard' && (
            <DashboardPage
              activeProfile={activeProfile}
              selectedDate={selectedDate}
              onNavigateToProfiles={() => setActiveTab('profiles')}
            />
          )}

          {activeTab === 'market' && (
            <MarketPricesPage activeProfile={activeProfile} selectedDate={selectedDate} />
          )}

          {activeTab === 'compare' && (
            <PlaceholderView
              title="Porównywarka scenariuszy"
              subtitle="Zestawienie kosztów i autokonsumpcji (np. z magazynem energii vs bez magazynu lub różne tryby)."
              pathBadge="Ścieżka B · feature/frontend-profiles-analytics"
              activeProfile={activeProfile}
              selectedDate={selectedDate}
            />
          )}

          {activeTab === 'history' && (
            <PlaceholderView
              title="Historia i statystyki"
              subtitle="Zapisane harmonogramy z PostgreSQL oraz metryki średnia, mediana, min i max dla wybranego okresu."
              pathBadge="Ścieżka B · feature/frontend-profiles-analytics"
              activeProfile={activeProfile}
              selectedDate={selectedDate}
            />
          )}

          {activeTab === 'profiles' && (
            <ProfilesPage
              profiles={profiles}
              activeProfileId={activeProfileId}
              onSelectProfile={setActiveProfileId}
              onProfileSaved={handleProfileSaved}
            />
          )}

          <div
            className="vf-card"
            style={{
              display: 'flex',
              flexWrap: 'wrap',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: 12,
            }}
          >
            <div style={{ display: 'inline-flex', alignItems: 'center', gap: 10, color: 'var(--text-secondary)', fontSize: 13 }}>
              <Cpu size={16} style={{ color: 'var(--accent-primary)' }} />
              <span>Fundament UI gotowy — design system (Dark / Light) + klient REST <code>/api/v1</code>.</span>
            </div>
            <div style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
              <span className="vf-badge vf-badge-emerald">
                <Activity size={12} />
                PSE · Open-Meteo · NBP
              </span>
              <span className="vf-badge vf-badge-amber">
                <SlidersHorizontal size={12} />
                Motyw: {theme === 'dark' ? 'Dark' : 'Light'}
              </span>
            </div>
          </div>
        </>
      )}
    </Layout>
  );
}
