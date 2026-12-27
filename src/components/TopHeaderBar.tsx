import { Settings } from 'lucide-react';

interface TopHeaderBarProps {
  onOpenSettings: () => void;
  compact?: boolean;
}

export function TopHeaderBar({
  onOpenSettings,
  compact = false,
}: TopHeaderBarProps) {
  return (
    <header
      className={`flex items-center justify-between gap-3 shrink-0 lg:border-b lg:border-[var(--cf-hairline)] ${
        compact ? 'px-3 py-2' : 'px-4 sm:px-5 py-3 lg:py-2.5'
      }`}
    >
      <div className="flex items-center gap-2.5 min-w-0">
        <div className="cf-header-logo sm:hidden relative h-9 w-9 shrink-0 overflow-hidden rounded-[11px] bg-[#14162A] border border-[var(--cf-hairline)] shadow-sm">
          <img
            src="/assets/ic_launcher_foreground_v2.png"
            alt=""
            className="h-full w-full object-cover scale-125"
            onError={(e) => {
              (e.currentTarget as HTMLImageElement).style.display = 'none';
            }}
          />
        </div>
        <span className="text-[22px] sm:text-[23px] font-semibold tracking-[-0.02em] text-[var(--cf-text-1)] truncate leading-none">
          ClipFinder
        </span>
      </div>

      {/* Mobile-only (<640px) Settings button; >=640px uses the Navigation rail Settings control */}
      <div className="flex items-center gap-2 shrink-0 sm:hidden">
        <button
          type="button"
          onClick={onOpenSettings}
          aria-label="Open settings"
          title="Settings"
          className="cf-card inline-flex h-11 w-11 items-center justify-center rounded-full text-[var(--cf-text-1)] hover:opacity-90 transition-opacity cursor-pointer"
        >
          <Settings className="h-[18px] w-[18px]" />
        </button>
      </div>
    </header>
  );
}
