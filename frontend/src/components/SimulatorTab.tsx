import { useState } from 'react';
import { submitOrder } from '../api/client';
import type { OrderSubmitResult } from '../types';
import { IconCopy, IconRefresh, IconZap } from './Icons';

interface SimulatorTabProps {
  onActivity: () => void;
  onToast: (variant: 'success' | 'info' | 'warning' | 'error', title: string, message: string) => void;
}

interface Preset {
  label: string;
  customerId: string;
  productSku: string;
  quantity: number;
  amount: number;
  currency: string;
}

const PRESETS: Preset[] = [
  { label: 'Normal Checkout', customerId: 'cust-retail-104', productSku: 'SKU-MECH-KB', quantity: 1, amount: 129.0, currency: 'USD' },
  { label: 'High-Value Enterprise', customerId: 'cust-enterprise-01', productSku: 'SKU-GPU-H100', quantity: 2, amount: 4999.0, currency: 'USD' },
  { label: 'Retry-Safe Payment', customerId: 'cust-fintech-88', productSku: 'SKU-PLAN-PRO', quantity: 1, amount: 49.99, currency: 'EUR' }
];

function makeKey(): string {
  return `idem-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 7)}`;
}

export function SimulatorTab({ onActivity, onToast }: SimulatorTabProps) {
  const [customerId, setCustomerId] = useState(PRESETS[0].customerId);
  const [productSku, setProductSku] = useState(PRESETS[0].productSku);
  const [quantity, setQuantity] = useState(PRESETS[0].quantity);
  const [amount, setAmount] = useState(PRESETS[0].amount);
  const [currency, setCurrency] = useState(PRESETS[0].currency);
  const [idempotencyKey, setIdempotencyKey] = useState(makeKey());
  const [busy, setBusy] = useState(false);

  const [logs, setLogs] = useState<OrderSubmitResult[]>([]);
  const [proofPair, setProofPair] = useState<{ first: OrderSubmitResult; second: OrderSubmitResult } | null>(null);
  const [burstResults, setBurstResults] = useState<OrderSubmitResult[] | null>(null);

  const applyPreset = (p: Preset) => {
    setCustomerId(p.customerId);
    setProductSku(p.productSku);
    setQuantity(p.quantity);
    setAmount(p.amount);
    setCurrency(p.currency);
    setIdempotencyKey(makeKey());
    onToast('info', 'Preset Loaded', `${p.label} scenario ready to submit.`);
  };

  const prependLogs = (entries: OrderSubmitResult[]) => {
    setLogs((prev) => [...entries, ...prev].slice(0, 30));
    onActivity();
  };

  const handleSubmit = async () => {
    setBusy(true);
    try {
      const result = await submitOrder({ customerId, productSku, quantity, amount, currency }, idempotencyKey);
      prependLogs([result]);
      if (result.httpStatus === 429) {
        onToast('warning', 'Rate Limited (429)', 'Sliding-window quota exceeded. Try again shortly.');
      } else if (result.replayed) {
        onToast('info', 'Idempotent Replay', `Cached order ${result.order?.id.slice(0, 8)} returned safely.`);
      } else if (result.order) {
        onToast('success', 'Order Created (201)', `Order ${result.order.id.slice(0, 8)} queued in transactional outbox.`);
      } else {
        onToast('error', `HTTP ${result.httpStatus}`, result.error ?? 'Request failed');
      }
    } finally {
      setBusy(false);
    }
  };

  const handleDuplicateProof = async () => {
    setBusy(true);
    try {
      const payload = { customerId, productSku, quantity, amount, currency };
      const first = await submitOrder(payload, idempotencyKey);
      const second = await submitOrder(payload, idempotencyKey);
      setProofPair({ first, second });
      prependLogs([second, first]);
      if (second.replayed) {
        onToast('info', 'Duplicate Blocked', 'Retry returned cached response (X-Idempotency-Replayed: true).');
      } else if (second.httpStatus === 429 || first.httpStatus === 429) {
        onToast('warning', 'Rate Limited During Proof', 'Redis limiter throttled one of the requests.');
      }
    } finally {
      setBusy(false);
    }
  };

  const handleBurstTest = async () => {
    setBusy(true);
    try {
      const payload = { customerId, productSku, quantity, amount, currency };
      const requests = Array.from({ length: 15 }, () => submitOrder(payload, makeKey()));
      const results = await Promise.all(requests);
      setBurstResults(results);
      prependLogs([...results].reverse());
      const okCount = results.filter((r) => r.httpStatus >= 200 && r.httpStatus < 300).length;
      const rlCount = results.filter((r) => r.httpStatus === 429).length;
      onToast(
        rlCount > 0 ? 'warning' : 'success',
        'Burst Test Complete',
        `${okCount} succeeded · ${rlCount} throttled with HTTP 429.`
      );
    } finally {
      setBusy(false);
    }
  };

  const burstOk = burstResults ? burstResults.filter((r) => r.httpStatus >= 200 && r.httpStatus < 300).length : 0;
  const burstRl = burstResults ? burstResults.filter((r) => r.httpStatus === 429).length : 0;
  const burstTotal = Math.max(burstResults?.length ?? 1, 1);

  return (
    <div className="sim-grid">
      {/* Left Form Panel */}
      <div className="card">
        <div className="card-header">
          <div>
            <div className="card-title">Order Request Builder</div>
            <div className="card-subtitle">
              Pick a preset or customize payload fields and Idempotency-Key
            </div>
          </div>
        </div>

        <div className="preset-row">
          {PRESETS.map((p) => (
            <button key={p.label} type="button" className="preset-chip" onClick={() => applyPreset(p)}>
              {p.label}
            </button>
          ))}
        </div>

        <div className="form-grid">
          <div className="field">
            <label htmlFor="customerId">Customer ID</label>
            <input id="customerId" value={customerId} onChange={(e) => setCustomerId(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="productSku">Product SKU</label>
            <input id="productSku" value={productSku} onChange={(e) => setProductSku(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="quantity">Quantity</label>
            <input
              id="quantity"
              type="number"
              min={1}
              max={1000}
              value={quantity}
              onChange={(e) => setQuantity(Number(e.target.value))}
            />
          </div>
          <div className="field">
            <label htmlFor="amount">Amount ({currency})</label>
            <div className="input-row">
              <input
                id="amount"
                type="number"
                step="0.01"
                min={0.01}
                value={amount}
                onChange={(e) => setAmount(Number(e.target.value))}
              />
              <select value={currency} onChange={(e) => setCurrency(e.target.value)} style={{ width: 92 }}>
                <option value="USD">USD</option>
                <option value="EUR">EUR</option>
                <option value="GBP">GBP</option>
              </select>
            </div>
          </div>
          <div className="field full">
            <label htmlFor="idemKey">Idempotency-Key Header</label>
            <div className="input-row">
              <input
                id="idemKey"
                className="mono"
                value={idempotencyKey}
                onChange={(e) => setIdempotencyKey(e.target.value)}
                style={{ fontSize: '0.78rem' }}
              />
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => setIdempotencyKey(makeKey())}
                title="Generate new Idempotency-Key"
              >
                <IconRefresh size={14} /> New Key
              </button>
            </div>
          </div>
        </div>

        <div className="btn-row">
          <button type="button" className="btn btn-primary" disabled={busy} onClick={() => void handleSubmit()}>
            Submit Order
          </button>
          <button type="button" className="btn btn-emerald" disabled={busy} onClick={() => void handleDuplicateProof()}>
            <IconCopy size={14} /> Send Duplicate Retry
          </button>
          <button type="button" className="btn btn-danger-soft" disabled={busy} onClick={() => void handleBurstTest()}>
            <IconZap size={14} /> Burst Test (15&times;)
          </button>
        </div>
      </div>

      {/* Right Live Test Lab */}
      <div className="card">
        <div className="card-header">
          <div>
            <div className="card-title">Live Test Lab</div>
            <div className="card-subtitle">
              Side-by-side idempotency proof, 429 burst meter, and trace log
            </div>
          </div>
          {logs.length > 0 && (
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => { setLogs([]); setProofPair(null); setBurstResults(null); }}>
              Clear
            </button>
          )}
        </div>

        {proofPair && (
          <div className="proof-grid">
            <div className="proof-box">
              <div className="proof-head">Attempt #1 · HTTP {proofPair.first.httpStatus}</div>
              <div className="mono" style={{ fontSize: '0.73rem', fontWeight: 600 }}>
                {proofPair.first.order ? `id: ${proofPair.first.order.id.slice(0, 8)}` : proofPair.first.error}
              </div>
              <div style={{ fontSize: '0.71rem', color: 'var(--text-muted)', marginTop: 3 }}>
                Replayed: {proofPair.first.replayed ? 'true' : 'false'}
              </div>
            </div>
            <div className="proof-box replayed">
              <div className="proof-head">Retry #2 · HTTP {proofPair.second.httpStatus}</div>
              <div className="mono" style={{ fontSize: '0.73rem', fontWeight: 600 }}>
                {proofPair.second.order ? `id: ${proofPair.second.order.id.slice(0, 8)}` : proofPair.second.error}
              </div>
              <div style={{ fontSize: '0.71rem', color: 'var(--sky-text)', fontWeight: 600, marginTop: 3 }}>
                Replayed: {proofPair.second.replayed ? 'true (cached)' : 'false'}
              </div>
            </div>
          </div>
        )}

        {burstResults && (
          <div className="burst-box">
            <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.76rem', fontWeight: 600 }}>
              <span>Rate-Limit Burst Outcome (15 parallel requests)</span>
              <span className="mono tabular">{burstOk} OK / {burstRl} 429</span>
            </div>
            <div className="burst-bar">
              <div className="burst-bar-ok" style={{ width: `${(burstOk / burstTotal) * 100}%` }} />
              <div className="burst-bar-429" style={{ width: `${(burstRl / burstTotal) * 100}%` }} />
            </div>
            <div className="burst-pills">
              {burstResults.map((r, i) => (
                <span key={i} className={`burst-pill ${r.httpStatus === 429 ? 'rl' : 'ok'}`}>
                  {r.httpStatus}
                </span>
              ))}
            </div>
          </div>
        )}

        {logs.length === 0 ? (
          <div className="empty-state">
            Run <strong>Submit Order</strong>, <strong>Send Duplicate Retry</strong>, or <strong>Burst Test</strong> to inspect live HTTP headers and proofs here.
          </div>
        ) : (
          <div className="log-list">
            {logs.map((entry, idx) => {
              const cls = entry.httpStatus === 429 ? 'ratelimit' : entry.replayed ? 'replay' : 'ok';
              return (
                <div key={`${entry.correlationId}-${idx}`} className={`log-entry ${cls}`}>
                  <div className="log-top">
                    <span>
                      <strong>HTTP {entry.httpStatus}</strong>{' '}
                      {entry.replayed ? '· IDEMPOTENT REPLAY' : entry.httpStatus === 429 ? '· RATE LIMITED' : '· CREATED'}
                    </span>
                    <span className="tabular" style={{ color: 'var(--text-muted)' }}>
                      quota: {entry.rateLimitRemaining ?? '—'}/{entry.rateLimitLimit ?? '—'}
                    </span>
                  </div>
                  <div className="mono" style={{ color: 'var(--text-muted)', fontSize: '0.71rem' }}>
                    {entry.order
                      ? `order=${entry.order.id.slice(0, 8)} trace=${entry.correlationId?.slice(0, 14)}`
                      : entry.error}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}
