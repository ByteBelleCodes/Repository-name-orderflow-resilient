import { useMemo, useState } from 'react';
import type { DashboardMetrics, OrderRecord, OrderStatus, PaymentMetrics } from '../types';
import { StatusBadge } from './StatusBadge';
import { PipelineCard } from './PipelineCard';
import {
  IconAlert,
  IconCheck,
  IconClock,
  IconCopy,
  IconInbox,
  IconPackage,
  IconShield,
  IconZap
} from './Icons';

type StatusFilter = 'ALL' | OrderStatus;

interface OverviewTabProps {
  metrics: DashboardMetrics;
  paymentMetrics: PaymentMetrics;
  orders: OrderRecord[];
  searchQuery: string;
  onSelectOrder: (order: OrderRecord) => void;
  onCopy: (value: string, label: string) => void;
  onCancelOrder: (id: string) => void;
}

const FILTERS: { value: StatusFilter; label: string }[] = [
  { value: 'ALL', label: 'All' },
  { value: 'PENDING', label: 'Pending' },
  { value: 'CONFIRMED', label: 'Confirmed' },
  { value: 'FAILED', label: 'Failed' },
  { value: 'CANCELLED', label: 'Cancelled' }
];

export function OverviewTab({
  metrics,
  paymentMetrics,
  orders,
  searchQuery,
  onSelectOrder,
  onCopy,
  onCancelOrder
}: OverviewTabProps) {
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL');

  const filteredOrders = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return orders.filter((o) => {
      if (statusFilter !== 'ALL' && o.status !== statusFilter) return false;
      if (!q) return true;
      return (
        o.id.toLowerCase().includes(q) ||
        o.correlationId.toLowerCase().includes(q) ||
        o.customerId.toLowerCase().includes(q) ||
        o.productSku.toLowerCase().includes(q) ||
        o.idempotencyKey.toLowerCase().includes(q)
      );
    });
  }, [orders, statusFilter, searchQuery]);

  const total = Math.max(metrics.totalOrders, 1);
  const confirmedPct = (metrics.confirmedCount / total) * 100;
  const pendingPct = (metrics.pendingCount / total) * 100;
  const failedPct = (metrics.failedCount / total) * 100;
  const cancelledPct = (metrics.cancelledCount / total) * 100;

  return (
    <>
      <div className="kpi-grid">
        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Total Orders</span>
            <span className="kpi-icon-badge indigo"><IconPackage size={14} /></span>
          </div>
          <div className="kpi-value">{metrics.totalOrders}</div>
          <div className="kpi-foot">ACID stored in PostgreSQL</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Confirmed</span>
            <span className="kpi-icon-badge emerald"><IconCheck size={14} /></span>
          </div>
          <div className="kpi-value emerald">{metrics.confirmedCount}</div>
          <div className="kpi-foot">Saga settled via RabbitMQ</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Failed / DLQ</span>
            <span className="kpi-icon-badge rose"><IconAlert size={14} /></span>
          </div>
          <div className="kpi-value rose">
            {metrics.failedCount} / {paymentMetrics.dlqOpenCount}
          </div>
          <div className="kpi-foot">{paymentMetrics.replayedCount} replayed</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Outbox Pending</span>
            <span className="kpi-icon-badge amber"><IconInbox size={14} /></span>
          </div>
          <div className="kpi-value amber">{metrics.outboxPendingCount}</div>
          <div className="kpi-foot">Relay polls every 1s</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Duplicates Blocked</span>
            <span className="kpi-icon-badge sky"><IconShield size={14} /></span>
          </div>
          <div className="kpi-value sky">{metrics.idempotentDuplicatesBlocked}</div>
          <div className="kpi-foot">Redis + Postgres idempotency</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Rate-Limited (429)</span>
            <span className="kpi-icon-badge indigo"><IconZap size={14} /></span>
          </div>
          <div className="kpi-value indigo">{metrics.rateLimitedRequests}</div>
          <div className="kpi-foot">Sliding-window limiter</div>
        </div>
      </div>

      <PipelineCard metrics={metrics} paymentMetrics={paymentMetrics} />

      <div className="card">
        <div className="card-header">
          <div>
            <div className="card-title">Saga Status Distribution</div>
            <div className="card-subtitle">
              Real-time state breakdown across Order and Payment services
            </div>
          </div>
          <span className="mono-chip">
            <IconClock size={12} /> {metrics.totalOrders} tracked
          </span>
        </div>
        <div className="dist-bar" role="img" aria-label="Order Saga distribution bar">
          <div className="dist-seg confirmed" style={{ width: `${confirmedPct}%` }} />
          <div className="dist-seg pending" style={{ width: `${pendingPct}%` }} />
          <div className="dist-seg failed" style={{ width: `${failedPct}%` }} />
          <div className="dist-seg cancelled" style={{ width: `${cancelledPct}%` }} />
        </div>
        <div className="dist-legend">
          <span className="legend-item">
            <span className="legend-dot" style={{ background: 'var(--emerald)' }} />
            Confirmed ({metrics.confirmedCount})
          </span>
          <span className="legend-item">
            <span className="legend-dot" style={{ background: 'var(--amber)' }} />
            Pending ({metrics.pendingCount})
          </span>
          <span className="legend-item">
            <span className="legend-dot" style={{ background: 'var(--rose)' }} />
            Failed ({metrics.failedCount})
          </span>
          <span className="legend-item">
            <span className="legend-dot" style={{ background: '#94a3b8' }} />
            Cancelled ({metrics.cancelledCount})
          </span>
        </div>
      </div>

      <div className="card">
        <div className="card-header">
          <div>
            <div className="card-title">Recent Orders</div>
            <div className="card-subtitle">
              Click any row to open the Saga timeline drawer &bull; Click a trace ID to copy
            </div>
          </div>
          <div className="filter-pills" role="tablist" aria-label="Filter orders by status">
            {FILTERS.map((f) => (
              <button
                key={f.value}
                type="button"
                className={`pill-btn ${statusFilter === f.value ? 'active' : ''}`}
                onClick={() => setStatusFilter(f.value)}
              >
                {f.label}
              </button>
            ))}
          </div>
        </div>

        {filteredOrders.length === 0 ? (
          <div className="empty-state">
            {orders.length === 0
              ? 'No orders yet. Open the Order Simulator to submit your first order.'
              : 'No orders match the current filter or search query.'}
          </div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Order ID</th>
                  <th>Customer / SKU</th>
                  <th>Amount</th>
                  <th>Saga Status</th>
                  <th>X-Correlation-Id</th>
                  <th>Created</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {filteredOrders.map((order) => (
                  <tr
                    key={order.id}
                    className="clickable-row"
                    onClick={() => onSelectOrder(order)}
                  >
                    <td>
                      <span className="mono-chip">{order.id.slice(0, 8)}</span>
                    </td>
                    <td>
                      <div style={{ fontWeight: 600 }}>{order.customerId}</div>
                      <div style={{ fontSize: '0.73rem', color: 'var(--text-muted)' }}>
                        {order.productSku} &times; {order.quantity}
                      </div>
                    </td>
                    <td className="tabular" style={{ fontWeight: 650 }}>
                      {order.currency} {Number(order.amount).toFixed(2)}
                    </td>
                    <td>
                      <StatusBadge status={order.status} />
                    </td>
                    <td onClick={(e) => e.stopPropagation()}>
                      <button
                        type="button"
                        className="copy-chip-btn"
                        title={`Copy ${order.correlationId}`}
                        onClick={() => onCopy(order.correlationId, 'X-Correlation-Id')}
                      >
                        {order.correlationId.slice(0, 14)}
                        <IconCopy size={11} />
                      </button>
                    </td>
                    <td className="tabular" style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                      {new Date(order.createdAt).toLocaleTimeString()}
                    </td>
                    <td onClick={(e) => e.stopPropagation()}>
                      {order.status === 'PENDING' ? (
                        <button
                          type="button"
                          className="btn btn-danger-soft btn-sm"
                          onClick={() => onCancelOrder(order.id)}
                        >
                          Cancel
                        </button>
                      ) : (
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => onSelectOrder(order)}
                        >
                          Inspect
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </>
  );
}
