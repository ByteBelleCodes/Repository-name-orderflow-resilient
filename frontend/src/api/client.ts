import type {
  CreateOrderPayload,
  DashboardMetrics,
  DlqRecord,
  FaultMode,
  FaultModeStatus,
  OrderRecord,
  OrderSubmitResult,
  PaymentMetrics
} from '../types';

async function fetchJson<T>(url: string, init?: RequestInit): Promise<T> {
  const res = await fetch(url, init);
  if (!res.ok) {
    const text = await res.text();
    throw new Error(`${res.status}: ${text || res.statusText}`);
  }
  return res.json() as Promise<T>;
}

export async function getOrders(): Promise<OrderRecord[]> {
  return fetchJson<OrderRecord[]>('/api/orders');
}

export async function getDashboardMetrics(): Promise<DashboardMetrics> {
  return fetchJson<DashboardMetrics>('/api/orders/metrics');
}

export async function getPaymentMetrics(): Promise<PaymentMetrics> {
  return fetchJson<PaymentMetrics>('/api/payments/metrics');
}

export async function submitOrder(
  payload: CreateOrderPayload,
  idempotencyKey: string
): Promise<OrderSubmitResult> {
  const correlationId = `trace-${Math.random().toString(36).slice(2, 10)}`;
  const res = await fetch('/api/orders', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'Idempotency-Key': idempotencyKey,
      'X-Correlation-Id': correlationId
    },
    body: JSON.stringify(payload)
  });

  const rateLimitLimit = res.headers.get('X-RateLimit-Limit');
  const rateLimitRemaining = res.headers.get('X-RateLimit-Remaining');
  const replayed = res.headers.get('X-Idempotency-Replayed') === 'true';
  const respCorr = res.headers.get('X-Correlation-Id') || correlationId;

  if (!res.ok) {
    let errorMsg = res.statusText;
    try {
      const errBody = await res.json();
      errorMsg = errBody.message || errBody.error || errorMsg;
    } catch {
      // keep statusText
    }
    return {
      httpStatus: res.status,
      replayed: false,
      rateLimitLimit,
      rateLimitRemaining,
      correlationId: respCorr,
      error: errorMsg
    };
  }

  const order = (await res.json()) as OrderRecord;
  return {
    httpStatus: res.status,
    replayed: replayed || order.idempotentReplay,
    rateLimitLimit,
    rateLimitRemaining,
    correlationId: respCorr,
    order
  };
}

export async function cancelOrder(orderId: string): Promise<OrderRecord> {
  return fetchJson<OrderRecord>(`/api/orders/${orderId}/cancel`, {
    method: 'POST'
  });
}

export async function getFaultMode(): Promise<FaultModeStatus> {
  return fetchJson<FaultModeStatus>('/api/chaos/fault-mode');
}

export async function setFaultMode(mode: FaultMode, delayMs = 1500): Promise<FaultModeStatus> {
  return fetchJson<FaultModeStatus>('/api/chaos/fault-mode', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ mode, delayMs })
  });
}

export async function getDlqRecords(): Promise<DlqRecord[]> {
  return fetchJson<DlqRecord[]>('/api/dlq');
}

export async function replayDlqRecord(id: string): Promise<{ replayedCount: number; message: string }> {
  return fetchJson(`/api/dlq/${id}/replay`, { method: 'POST' });
}

export async function replayAllDlq(): Promise<{ replayedCount: number; message: string }> {
  return fetchJson('/api/dlq/replay-all', { method: 'POST' });
}
