export type OrderStatus = 'PENDING' | 'CONFIRMED' | 'FAILED' | 'CANCELLED';

export interface OrderRecord {
  id: string;
  customerId: string;
  productSku: string;
  quantity: number;
  amount: number;
  currency: string;
  status: OrderStatus;
  failureReason: string | null;
  correlationId: string;
  idempotencyKey: string;
  createdAt: string;
  updatedAt: string;
  idempotentReplay: boolean;
}

export interface CreateOrderPayload {
  customerId: string;
  productSku: string;
  quantity: number;
  amount: number;
  currency: string;
}

export interface DashboardMetrics {
  totalOrders: number;
  pendingCount: number;
  confirmedCount: number;
  failedCount: number;
  cancelledCount: number;
  outboxPendingCount: number;
  idempotentDuplicatesBlocked: number;
  rateLimitedRequests: number;
}

export interface PaymentMetrics {
  totalProcessed: number;
  succeededCount: number;
  failedCount: number;
  dlqCount: number;
  dlqOpenCount: number;
  replayedCount: number;
  duplicateEventsIgnored: number;
}

export type FaultMode = 'NORMAL' | 'SLOW' | 'TRANSIENT_FAILURE' | 'POISON_MESSAGE';

export interface FaultModeStatus {
  mode: FaultMode;
  delayMs: number;
  description: string;
  updatedAt: string;
}

export interface DlqRecord {
  id: string;
  eventId: string;
  orderId: string;
  correlationId: string;
  payload: string;
  errorType: string;
  errorMessage: string;
  status: 'OPEN' | 'REPLAYED';
  replayCount: number;
  failedAt: string;
  replayedAt: string | null;
}

export interface OrderSubmitResult {
  httpStatus: number;
  replayed: boolean;
  rateLimitLimit: string | null;
  rateLimitRemaining: string | null;
  correlationId: string | null;
  order?: OrderRecord;
  error?: string;
}
