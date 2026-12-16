import { useEffect, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import {
  Check,
  ChevronDown,
  GitCompareArrows,
  History,
  Home,
  LayoutDashboard,
  Moon,
  Plus,
  Sun,
  TrendingUp,
} from 'lucide-react';
import type { ProfileResponse } from '../api/types';
import { DatePicker } from './DatePicker';

export type NavTab = 'dashboard' | 'market' | 'compare' | 'history' | 'profiles';
export type ThemeMode = 'dark' | 'light';

interface LayoutProps {
  activeTab: NavTab;
  onTabChange: (tab: NavTab) => void;
  theme: ThemeMode;
  onToggleTheme: () => void;
  selectedDate: string;
  onDateChange: (date: string) => void;
  profiles: ProfileResponse[];
  activeProfile: ProfileResponse | null;
  onSelectProfile: (profileId: string) => void;
  children: ReactNode;
}

const NAV_ITEMS: Array<{ id: NavTab; label: string; icon: typeof LayoutDashboard }> = [
  { id: 'dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { id: 'market', label: 'Rynek PSE', icon: TrendingUp },
  { id: 'compare', label: 'Porównywarka', icon: GitCompareArrows },
  { id: 'history', label: 'Historia', icon: History },
  { id: 'profiles', label: 'Profil domu', icon: Home },
];

function formatProfileSubtitle(profile: ProfileResponse): string {
  const parts: string[] = [];
  if (profile.pvInstallation) {
    parts.push(`PV ${profile.pvInstallation.peakPowerKwp} kWp`);
  }
  if (profile.energyStorage) {
    parts.push(`${profile.energyStorage.capacityKwh} kWh`);
  }
  parts.push(profile.distributionTariff.name);
  return parts.join(' · ');
}

export function Layout({
  activeTab,
  onTabChange,
  theme,
  onToggleTheme,
  selectedDate,
  onDateChange,
  profiles,
  activeProfile,
  onSelectProfile,
  children,
}: LayoutProps) {
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!menuOpen) {
      return;
    }
    function handleOutsideClick(event: MouseEvent) {
      if (menuRef.current && !menuRef.current.contains(event.target as Node)) {
        setMenuOpen(false);
      }
    }
    document.addEventListener('mousedown', handleOutsideClick);
    return () => document.removeEventListener('mousedown', handleOutsideClick);
  }, [menuOpen]);

  return (
    <div className="vf-shell">
      <header className="vf-navbar">
        <div className="vf-navbar-inner">
          {/* Left: Brand */}
          <button
            type="button"
            className="vf-brand"
            onClick={() => onTabChange('dashboard')}
          >
            <span className="vf-brand-mark" aria-hidden="true">
              <svg width="17" height="17" viewBox="0 0 24 24" fill="none">
                <path
                  d="M13.6 2.5L4.8 13.4H11.5L10.4 21.5L19.2 10.6H12.5L13.6 2.5Z"
                  fill="currentColor"
                />
              </svg>
            </span>
            <span className="vf-brand-name">
              Volt<span>Flow</span>
            </span>
          </button>

          {/* Center: MarineX-style Floating Capsule Nav */}
          <nav className="vf-nav-pills" aria-label="Główna nawigacja">
            {NAV_ITEMS.map((item) => {
              const Icon = item.icon;
              const isActive = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  className="vf-nav-btn"
                  aria-current={isActive ? 'page' : undefined}
                  aria-label={item.label}
                  title={item.label}
                  onClick={() => onTabChange(item.id)}
                >
                  <Icon size={16} className="vf-nav-icon" />
                  {isActive && <span>{item.label}</span>}
                </button>
              );
            })}
          </nav>

          {/* Right: Theme toggle + Date + Active Profile Pill */}
          <div className="vf-nav-actions">
            <button
              type="button"
              className="vf-icon-btn"
              onClick={onToggleTheme}
              title={theme === 'dark' ? 'Przełącz na jasny motyw' : 'Przełącz na ciemny motyw'}
              aria-label={theme === 'dark' ? 'Przełącz na jasny motyw' : 'Przełącz na ciemny motyw'}
            >
              {theme === 'dark' ? <Sun size={17} /> : <Moon size={17} />}
            </button>

            <DatePicker value={selectedDate} onChange={onDateChange} />

            <div className="vf-profile-wrapper" ref={menuRef}>
              <button
                type="button"
                className="vf-profile-pill"
                aria-expanded={menuOpen}
                aria-haspopup="menu"
                onClick={() => setMenuOpen((prev) => !prev)}
              >
                <span className="vf-profile-avatar" aria-hidden="true">
                  <Home size={15} />
                </span>
                <span className="vf-profile-meta">
                  <span className="vf-profile-name">
                    {activeProfile ? activeProfile.name : 'Brak profilu'}
                  </span>
                  <span className="vf-profile-sub">
                    {activeProfile ? formatProfileSubtitle(activeProfile) : 'Utwórz profil domu'}
                  </span>
                </span>
                <ChevronDown size={14} style={{ color: 'var(--text-secondary)' }} />
              </button>

              {menuOpen && (
                <div className="vf-dropdown" role="menu">
                  {profiles.length === 0 ? (
                    <div
                      style={{
                        padding: '8px 10px',
                        fontSize: 12.5,
                        color: 'var(--text-secondary)',
                      }}
                    >
                      Nie masz jeszcze zapisanych profili domu.
                    </div>
                  ) : (
                    profiles.map((profile) => {
                      const selected = activeProfile?.id === profile.id;
                      return (
                        <button
                          key={profile.id}
                          type="button"
                          role="menuitem"
                          className="vf-dropdown-item"
                          data-active={selected}
                          onClick={() => {
                            onSelectProfile(profile.id);
                            setMenuOpen(false);
                          }}
                        >
                          <div style={{ display: 'flex', flexDirection: 'column', minWidth: 0 }}>
                            <span style={{ fontWeight: 600, fontSize: 13 }}>{profile.name}</span>
                            <span style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
                              {formatProfileSubtitle(profile)}
                            </span>
                          </div>
                          {selected && <Check size={15} />}
                        </button>
                      );
                    })
                  )}
                  <div className="vf-dropdown-divider" />
                  <button
                    type="button"
                    role="menuitem"
                    className="vf-dropdown-item"
                    onClick={() => {
                      onTabChange('profiles');
                      setMenuOpen(false);
                    }}
                  >
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8, fontSize: 13 }}>
                      <Plus size={15} />
                      Zarządzaj profilami domu
                    </span>
                  </button>
                </div>
              )}
            </div>
          </div>
        </div>
      </header>

      <main className="vf-main">{children}</main>
    </div>
  );
}
