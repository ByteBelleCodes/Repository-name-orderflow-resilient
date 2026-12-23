import type { DashboardMetrics, PaymentMetrics } from '../types';
import {
  BrandLogoMark,
  IconActivity,
  IconChevronLeft,
  IconChevronRight,
  IconShield,
  IconZap
} from './Icons';

export type NavTab = 'overview' | 'simulator' | 'chaos';

interface SidebarProps {
  activeTab: NavTab;
  onSelectTab: (tab: NavTab) => void;
  collapsed: boolean;
  onToggleCollapse: () => void;
  autoRefresh: boolean;
  onToggleAutoRefresh: () => void;
  hasError: boolean;
  metrics: DashboardMetrics;
  paymentMetrics: PaymentMetrics;
}

export function Sidebar({
  activeTab,
  onSelectTab,
  collapsed,
  onToggleCollapse,
  autoRefresh,
  onToggleAutoRefresh,
  hasError,
  metrics,
  paymentMetrics
}: SidebarProps) {
  return (
    <aside className={`sidebar ${collapsed ? 'collapsed' : ''}`}>
      <div className="sidebar-brand">
        <div className="brand-mark-wrap">
          <div className="brand-logo">
            <BrandLogoMark size={18} />
          </div>
          <div className="brand-copy">
            <div className="brand-name">OrderFlow</div>
            <div className="brand-tag">resilient-v2</div>
          </div>
        </div>
        <button
          type="button"
          className="sidebar-collapse-btn"
          onClick={onToggleCollapse}
          title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
        >
          {collapsed ? <IconChevronRight size={14} /> : <IconChevronLeft size={14} />}
        </button>
      </div>

      <nav className="sidebar-nav" aria-label="Primary navigation">
        <div className="nav-section-title">Platform</div>
        <button
          type="button"
          className={`nav-item ${activeTab === 'overview' ? 'active' : ''}`}
          onClick={() => onSelectTab('overview')}
          title="Live Overview"
        >
          <span className="nav-icon"><IconActivity size={16} /></span>
          <span className="nav-label">Live Overview</span>
        </button>

        <button
          type="button"
          className={`nav-item ${activeTab === 'simulator' ? 'active' : ''}`}
          onClick={() => onSelectTab('simulator')}
          title="Order Simulator"
        >
          <span className="nav-icon"><IconZap size={16} /></span>
          <span className="nav-label">Order Simulator</span>
        </button>

        <button
          type="button"
          className={`nav-item ${activeTab === 'chaos' ? 'active' : ''}`}
          onClick={() => onSelectTab('chaos')}
          title="Chaos & DLQ Console"
        >
          <span className="nav-icon"><IconShield size={16} /></span>
          <span className="nav-label">Chaos &amp; DLQ</span>
          {paymentMetrics.dlqOpenCount > 0 && (
            <span className="nav-badge">{paymentMetrics.dlqOpenCount}</span>
          )}
        </button>
      </nav>

      <div className="sidebar-footer">
        {collapsed ? (
          <div className="sidebar-collapsed-pulse" title={hasError ? 'Backend degraded' : autoRefresh ? 'Live 3s polling' : 'Polling paused'}>
            <span className={`pulse-dot ${hasError ? 'error' : !autoRefresh ? 'paused' : ''}`} />
          </div>
        ) : (
          <div className="health-card sidebar-footer-expanded">
            <div className="health-row">
              <span className="pulse-label">
                <span className={`pulse-dot ${hasError ? 'error' : !autoRefresh ? 'paused' : ''}`} />
                {hasError ? 'Degraded' : autoRefresh ? 'System Live' : 'Paused'}
              </span>
              <button
                type="button"
                className="poll-toggle"
                onClick={onToggleAutoRefresh}
              >
                {autoRefresh ? 'Live 3s' : 'Paused'}
              </button>
            </div>
            <div className="mini-stats-grid">
              <div className="mini-stat">
                <div className="mini-stat-label">Orders</div>
                <div className="mini-stat-val">{metrics.totalOrders}</div>
              </div>
              <div className="mini-stat">
                <div className="mini-stat-label">DLQ Open</div>
                <div className="mini-stat-val" style={{ color: paymentMetrics.dlqOpenCount > 0 ? '#fda4af' : '#34d399' }}>
                  {paymentMetrics.dlqOpenCount}
                </div>
              </div>
            </div>
          </div>
        )}
      </div>
    </aside>
  );
}
