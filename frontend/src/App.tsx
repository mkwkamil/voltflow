import { useCallback, useEffect, useState } from 'react';
import { listProfiles } from './api/client';
import type { ProfileResponse } from './api/types';
import { ErrorBanner } from './components/ErrorBanner';
import { Layout } from './components/Layout';
import type { NavTab, ThemeMode } from './components/Layout';
import { LoadingState } from './components/LoadingState';
import { ToastProvider } from './components/ToastProvider';
import { CompareScenariosPage } from './features/compare/CompareScenariosPage';
import { DashboardPage } from './features/dashboard/DashboardPage';
import { HistoryStatsPage } from './features/history/HistoryStatsPage';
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

  const handleProfileDeleted = useCallback((deletedId: string) => {
    setProfiles((prev) => {
      const remaining = prev.filter((p) => p.id !== deletedId);
      setActiveProfileId((current) =>
        current === deletedId ? (remaining[0]?.id ?? null) : current,
      );
      return remaining;
    });
  }, []);

  const toggleTheme = () => {
    setTheme((prev) => (prev === 'dark' ? 'light' : 'dark'));
  };

  return (
    <ToastProvider>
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
            <CompareScenariosPage
              activeProfile={activeProfile}
              selectedDate={selectedDate}
              onNavigateToProfiles={() => setActiveTab('profiles')}
            />
          )}

          {activeTab === 'history' && (
            <HistoryStatsPage
              activeProfile={activeProfile}
              onNavigateToDashboard={() => setActiveTab('dashboard')}
              onNavigateToProfiles={() => setActiveTab('profiles')}
            />
          )}

          {activeTab === 'profiles' && (
            <ProfilesPage
              profiles={profiles}
              activeProfileId={activeProfileId}
              onSelectProfile={setActiveProfileId}
              onProfileSaved={handleProfileSaved}
              onProfileDeleted={handleProfileDeleted}
            />
          )}
        </>
      )}
      </Layout>
    </ToastProvider>
  );
}
