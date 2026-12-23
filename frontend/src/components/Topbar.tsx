import type { FaultMode } from '../types';
import type { NavTab } from './Sidebar';
import { IconMoon, IconRefresh, IconSearch, IconSun } from './Icons';

interface TopbarProps {
  activeTab: NavTab;
  searchQuery: string;
  onSearchChange: (q: string) => void;
  theme: 'light' | 'dark';
  onToggleTheme: () => void;
  faultMode: FaultMode;
  onRefresh: () => void;
}

const TAB_TITLES: Record<NavTab, string> = {
  overview: 'Live Overview',
  simulator: 'Order Simulator',
  chaos: 'Chaos & DLQ Console'
};

export function Topbar({
  activeTab,
  searchQuery,
  onSearchChange,
  theme,
  onToggleTheme,
  faultMode,
  onRefresh
}: TopbarProps) {
  return (
    <header className="topbar">
      <div className="topbar-left">
        <div className="breadcrumb">
          <span>OrderFlow</span>
          <span>/</span>
          <strong>{TAB_TITLES[activeTab]}</strong>
        </div>
      </div>

      <div className="topbar-actions">
        <div className="search-box">
          <span className="search-icon"><IconSearch size={14} /></span>
          <input
            type="search"
            className="search-input"
            placeholder="Filter by trace, order, SKU..."
            value={searchQuery}
            onChange={(e) => onSearchChange(e.target.value)}
            aria-label="Global search filter"
          />
        </div>

        <span className={`fault-indicator ${faultMode.toLowerCase()}`}>
          {faultMode}
        </span>

        <button
          type="button"
          className="icon-btn"
          onClick={onRefresh}
          title="Refresh metrics now"
          aria-label="Refresh metrics now"
        >
          <IconRefresh size={15} />
        </button>

        <button
          type="button"
          className="icon-btn"
          onClick={onToggleTheme}
          title={`Switch to ${theme === 'light' ? 'dark' : 'light'} mode`}
          aria-label={`Switch to ${theme === 'light' ? 'dark' : 'light'} mode`}
        >
          {theme === 'light' ? <IconMoon size={15} /> : <IconSun size={15} />}
        </button>
      </div>
    </header>
  );
}
