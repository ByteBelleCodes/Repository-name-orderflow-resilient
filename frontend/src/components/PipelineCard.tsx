import type { DashboardMetrics, PaymentMetrics } from '../types';
import { IconArrowRight } from './Icons';

interface PipelineCardProps {
  metrics: DashboardMetrics;
  paymentMetrics: PaymentMetrics;
}

export function PipelineCard({ metrics, paymentMetrics }: PipelineCardProps) {
  return (
    <div className="card">
      <div className="card-header">
        <div>
          <div className="card-title">Event-Driven Saga Pipeline</div>
          <div className="card-subtitle">
            Live throughput and resilience counters across each distributed stage
          </div>
        </div>
        <span className="mono-chip">At-least-once + Idempotent</span>
      </div>

      <div className="pipeline-track" role="region" aria-label="Event flow pipeline">
        <div className="pipe-node">
          <span className="pipe-step">01 · Edge</span>
          <span className="pipe-title">Client API</span>
          <span className="pipe-meta">POST /api/orders</span>
          <span className="pipe-count">{metrics.totalOrders} total</span>
        </div>

        <span className="pipe-arrow"><IconArrowRight size={15} /></span>

        <div className="pipe-node accent-indigo">
          <span className="pipe-step">02 · Guard</span>
          <span className="pipe-title">Order Service</span>
          <span className="pipe-meta">Redis Limit + Idem</span>
          <span className="pipe-count">
            {metrics.idempotentDuplicatesBlocked} dup · {metrics.rateLimitedRequests} 429
          </span>
        </div>

        <span className="pipe-arrow"><IconArrowRight size={15} /></span>

        <div className="pipe-node accent-amber">
          <span className="pipe-step">03 · ACID</span>
          <span className="pipe-title">Outbox Table</span>
          <span className="pipe-meta">Postgres SKIP LOCKED</span>
          <span className="pipe-count">{metrics.outboxPendingCount} pending</span>
        </div>

        <span className="pipe-arrow"><IconArrowRight size={15} /></span>

        <div className="pipe-node">
          <span className="pipe-step">04 · Broker</span>
          <span className="pipe-title">RabbitMQ</span>
          <span className="pipe-meta">orderflow.exchange</span>
          <span className="pipe-count">order.created</span>
        </div>

        <span className="pipe-arrow"><IconArrowRight size={15} /></span>

        <div className="pipe-node">
          <span className="pipe-step">05 · Worker</span>
          <span className="pipe-title">Payment Service</span>
          <span className="pipe-meta">Backoff + Dedupe</span>
          <span className="pipe-count">{paymentMetrics.succeededCount} settled</span>
        </div>

        <span className="pipe-arrow"><IconArrowRight size={15} /></span>

        <div className={`pipe-node ${paymentMetrics.dlqOpenCount > 0 ? 'accent-rose' : 'accent-emerald'}`}>
          <span className="pipe-step">06 · Outcome</span>
          <span className="pipe-title">Saga / DLQ</span>
          <span className="pipe-meta">
            {paymentMetrics.dlqOpenCount > 0 ? 'Replay available' : 'Healthy stream'}
          </span>
          <span className="pipe-count">
            {metrics.confirmedCount} OK · {paymentMetrics.dlqOpenCount} DLQ
          </span>
        </div>
      </div>
    </div>
  );
}
