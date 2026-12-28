import { AlertTriangle, CheckCircle2, Loader2, RefreshCw, X } from 'lucide-react';
import type { StatusPillState } from '../domain/types.ts';

interface StatusPillProps {
  state: StatusPillState;
  onCancel?: () => void;
  onDismiss?: () => void;
  onRetry?: () => void;
}

export function StatusPill({ state, onCancel, onDismiss, onRetry }: StatusPillProps) {
  if (state.kind === 'hidden') return null;

  const isRunning = state.kind === 'running';
  const isWarning = !isRunning && state.tone === 'warning';
  const pct =
    isRunning && state.progress !== null && Number.isFinite(state.progress)
      ? Math.max(0, Math.min(100, Math.round(state.progress * 100)))
      : null;

  return (
    <div
      role="status"
      aria-live="polite"
      className={`cf-card flex items-center gap-3 px-4 py-2.5 text-sm ${
        isWarning ? 'border border-[var(--cf-warning)]/40 bg-[var(--cf-warning)]/10' : ''
      }`}
    >
      {isRunning ? (
        <Loader2 className="h-4 w-4 shrink-0 text-[var(--cf-accent-end)] animate-spin" />
      ) : isWarning ? (
        <AlertTriangle className="h-4 w-4 shrink-0 text-[var(--cf-warning-text)]" />
      ) : (
        <CheckCircle2 className="h-4 w-4 shrink-0 text-[var(--cf-success)]" />
      )}
      <div className="min-w-0 flex-1 space-y-1">
        <div className="flex items-center justify-between gap-2">
          <span
            className={`truncate font-medium ${
              isWarning ? 'text-[var(--cf-warning-text)]' : 'text-[var(--cf-text-1)]'
            }`}
          >
            {state.text}
          </span>
          {pct !== null && (
            <span className="tnum text-xs font-semibold text-[var(--cf-indigo-text)] shrink-0">
              {pct}%
            </span>
          )}
        </div>
        {isRunning && pct !== null && (
          <div className="h-1.5 w-full overflow-hidden rounded-full bg-[var(--cf-surface-3)]">
            <div
              className="h-full rounded-full transition-[width] duration-200"
              style={{
                width: `${pct}%`,
                background: 'linear-gradient(90deg, var(--cf-accent-start), var(--cf-accent-end))',
              }}
            />
          </div>
        )}
      </div>
      {isRunning && state.cancellable && onCancel && (
        <button
          type="button"
          onClick={onCancel}
          aria-label="Cancel operation"
          className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-[var(--cf-surface-3)] text-[var(--cf-text-1)] hover:opacity-90 cursor-pointer"
        >
          <X className="h-4 w-4" />
        </button>
      )}
      {!isRunning && state.action === 'retry_chunks' && onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="inline-flex items-center gap-1.5 rounded-full bg-[var(--cf-surface-3)] px-3 min-h-[32px] text-xs font-semibold text-[var(--cf-text-1)] hover:opacity-90 cursor-pointer shrink-0"
        >
          <RefreshCw className="h-3.5 w-3.5" />
          Retry missing
        </button>
      )}
      {!isRunning && onDismiss && (
        <button
          type="button"
          onClick={onDismiss}
          aria-label="Dismiss status"
          className={`inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full hover:bg-[var(--cf-surface-3)]/70 cursor-pointer ${
            isWarning ? 'text-[var(--cf-warning-text)]' : 'text-[var(--cf-text-2)]'
          }`}
        >
          <X className="h-4 w-4" />
        </button>
      )}
    </div>
  );
}
