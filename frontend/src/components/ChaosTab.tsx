import { Fragment, useState } from 'react';
import type { DlqRecord, FaultMode, FaultModeStatus } from '../types';
import { StatusBadge } from './StatusBadge';
import { IconRefresh, IconShield } from './Icons';

interface ChaosTabProps {
  faultStatus: FaultModeStatus;
  dlqRecords: DlqRecord[];
  onSwitchMode: (mode: FaultMode) => void;
  onReplayOne: (id: string) => void;
  onReplayAll: () => void;
  onRefresh: () => void;
}

const MODES: {
  mode: FaultMode;
  label: string;
  desc: string;
  behavior: string;
  variant: string;
}[] = [
  {
    mode: 'NORMAL',
    label: 'NORMAL',
    desc: 'Healthy payment settlement. Events are deduplicated and confirmed immediately.',
    behavior: 'Retries: 0 · DLQ: None · Saga -> CONFIRMED',
    variant: 'normal'
  },
  {
    mode: 'SLOW',
    label: 'SLOW (1.5s)',
    desc: 'Injects downstream gateway latency to test async decoupling and backpressure.',
    behavior: 'Latency: +1500ms · Saga -> CONFIRMED',
    variant: 'slow'
  },
  {
    mode: 'TRANSIENT_FAILURE',
    label: 'TRANSIENT_FAILURE',
    desc: 'Throws retryable exceptions triggering Spring AMQP exponential backoff.',
    behavior: 'Backoff: 500ms -> 1s -> 2s (3 attempts)',
    variant: 'transient'
  },
  {
    mode: 'POISON_MESSAGE',
    label: 'POISON_MESSAGE',
    desc: 'Rejects messages immediately to Dead-Letter Exchange (order.created.dlq).',
    behavior: 'Immediate DLQ audit · Saga -> FAILED',
    variant: 'poison'
  }
];

function prettyJson(raw: string): string {
  try {
    return JSON.stringify(JSON.parse(raw), null, 2);
  } catch {
    return raw;
  }
}

export function ChaosTab({
  faultStatus,
  dlqRecords,
  onSwitchMode,
  onReplayOne,
  onReplayAll,
  onRefresh
}: ChaosTabProps) {
  const [expandedId, setExpandedId] = useState<string | null>(null);
  const openCount = dlqRecords.filter((r) => r.status === 'OPEN').length;

  return (
    <>
      <div className="card">
        <div className="card-header">
          <div>
            <div className="card-title">Payment Service Fault Injection</div>
            <div className="card-subtitle">
              Toggle failure modes live to observe exponential backoff retries and Dead-Letter Queue routing
            </div>
          </div>
          <span className={`fault-indicator ${faultStatus.mode.toLowerCase()}`}>
            <IconShield size={12} /> Active: {faultStatus.mode}
          </span>
        </div>

        <div className="mode-grid">
          {MODES.map((item) => {
            const active = faultStatus.mode === item.mode;
            return (
              <button
                key={item.mode}
                type="button"
                className={`mode-card ${active ? `active ${item.variant}` : ''}`}
                onClick={() => onSwitchMode(item.mode)}
              >
                <div className="mode-head">
                  <span className="mode-title">{item.label}</span>
                  {active && <span className="mono-chip" style={{ fontSize: '0.62rem' }}>ACTIVE</span>}
                </div>
                <div className="mode-desc">{item.desc}</div>
                <div className="mode-behavior">{item.behavior}</div>
              </button>
            );
          })}
        </div>
      </div>

      <div className="card">
        <div className="card-header">
          <div>
            <div className="card-title">Dead-Letter Queue Inspector</div>
            <div className="card-subtitle">
              {openCount} open poison message(s) in <span className="mono">order.created.dlq</span> &bull; Switch mode to NORMAL before replaying
            </div>
          </div>
          <div className="btn-row">
            <button type="button" className="btn btn-secondary btn-sm" onClick={onRefresh}>
              <IconRefresh size={13} /> Refresh
            </button>
            <button
              type="button"
              className="btn btn-emerald btn-sm"
              disabled={openCount === 0}
              onClick={onReplayAll}
            >
              Replay All Open ({openCount})
            </button>
          </div>
        </div>

        {dlqRecords.length === 0 ? (
          <div className="empty-state">
            Dead-Letter Queue is clean. Set fault mode to <strong>POISON_MESSAGE</strong> and submit an order to inspect a dead-lettered event here.
          </div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Order ID</th>
                  <th>Error Type</th>
                  <th>Reason</th>
                  <th>Status</th>
                  <th>Trace ID</th>
                  <th>Replays</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {dlqRecords.map((rec) => {
                  const isExpanded = expandedId === rec.id;
                  return (
                    <Fragment key={rec.id}>
                      <tr>
                        <td><span className="mono-chip">{rec.orderId.slice(0, 8)}</span></td>
                        <td><span className="status-badge failed">{rec.errorType}</span></td>
                        <td style={{ maxWidth: 260, fontSize: '0.78rem', color: 'var(--text-secondary)' }}>
                          {rec.errorMessage}
                        </td>
                        <td><StatusBadge status={rec.status} /></td>
                        <td><span className="mono-chip trace">{rec.correlationId.slice(0, 14)}</span></td>
                        <td className="tabular" style={{ fontWeight: 600 }}>{rec.replayCount}</td>
                        <td>
                          <div className="btn-row" style={{ gap: 6 }}>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => setExpandedId(isExpanded ? null : rec.id)}
                            >
                              {isExpanded ? 'Hide JSON' : 'Payload'}
                            </button>
                            <button
                              type="button"
                              className="btn btn-emerald-soft btn-sm"
                              onClick={() => onReplayOne(rec.id)}
                            >
                              Replay
                            </button>
                          </div>
                        </td>
                      </tr>
                      {isExpanded && (
                        <tr className="expanded-row">
                          <td colSpan={7}>
                            <div className="drawer-section-title" style={{ marginBottom: 6 }}>
                              Dead-Lettered Event Payload ({rec.eventId})
                            </div>
                            <pre className="code-block">{prettyJson(rec.payload)}</pre>
                          </td>
                        </tr>
                      )}
                    </Fragment>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </>
  );
}
