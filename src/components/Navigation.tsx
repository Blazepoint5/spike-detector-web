import {
  FileJson,
  Film,
  FolderClosed,
  MessageSquareText,
  Settings,
} from 'lucide-react';
import type { AppTab } from '../domain/types.ts';

interface NavigationProps {
  activeTab: AppTab;
  onSelectTab: (tab: AppTab) => void;
  clipsBadgeCount: number;
  onImportJson: () => void;
  onOpenSettings: () => void;
  isSettingsOpen?: boolean;
  disableImport?: boolean;
}

const NAV_ITEMS: Array<{ id: AppTab; label: string; icon: typeof MessageSquareText }> = [
  { id: 'chat', label: 'Chat', icon: MessageSquareText },
  { id: 'video', label: 'Video', icon: Film },
  { id: 'clips', label: 'Clips', icon: FolderClosed },
];

export function Navigation({
  activeTab,
  onSelectTab,
  clipsBadgeCount,
  onImportJson,
  onOpenSettings,
  isSettingsOpen = false,
  disableImport = false,
}: NavigationProps) {
  return (
    <>
      {/* Tablet / Desktop / Short-Landscape Navigation Rail (>=640px or short landscape) */}
      <nav
        aria-label="Primary navigation"
        className="cf-rail-nav hidden sm:flex fixed left-0 top-0 bottom-0 z-30 w-[76px] flex-col items-center justify-between py-4 px-2 cf-glass border-y-0 border-l-0 rounded-none"
      >
        <div className="flex flex-col items-center gap-3 w-full">
          <div className="cf-rail-logo h-10 w-10 overflow-hidden rounded-[12px] bg-[#14162A] border border-[var(--cf-hairline)] shadow-sm mb-2">
            <img
              src="/assets/ic_launcher_foreground_v2.png"
              alt="ClipFinder"
              className="h-full w-full object-cover scale-125"
            />
          </div>

          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = activeTab === item.id && !isSettingsOpen;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onSelectTab(item.id)}
                aria-current={active ? 'page' : undefined}
                aria-label={item.label}
                className={`relative flex flex-col items-center justify-center gap-1 w-full min-h-[54px] rounded-2xl text-[11px] font-semibold transition-colors cursor-pointer ${
                  active
                    ? 'bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)]'
                    : 'text-[var(--cf-text-2)] hover:bg-[var(--cf-surface-3)]/50 hover:text-[var(--cf-text-1)]'
                }`}
              >
                <span className="relative">
                  <Icon className="h-5 w-5" />
                  {item.id === 'clips' && clipsBadgeCount > 0 && (
                    <span className="absolute -right-2.5 -top-1.5 inline-flex min-w-[16px] h-4 items-center justify-center rounded-full bg-[var(--cf-accent-end)] px-1 text-[10px] font-bold text-white tnum">
                      {clipsBadgeCount > 99 ? '99+' : clipsBadgeCount}
                    </span>
                  )}
                </span>
                <span>{item.label}</span>
              </button>
            );
          })}
        </div>

        <div className="flex flex-col items-center gap-2 w-full">
          {/* Tablet shortcut; desktop >=1024px keeps JSON import inside Left Analyze card */}
          <button
            type="button"
            onClick={onImportJson}
            disabled={disableImport}
            title="Import TwitchDownloader chat .json"
            aria-label="Import local chat JSON file"
            className="lg:hidden flex flex-col items-center justify-center gap-0.5 w-full min-h-[48px] rounded-2xl text-[10px] font-semibold text-[var(--cf-text-2)] hover:bg-[var(--cf-surface-3)]/60 hover:text-[var(--cf-text-1)] disabled:opacity-45 cursor-pointer"
          >
            <FileJson className="h-[18px] w-[18px]" />
            <span>Import</span>
          </button>
          <button
            type="button"
            onClick={onOpenSettings}
            aria-pressed={isSettingsOpen}
            title="Settings"
            aria-label="Open settings"
            className={`flex flex-col items-center justify-center gap-0.5 w-full min-h-[48px] rounded-2xl text-[10px] font-semibold transition-colors cursor-pointer ${
              isSettingsOpen
                ? 'bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)]'
                : 'text-[var(--cf-text-2)] hover:bg-[var(--cf-surface-3)]/60 hover:text-[var(--cf-text-1)]'
            }`}
          >
            <Settings className="h-[18px] w-[18px]" />
            <span>Settings</span>
          </button>
        </div>
      </nav>

      {/* Mobile Floating Bottom Pill + Floating Document (Import JSON) Button (<640px) */}
      <div className="cf-mobile-bottom-nav sm:hidden fixed left-0 right-0 bottom-0 z-30 flex items-center justify-center gap-3 px-4 pb-[max(14px,env(safe-area-inset-bottom))] pointer-events-none">
        <nav
          aria-label="Primary navigation"
          className="cf-glass-float pointer-events-auto flex items-center gap-1 rounded-full p-1.5"
        >
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = activeTab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onSelectTab(item.id)}
                aria-current={active ? 'page' : undefined}
                className={`relative inline-flex items-center justify-center gap-2 rounded-full px-4 min-h-[44px] text-[13px] font-semibold transition-all cursor-pointer ${
                  active
                    ? 'bg-[var(--cf-cta-bg)] text-[var(--cf-cta-fg)] shadow-sm'
                    : 'text-[var(--cf-text-2)] hover:text-[var(--cf-text-1)]'
                }`}
              >
                <Icon className="h-[18px] w-[18px]" />
                <span>{item.label}</span>
                {item.id === 'clips' && clipsBadgeCount > 0 && (
                  <span
                    className={`inline-flex min-w-[18px] h-[18px] items-center justify-center rounded-full px-1 text-[10px] font-bold tnum ${
                      active
                        ? 'bg-[var(--cf-accent-start)] text-white'
                        : 'bg-[var(--cf-accent-end)] text-white'
                    }`}
                  >
                    {clipsBadgeCount > 99 ? '99+' : clipsBadgeCount}
                  </span>
                )}
              </button>
            );
          })}
        </nav>

        {/* Matches ClipFinderApp.kt: Floating circular document button shown only on Chat tab */}
        {activeTab === 'chat' && (
          <button
            type="button"
            onClick={onImportJson}
            disabled={disableImport}
            aria-label="Import TwitchDownloader chat JSON file"
            title="Import TwitchDownloader chat .json"
            className="cf-glass-float pointer-events-auto inline-flex h-[56px] w-[56px] shrink-0 items-center justify-center rounded-full text-[var(--cf-text-1)] hover:opacity-90 disabled:opacity-50 cursor-pointer"
          >
            <FileJson className="h-5 w-5" />
          </button>
        )}
      </div>
    </>
  );
}
