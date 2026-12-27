import { CheckCircle2, Loader2, X } from 'lucide-react';
import type { StatusPillState } from '../domain/types.ts';

interface StatusPillProps {
  state: StatusPillState;
  onCancel?: () => void;
}

export function StatusPill({ state, onCancel }: StatusPillProps) {
  if (state.kind === 'hidden') return null;

  const isRunning = state.kind === 'running';
  const pct =
    isRunning && state.progress !== null && Number.isFinite(state.progress)
      ? Math.max(0, Math.min(100, Math.round(state.progress * 100)))
      : null;

  return (
    <div
      role="status"
      aria-live="polite"
      className="cf-card flex items-center gap-3 px-4 py-2.5 text-sm"
    >
      {isRunning ? (
        <Loader2 className="h-4 w-4 shrink-0 text-[var(--cf-accent-end)] animate-spin" />
      ) : (
        <CheckCircle2 className="h-4 w-4 shrink-0 text-[var(--cf-success)]" />
      )}
      <div className="min-w-0 flex-1 space-y-1">
        <div className="flex items-center justify-between gap-2">
          <span className="truncate font-medium text-[var(--cf-text-1)]">{state.text}</span>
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
          className="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-[var(--cf-surface-3)] text-[var(--cf-text-1)] hover:opacity-90 cursor-pointer"
        >
          <X className="h-4 w-4" />
        </button>
      )}
    </div>
  );
}
