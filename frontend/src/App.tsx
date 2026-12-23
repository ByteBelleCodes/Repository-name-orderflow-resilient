import { useCallback, useEffect, useRef, useState } from 'react';
import {
  cancelOrder,
  getDashboardMetrics,
  getDlqRecords,
  getFaultMode,
  getOrders,
  getPaymentMetrics,
  replayAllDlq,
  replayDlqRecord,
  setFaultMode
} from './api/client';
import type {
  DashboardMetrics,
  DlqRecord,
  FaultMode,
  FaultModeStatus,
  OrderRecord,
  PaymentMetrics
} from './types';
import { Sidebar, type NavTab } from './components/Sidebar';
import { Topbar } from './components/Topbar';
import { OverviewTab } from './components/OverviewTab';
import { SimulatorTab } from './components/SimulatorTab';
import { ChaosTab } from './components/ChaosTab';
import { OrderDrawer } from './components/OrderDrawer';
import { ToastContainer, type ToastItem } from './components/ToastContainer';
import { IconAlert } from './components/Icons';

const INITIAL_METRICS: DashboardMetrics = {
  totalOrders: 0,
  pendingCount: 0,
  confirmedCount: 0,
  failedCount: 0,
  cancelledCount: 0,
  outboxPendingCount: 0,
  idempotentDuplicatesBlocked: 0,
  rateLimitedRequests: 0
};

const INITIAL_PAYMENT_METRICS: PaymentMetrics = {
  totalProcessed: 0,
  succeededCount: 0,
  failedCount: 0,
  dlqCount: 0,
  dlqOpenCount: 0,
  replayedCount: 0,
  duplicateEventsIgnored: 0
};

const INITIAL_FAULT: FaultModeStatus = {
  mode: 'NORMAL',
  delayMs: 1500,
  description: 'Healthy processing',
  updatedAt: ''
};

export default function App() {
  const [activeTab, setActiveTab] = useState<NavTab>('overview');
  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);
  const [autoRefresh, setAutoRefresh] = useState(true);
  const [searchQuery, setSearchQuery] = useState('');
  const [theme, setTheme] = useState<'light' | 'dark'>(() => {
    try {
      return localStorage.getItem('orderflow-theme') === 'dark' ? 'dark' : 'light';
    } catch {
      return 'light';
    }
  });

  const [orders, setOrders] = useState<OrderRecord[]>([]);
  const [selectedOrder, setSelectedOrder] = useState<OrderRecord | null>(null);
  const [metrics, setMetrics] = useState<DashboardMetrics>(INITIAL_METRICS);
  const [paymentMetrics, setPaymentMetrics] = useState<PaymentMetrics>(INITIAL_PAYMENT_METRICS);
  const [faultStatus, setFaultStatus] = useState<FaultModeStatus>(INITIAL_FAULT);
  const [dlqRecords, setDlqRecords] = useState<DlqRecord[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [toasts, setToasts] = useState<ToastItem[]>([]);
  const toastSeq = useRef(0);

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    try {
      localStorage.setItem('orderflow-theme', theme);
    } catch {
      // ignore storage restrictions
    }
  }, [theme]);

  const addToast = useCallback(
    (variant: ToastItem['variant'], title: string, message: string) => {
      const id = ++toastSeq.current;
      setToasts((prev) => [...prev.slice(-3), { id, variant, title, message }]);
      window.setTimeout(() => {
        setToasts((prev) => prev.filter((t) => t.id !== id));
      }, 3600);
    },
    []
  );

  const loadAll = useCallback(async () => {
    try {
      const [ord, met, pMet, fault, dlq] = await Promise.all([
        getOrders(),
        getDashboardMetrics(),
        getPaymentMetrics(),
        getFaultMode(),
        getDlqRecords()
      ]);
      setOrders(ord);
      setMetrics(met);
      setPaymentMetrics(pMet);
      setFaultStatus(fault);
      setDlqRecords(dlq);
      setSelectedOrder((prev) =>
        prev ? ord.find((o) => o.id === prev.id) ?? prev : null
      );
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to reach backend services');
    }
  }, []);

  useEffect(() => {
    void loadAll();
    if (!autoRefresh) return;
    const timer = window.setInterval(() => {
      void loadAll();
    }, 3000);
    return () => window.clearInterval(timer);
  }, [loadAll, autoRefresh]);

  const handleCopy = useCallback(
    (value: string, label: string) => {
      if (navigator.clipboard) {
        void navigator.clipboard.writeText(value);
      }
      addToast('info', 'Copied to clipboard', `${label}: ${value.slice(0, 24)}`);
    },
    [addToast]
  );

  const handleCancelOrder = async (id: string) => {
    try {
      await cancelOrder(id);
      addToast('info', 'Order Cancelled', `Order ${id.slice(0, 8)} marked as CANCELLED.`);
      await loadAll();
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to cancel order';
      setError(msg);
      addToast('error', 'Cancel Failed', msg);
    }
  };

  const handleSwitchMode = async (mode: FaultMode) => {
    try {
      const updated = await setFaultMode(mode, 1500);
      setFaultStatus(updated);
      setError(null);
      addToast(
        mode === 'NORMAL' ? 'success' : mode === 'POISON_MESSAGE' ? 'error' : 'warning',
        `Fault Mode: ${mode}`,
        updated.description
      );
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to update fault mode';
      setError(msg);
      addToast('error', 'Fault Switch Failed', msg);
    }
  };

  const handleReplayOne = async (id: string) => {
    try {
      const res = await replayDlqRecord(id);
      addToast('success', 'DLQ Message Replayed', res.message);
      await loadAll();
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to replay DLQ record';
      setError(msg);
      addToast('error', 'Replay Failed', msg);
    }
  };

  const handleReplayAll = async () => {
    try {
      const res = await replayAllDlq();
      addToast('success', 'Bulk DLQ Replay', res.message);
      await loadAll();
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to replay DLQ records';
      setError(msg);
      addToast('error', 'Bulk Replay Failed', msg);
    }
  };

  return (
    <div className={`layout ${sidebarCollapsed ? 'sidebar-collapsed' : ''}`}>
      <Sidebar
        activeTab={activeTab}
        onSelectTab={setActiveTab}
        collapsed={sidebarCollapsed}
        onToggleCollapse={() => setSidebarCollapsed((c) => !c)}
        autoRefresh={autoRefresh}
        onToggleAutoRefresh={() => setAutoRefresh((a) => !a)}
        hasError={error !== null}
        metrics={metrics}
        paymentMetrics={paymentMetrics}
      />

      <div className="main-area">
        <Topbar
          activeTab={activeTab}
          searchQuery={searchQuery}
          onSearchChange={setSearchQuery}
          theme={theme}
          onToggleTheme={() => setTheme((t) => (t === 'light' ? 'dark' : 'light'))}
          faultMode={faultStatus.mode}
          onRefresh={() => void loadAll()}
        />

        <main className="content">
          {error && (
            <div className="alert-banner" role="alert">
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                <IconAlert size={16} />
                Backend connectivity warning: {error}
              </span>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => void loadAll()}>
                Retry
              </button>
            </div>
          )}

          {activeTab === 'overview' && (
            <OverviewTab
              metrics={metrics}
              paymentMetrics={paymentMetrics}
              orders={orders}
              searchQuery={searchQuery}
              onSelectOrder={setSelectedOrder}
              onCopy={handleCopy}
              onCancelOrder={(id) => void handleCancelOrder(id)}
            />
          )}

          {activeTab === 'simulator' && (
            <SimulatorTab
              onActivity={() => void loadAll()}
              onToast={addToast}
            />
          )}

          {activeTab === 'chaos' && (
            <ChaosTab
              faultStatus={faultStatus}
              dlqRecords={dlqRecords}
              onSwitchMode={(m) => void handleSwitchMode(m)}
              onReplayOne={(id) => void handleReplayOne(id)}
              onReplayAll={() => void handleReplayAll()}
              onRefresh={() => void loadAll()}
            />
          )}
        </main>
      </div>

      <OrderDrawer
        order={selectedOrder}
        onClose={() => setSelectedOrder(null)}
        onCopy={handleCopy}
        onCancelOrder={(id) => void handleCancelOrder(id)}
      />

      <ToastContainer toasts={toasts} />
    </div>
  );
}
