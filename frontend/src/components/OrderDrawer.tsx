import type { OrderRecord } from '../types';
import { StatusBadge } from './StatusBadge';
import { IconCopy, IconX } from './Icons';

interface OrderDrawerProps {
  order: OrderRecord | null;
  onClose: () => void;
  onCopy: (value: string, label: string) => void;
  onCancelOrder: (id: string) => void;
}

export function OrderDrawer({ order, onClose, onCopy, onCancelOrder }: OrderDrawerProps) {
  if (!order) return null;

  const isConfirmed = order.status === 'CONFIRMED';
  const isFailed = order.status === 'FAILED';
  const isCancelled = order.status === 'CANCELLED';

  return (
    <div className="drawer-backdrop" onClick={onClose} role="dialog" aria-modal="true" aria-label="Order details">
      <div className="drawer-panel" onClick={(e) => e.stopPropagation()}>
        <div className="drawer-header">
          <div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
              <strong className="mono" style={{ fontSize: '0.94rem' }}>
                Order {order.id.slice(0, 8)}
              </strong>
              <StatusBadge status={order.status} />
            </div>
            <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: 3 }}>
              {order.customerId} &bull; {order.productSku} &times; {order.quantity}
            </div>
          </div>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Close drawer">
            <IconX size={16} />
          </button>
        </div>

        <div className="drawer-body">
          <div>
            <div className="drawer-section-title">Summary &amp; Identifiers</div>
            <div className="detail-kv-grid">
              <div className="detail-kv">
                <div className="detail-k">Amount</div>
                <div className="detail-v tabular">
                  {order.currency} {Number(order.amount).toFixed(2)}
                </div>
              </div>
              <div className="detail-kv">
                <div className="detail-k">Created</div>
                <div className="detail-v tabular" style={{ fontSize: '0.78rem' }}>
                  {new Date(order.createdAt).toLocaleString()}
                </div>
              </div>
              <div className="detail-kv full">
                <div className="detail-k">X-Correlation-Id</div>
                <div className="detail-v" style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
                  <span className="mono" style={{ fontSize: '0.75rem' }}>{order.correlationId}</span>
                  <button
                    type="button"
                    className="copy-chip-btn"
                    onClick={() => onCopy(order.correlationId, 'X-Correlation-Id')}
                  >
                    <IconCopy size={12} /> Copy
                  </button>
                </div>
              </div>
              <div className="detail-kv full">
                <div className="detail-k">Idempotency-Key</div>
                <div className="detail-v" style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
                  <span className="mono" style={{ fontSize: '0.75rem' }}>{order.idempotencyKey}</span>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => onCopy(order.idempotencyKey, 'Idempotency-Key')}
                  >
                    <IconCopy size={12} /> Copy
                  </button>
                </div>
              </div>
            </div>
          </div>

          <div>
            <div className="drawer-section-title">Saga Execution Timeline</div>
            <div className="timeline">
              <div className="timeline-step">
                <span className="timeline-dot" />
                <div>
                  <div className="timeline-title">Order Persisted &amp; Outbox Event Queued</div>
                  <div className="timeline-desc">Single ACID transaction in orderdb (orders + outbox_events)</div>
                </div>
              </div>
              <div className="timeline-step">
                <span className="timeline-dot" />
                <div>
                  <div className="timeline-title">Published to RabbitMQ (order.created)</div>
                  <div className="timeline-desc">Relayed by scheduler with X-Correlation-Id header</div>
                </div>
              </div>
              <div className="timeline-step">
                <span className={`timeline-dot ${isConfirmed ? '' : isFailed ? 'failed' : 'pending'}`} />
                <div>
                  <div className="timeline-title">
                    {isConfirmed
                      ? 'Payment Settled — Saga CONFIRMED'
                      : isFailed
                      ? 'Payment Rejected — Routed to DLQ'
                      : isCancelled
                      ? 'Order Cancelled by Operator'
                      : 'Awaiting Payment Worker Settlement'}
                  </div>
                  <div className="timeline-desc">
                    {order.failureReason ?? (isConfirmed ? 'Idempotent consumer processed & emitted payment.succeeded' : `Updated ${new Date(order.updatedAt).toLocaleTimeString()}`)}
                  </div>
                </div>
              </div>
            </div>
          </div>

          <div>
            <div className="drawer-section-title">Formatted Order Payload</div>
            <pre className="code-block">{JSON.stringify(order, null, 2)}</pre>
          </div>

          {order.status === 'PENDING' && (
            <button
              type="button"
              className="btn btn-danger-soft"
              onClick={() => {
                onCancelOrder(order.id);
                onClose();
              }}
            >
              Cancel Pending Order
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
