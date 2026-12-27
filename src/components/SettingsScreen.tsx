import {
  ArrowLeft,
  ChevronDown,
  ChevronUp,
  Clock,
  Filter,
  Flame,
  HardDrive,
  History,
  Info,
  Laptop,
  Moon,
  Sparkles,
  Sun,
  Trash2,
  X,
  Zap,
} from 'lucide-react';
import { useEffect, useState } from 'react';
import {
  APP_VERSION,
  HISTORY_LIMIT_OPTIONS,
  PC_HISTORY_LIMIT_OPTIONS,
  type EffectsLevel,
  type ThemePreference,
  type TuneParams,
} from '../domain/types.ts';
import { getStorageUsage } from '../services/storage.ts';

interface SettingsScreenProps {
  themePreference: ThemePreference;
  effectsLevel: EffectsLevel;
  currentParams: TuneParams;
  suggestedBucketSec: number | null;
  historyLimit: number;
  fastLandscapeExport: boolean;
  onChangeThemePreference: (pref: ThemePreference) => void;
  onSelectEffectsLevel: (level: EffectsLevel) => void;
  onApplyDraft: (draft: {
    params: TuneParams;
    historyLimit: number;
    fastLandscapeExport: boolean;
  }) => void;
  onClearCachedChats: () => Promise<void>;
  onBack: () => void;
}

function formatStorageBytes(bytes: number): string {
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function SettingsScreen({
  themePreference,
  effectsLevel,
  currentParams,
  suggestedBucketSec,
  historyLimit: currentHistoryLimit,
  fastLandscapeExport: currentFastLandscape,
  onChangeThemePreference,
  onSelectEffectsLevel,
  onApplyDraft,
  onClearCachedChats,
  onBack,
}: SettingsScreenProps) {
  const [smartFilter, setSmartFilter] = useState(currentParams.smartFilter);
  const [top, setTop] = useState(String(currentParams.top));
  const [autoBucket, setAutoBucket] = useState(currentParams.autoBucket);
  const [bucket, setBucket] = useState(String(currentParams.bucket));
  const [gap, setGap] = useState(String(currentParams.gap));
  const [maxGap, setMaxGap] = useState(String(currentParams.maxGap));
  const [before, setBefore] = useState(String(currentParams.before));
  const [after, setAfter] = useState(String(currentParams.after));
  const [clampToTimeframe, setClampToTimeframe] = useState(currentParams.clampToTimeframe);
  const [fetchOnlyTimeframe, setFetchOnlyTimeframe] = useState(currentParams.fetchOnlyTimeframe);
  const [historyLimit, setHistoryLimit] = useState(currentHistoryLimit);
  const [fastLandscapeExport, setFastLandscapeExport] = useState(currentFastLandscape);

  const [showAdvancedDetection, setShowAdvancedDetection] = useState(false);
  const [storageUsage, setStorageUsage] = useState<{ usageBytes: number; quotaBytes: number } | null>(null);
  const [isClearingCache, setIsClearingCache] = useState(false);
  const [clearedBanner, setClearedBanner] = useState(false);

  useEffect(() => {
    setSmartFilter(currentParams.smartFilter);
    setTop(String(currentParams.top));
    setAutoBucket(currentParams.autoBucket);
    setBucket(String(currentParams.bucket));
    setGap(String(currentParams.gap));
    setMaxGap(String(currentParams.maxGap));
    setBefore(String(currentParams.before));
    setAfter(String(currentParams.after));
    setClampToTimeframe(currentParams.clampToTimeframe);
    setFetchOnlyTimeframe(currentParams.fetchOnlyTimeframe);
  }, [currentParams]);

  useEffect(() => setHistoryLimit(currentHistoryLimit), [currentHistoryLimit]);
  useEffect(() => setFastLandscapeExport(currentFastLandscape), [currentFastLandscape]);

  useEffect(() => {
    let alive = true;
    getStorageUsage().then((est) => {
      if (alive && est) setStorageUsage(est);
    });
    return () => {
      alive = false;
    };
  }, []);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onBack();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onBack]);

  const toInt = (raw: string, fallback: number, min = 0) => {
    const n = Number.parseInt(raw, 10);
    return Number.isFinite(n) && n >= min ? n : fallback;
  };

  const hasChanges =
    smartFilter !== currentParams.smartFilter ||
    Number.parseInt(top, 10) !== currentParams.top ||
    autoBucket !== currentParams.autoBucket ||
    (!autoBucket && Number.parseInt(bucket, 10) !== currentParams.bucket) ||
    Number.parseInt(gap, 10) !== currentParams.gap ||
    Number.parseInt(maxGap, 10) !== currentParams.maxGap ||
    Number.parseInt(before, 10) !== currentParams.before ||
    Number.parseInt(after, 10) !== currentParams.after ||
    clampToTimeframe !== currentParams.clampToTimeframe ||
    fetchOnlyTimeframe !== currentParams.fetchOnlyTimeframe ||
    historyLimit !== currentHistoryLimit ||
    fastLandscapeExport !== currentFastLandscape;

  const handleApply = () => {
    if (!hasChanges) return;
    onApplyDraft({
      params: {
        smartFilter,
        top: toInt(top, currentParams.top, 1),
        autoBucket,
        bucket: toInt(bucket, currentParams.bucket, 1),
        gap: toInt(gap, currentParams.gap, 0),
        maxGap: toInt(maxGap, currentParams.maxGap, 0),
        before: toInt(before, currentParams.before, 0),
        after: toInt(after, currentParams.after, 0),
        clampToTimeframe,
        fetchOnlyTimeframe,
      },
      historyLimit,
      fastLandscapeExport,
    });
  };

  const handleClearCache = async () => {
    setIsClearingCache(true);
    try {
      await onClearCachedChats();
      setClearedBanner(true);
      const est = await getStorageUsage();
      if (est) setStorageUsage(est);
    } finally {
      setIsClearingCache(false);
    }
  };

  return (
    /* On <1024px: full-screen page matching Android. On >=1024px: right slide-over drawer preserving 3-pane workbench */
    <div
      className="fixed inset-0 z-40 lg:flex lg:justify-end lg:bg-black/35 lg:backdrop-blur-[2px] overflow-y-auto lg:overflow-hidden"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onBack();
      }}
      role="dialog"
      aria-modal="true"
      aria-label="Settings"
    >
      <div className="cf-app-canvas min-h-dvh lg:min-h-0 lg:h-full lg:w-full lg:max-w-[500px] lg:border-l lg:border-[var(--cf-hairline)] lg:shadow-2xl lg:overflow-y-auto cf-pane-scroll pb-12 lg:pb-8">
        {/* Sticky Header */}
        <header className="cf-glass sticky top-0 z-30 border-x-0 border-t-0 px-4 py-3">
          <div className="max-w-2xl mx-auto flex items-center gap-3">
            <button
              type="button"
              onClick={onBack}
              aria-label="Back to ClipFinder"
              className="cf-card lg:hidden inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-full text-[var(--cf-text-1)] cursor-pointer"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
            <h1 className="text-[22px] sm:text-[24px] font-semibold tracking-[-0.02em] text-[var(--cf-text-1)] flex-1 truncate">
              Settings
            </h1>
            <button
              type="button"
              onClick={handleApply}
              disabled={!hasChanges}
              className="cf-cta rounded-full px-5 min-h-[42px] text-[14px] font-semibold disabled:opacity-40 cursor-pointer shrink-0"
            >
              Apply
            </button>
            <button
              type="button"
              onClick={onBack}
              aria-label="Close settings"
              className="hidden lg:inline-flex cf-recessed h-10 w-10 shrink-0 items-center justify-center rounded-full text-[var(--cf-text-1)] cursor-pointer"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </header>

        <main className="max-w-2xl mx-auto px-4 pt-5 space-y-5">
          <p className="text-[12px] text-[var(--cf-text-2)] px-1">
            Appearance saves immediately. Detection &amp; storage updates stay in draft until you click Apply.
          </p>

          {/* Appearance */}
          <section className="space-y-2">
            <h2 className="text-[11px] font-semibold uppercase tracking-[0.08em] text-[var(--cf-text-3)] px-1">
              Appearance
            </h2>
            <div className="cf-card divide-y divide-[var(--cf-hairline)] overflow-hidden">
              <div className="p-4 space-y-3">
                <div className="flex items-center gap-3">
                  <div className="h-9 w-9 shrink-0 rounded-[12px] bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)] flex items-center justify-center">
                    {themePreference === 'dark' ? (
                      <Moon className="h-5 w-5" />
                    ) : themePreference === 'light' ? (
                      <Sun className="h-5 w-5" />
                    ) : (
                      <Laptop className="h-5 w-5" />
                    )}
                  </div>
                  <div className="min-w-0">
                    <p className="text-[15px] font-semibold text-[var(--cf-text-1)]">Theme</p>
                    <p className="text-[12px] text-[var(--cf-text-2)]">
                      Matches OS light/dark automatically unless overridden
                    </p>
                  </div>
                </div>
                <div className="cf-recessed rounded-full p-1 grid grid-cols-3 gap-1">
                  {(['system', 'light', 'dark'] as ThemePreference[]).map((pref) => (
                    <button
                      key={pref}
                      type="button"
                      onClick={() => onChangeThemePreference(pref)}
                      className={`rounded-full min-h-[38px] text-[13px] font-semibold capitalize cursor-pointer transition-colors ${
                        themePreference === pref
                          ? 'bg-[var(--cf-surface-2)] text-[var(--cf-text-1)] shadow-sm'
                          : 'text-[var(--cf-text-2)]'
                      }`}
                    >
                      {pref}
                    </button>
                  ))}
                </div>
              </div>

              {/* Mobile keeps Android 3-tier effects picker; Desktop simplifies to Reduce blur & motion */}
              <div className="lg:hidden p-4 space-y-3">
                <div className="flex items-center gap-3">
                  <div className="h-9 w-9 shrink-0 rounded-[12px] bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)] flex items-center justify-center">
                    <Sparkles className="h-5 w-5" />
                  </div>
                  <div className="min-w-0">
                    <p className="text-[15px] font-semibold text-[var(--cf-text-1)]">Visual effects</p>
                    <p className="text-[12px] text-[var(--cf-text-2)]">
                      Rich uses blur, glow &amp; motion. Balanced keeps shadows. Lite is flat.
                    </p>
                  </div>
                </div>
                <div className="cf-recessed rounded-full p-1 grid grid-cols-3 gap-1">
                  {(['rich', 'balanced', 'lite'] as EffectsLevel[]).map((lvl) => (
                    <button
                      key={lvl}
                      type="button"
                      onClick={() => onSelectEffectsLevel(lvl)}
                      className={`rounded-full min-h-[40px] text-[13px] font-semibold capitalize cursor-pointer transition-colors ${
                        effectsLevel === lvl
                          ? 'bg-[var(--cf-surface-2)] text-[var(--cf-text-1)] shadow-sm'
                          : 'text-[var(--cf-text-2)]'
                      }`}
                    >
                      {lvl}
                    </button>
                  ))}
                </div>
              </div>

              <div className="hidden lg:flex p-4 items-center justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  <div className="h-9 w-9 shrink-0 rounded-[12px] bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)] flex items-center justify-center">
                    <Sparkles className="h-5 w-5" />
                  </div>
                  <div className="min-w-0">
                    <p className="text-[15px] font-semibold text-[var(--cf-text-1)]">Reduce visual effects</p>
                    <p className="text-[12px] text-[var(--cf-text-2)]">
                      Disable translucent glass blur and heavy elevation shadows
                    </p>
                  </div>
                </div>
                <Switch
                  checked={effectsLevel === 'lite'}
                  onChange={(on) => onSelectEffectsLevel(on ? 'lite' : 'rich')}
                  label="Reduce visual effects"
                />
              </div>
            </div>
          </section>

          {/* Storage & History */}
          <section className="space-y-2">
            <h2 className="text-[11px] font-semibold uppercase tracking-[0.08em] text-[var(--cf-text-3)] px-1">
              Storage &amp; History
            </h2>
            <div className="cf-card divide-y divide-[var(--cf-hairline)] overflow-hidden">
              <div className="p-4 space-y-3">
                <div className="flex items-center justify-between gap-3">
                  <div className="flex items-center gap-3">
                    <div className="h-9 w-9 shrink-0 rounded-[12px] bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)] flex items-center justify-center">
                      <History className="h-5 w-5" />
                    </div>
                    <div>
                      <p className="text-[15px] font-semibold text-[var(--cf-text-1)]">History limit</p>
                      <p className="text-[12px] text-[var(--cf-text-2)]">Saved VOD analyses kept in IndexedDB</p>
                    </div>
                  </div>
                  {storageUsage && (
                    <span className="cf-recessed inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-[11px] font-semibold text-[var(--cf-text-2)] tnum shrink-0">
                      <HardDrive className="h-3 w-3" />
                      {formatStorageBytes(storageUsage.usageBytes)}
                    </span>
                  )}
                </div>

                {/* Mobile keeps 5/10/20/50 Android limits; Desktop uses PC-sized 10/25/50/Unlimited */}
                <div className="grid grid-cols-4 gap-2 lg:hidden">
                  {HISTORY_LIMIT_OPTIONS.map((opt) => (
                    <button
                      key={opt}
                      type="button"
                      onClick={() => setHistoryLimit(opt)}
                      className={`rounded-full min-h-[42px] text-[14px] font-semibold tnum cursor-pointer transition-colors ${
                        historyLimit === opt
                          ? 'bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)] ring-1 ring-[var(--cf-accent-end)]/55'
                          : 'cf-recessed text-[var(--cf-text-1)]'
                      }`}
                    >
                      {opt}
                    </button>
                  ))}
                </div>

                <div className="hidden lg:grid grid-cols-4 gap-2">
                  {PC_HISTORY_LIMIT_OPTIONS.map((opt) => (
                    <button
                      key={opt}
                      type="button"
                      onClick={() => setHistoryLimit(opt)}
                      className={`rounded-full min-h-[40px] text-[13px] font-semibold tnum cursor-pointer transition-colors ${
                        historyLimit === opt
                          ? 'bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)] ring-1 ring-[var(--cf-accent-end)]/55'
                          : 'cf-recessed text-[var(--cf-text-1)]'
                      }`}
                    >
                      {opt === 0 ? 'Unlimited' : opt}
                    </button>
                  ))}
                </div>
              </div>

              <div className="p-4 flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <p className="text-[14px] font-semibold text-[var(--cf-text-1)]">Clear cached chats</p>
                  <p className="text-[12px] text-[var(--cf-text-2)]">
                    {clearedBanner
                      ? 'Raw chat caches cleared; saved clips and history cards preserved.'
                      : 'Free IndexedDB space without deleting exported clips or history summaries'}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={handleClearCache}
                  disabled={isClearingCache}
                  className="cf-recessed inline-flex items-center gap-1.5 rounded-full px-3.5 min-h-[40px] text-[12px] font-semibold text-[var(--cf-error-text)] hover:opacity-90 disabled:opacity-50 cursor-pointer shrink-0"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  {isClearingCache ? 'Clearing...' : 'Clear'}
                </button>
              </div>
            </div>
          </section>

          {/* Spike Detection: Core controls visible; low-frequency Android tuning inside collapsible drawer on desktop */}
          <section className="space-y-2">
            <h2 className="text-[11px] font-semibold uppercase tracking-[0.08em] text-[var(--cf-text-3)] px-1">
              Detection Defaults
            </h2>
            <div className="cf-card divide-y divide-[var(--cf-hairline)] overflow-hidden">
              <div className="p-4 flex items-center justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  <div className="h-9 w-9 shrink-0 rounded-[12px] bg-[var(--cf-top-peak-end)]/15 text-[var(--cf-heat-high-text)] flex items-center justify-center">
                    <Filter className="h-5 w-5" />
                  </div>
                  <div className="min-w-0">
                    <p className="text-[15px] font-semibold text-[var(--cf-text-1)]">Smart filter</p>
                    <p className="text-[12px] text-[var(--cf-text-2)]">
                      Down-weights giveaways, greeting raids, and clone spam while boosting organic reactions
                    </p>
                  </div>
                </div>
                <Switch checked={smartFilter} onChange={setSmartFilter} label="Smart filter" />
              </div>

              <NumericSettingRow
                label="Top peaks"
                desc="Maximum ranked moments to return"
                value={top}
                onChange={(v) => setTop(v.replace(/\D/g, ''))}
                icon={<Flame className="h-5 w-5" />}
              />

              <NumericSettingRow
                label="Pre-roll before peak (sec)"
                desc="Default lead-in context included before spikes"
                value={before}
                onChange={(v) => setBefore(v.replace(/\D/g, ''))}
              />
              <NumericSettingRow
                label="Post-roll after peak (sec)"
                desc="Default trailing context included after spikes"
                value={after}
                onChange={(v) => setAfter(v.replace(/\D/g, ''))}
              />

              {/* Collapsible Advanced Detection (always expanded by default on mobile? Let user toggle cleanly on both) */}
              <button
                type="button"
                onClick={() => setShowAdvancedDetection((p) => !p)}
                className="w-full p-4 flex items-center justify-between gap-3 text-left cursor-pointer hover:bg-[var(--cf-surface-3)]/25"
              >
                <div>
                  <p className="text-[14px] font-semibold text-[var(--cf-text-1)]">
                    Advanced detection tuning
                  </p>
                  <p className="text-[12px] text-[var(--cf-text-2)] tnum">
                    Window {autoBucket ? `Auto (${suggestedBucketSec ?? '--'}s)` : `${bucket}s`} · Gap {gap}s · Max gap {maxGap}s
                  </p>
                </div>
                {showAdvancedDetection ? (
                  <ChevronUp className="h-4 w-4 text-[var(--cf-text-2)] shrink-0" />
                ) : (
                  <ChevronDown className="h-4 w-4 text-[var(--cf-text-2)] shrink-0" />
                )}
              </button>

              {showAdvancedDetection && (
                <div className="divide-y divide-[var(--cf-hairline)] bg-[var(--cf-surface-3)]/20">
                  <div className="p-4 space-y-2.5">
                    <div className="flex items-center justify-between gap-3">
                      <div className="flex items-center gap-3 min-w-0">
                        <div className="h-9 w-9 shrink-0 rounded-[12px] bg-[var(--cf-heat-mid)]/15 text-[var(--cf-heat-mid-text)] flex items-center justify-center">
                          <Clock className="h-5 w-5" />
                        </div>
                        <div className="min-w-0">
                          <p className="text-[15px] font-semibold text-[var(--cf-text-1)]">Window size (sec)</p>
                          <p className="text-[12px] text-[var(--cf-text-2)]">
                            Bucket width used to count chat velocity
                          </p>
                        </div>
                      </div>
                      <div className="flex items-center gap-2 shrink-0">
                        <span className="text-[12px] font-semibold text-[var(--cf-text-2)]">Auto</span>
                        <Switch checked={autoBucket} onChange={setAutoBucket} label="Auto window size" />
                      </div>
                    </div>
                    <div className="flex justify-end">
                      <input
                        type="text"
                        inputMode="numeric"
                        aria-label="Window size in seconds"
                        value={autoBucket && suggestedBucketSec ? String(suggestedBucketSec) : bucket}
                        disabled={autoBucket}
                        onChange={(e) => setBucket(e.target.value.replace(/\D/g, ''))}
                        className="cf-recessed w-[92px] h-[44px] rounded-[14px] text-center text-[15px] font-semibold text-[var(--cf-text-1)] tnum disabled:opacity-60"
                      />
                    </div>
                  </div>

                  <NumericSettingRow
                    label="Minimum peak gap (sec)"
                    desc="Keep detected moments at least this far apart"
                    value={gap}
                    onChange={(v) => setGap(v.replace(/\D/g, ''))}
                  />
                  <NumericSettingRow
                    label="Max quiet gap (sec)"
                    desc="0 disables forced coverage across quiet stretches"
                    value={maxGap}
                    onChange={(v) => setMaxGap(v.replace(/\D/g, ''))}
                  />

                  <div className="p-4 flex items-center justify-between gap-3">
                    <div className="min-w-0">
                      <p className="text-[15px] font-semibold text-[var(--cf-text-1)]">Clamp clips to timeframe</p>
                      <p className="text-[12px] text-[var(--cf-text-2)]">
                        Keep pre-roll and post-roll strictly inside the selected range
                      </p>
                    </div>
                    <Switch
                      checked={clampToTimeframe}
                      onChange={setClampToTimeframe}
                      label="Clamp clips to timeframe"
                    />
                  </div>

                  <div className="p-4 flex items-center justify-between gap-3">
                    <div className="min-w-0">
                      <p className="text-[15px] font-semibold text-[var(--cf-text-1)]">Fetch only timeframe chat</p>
                      <p className="text-[12px] text-[var(--cf-text-2)]">
                        Skip downloading chat outside your selected range
                      </p>
                    </div>
                    <Switch
                      checked={fetchOnlyTimeframe}
                      onChange={setFetchOnlyTimeframe}
                      label="Fetch only timeframe chat"
                    />
                  </div>
                </div>
              )}
            </div>
          </section>

          {/* Mobile-only Android Export toggle preserved on <1024px viewports */}
          <section className="space-y-2 lg:hidden">
            <h2 className="text-[11px] font-semibold uppercase tracking-[0.08em] text-[var(--cf-text-3)] px-1">
              Export
            </h2>
            <div className="cf-card p-4 flex items-center justify-between gap-3">
              <div className="flex items-center gap-3 min-w-0">
                <div className="h-9 w-9 shrink-0 rounded-[12px] bg-[var(--cf-success-bg)] text-[var(--cf-success-text)] flex items-center justify-center">
                  <Zap className="h-5 w-5" />
                </div>
                <div className="min-w-0">
                  <p className="text-[15px] font-semibold text-[var(--cf-text-1)]">Fast landscape export</p>
                  <p className="text-[12px] text-[var(--cf-text-2)]">
                    When on, 16:9 Twitch VOD clips use fast lossless browser MP4 remuxing (zero re-encoding, ~2s segment snap).
                  </p>
                </div>
              </div>
              <Switch
                checked={fastLandscapeExport}
                onChange={setFastLandscapeExport}
                label="Fast landscape export"
              />
            </div>
          </section>

          {/* About */}
          <section className="space-y-2">
            <h2 className="text-[11px] font-semibold uppercase tracking-[0.08em] text-[var(--cf-text-3)] px-1">
              About
            </h2>
            <div className="cf-card divide-y divide-[var(--cf-hairline)] overflow-hidden">
              <div className="p-4 flex items-start gap-3">
                <div className="h-9 w-9 shrink-0 rounded-[12px] bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)] flex items-center justify-center">
                  <Info className="h-5 w-5" />
                </div>
                <div className="space-y-1">
                  <p className="text-[15px] font-semibold text-[var(--cf-text-1)]">ClipFinder Web</p>
                  <p className="text-[12px] text-[var(--cf-text-2)]">
                    Analyzes Twitch VOD chat in resumable pages, detects organic moments, previews HLS streams, and exports 16:9 MP4 / 9:16 vertical clips directly in your browser.
                  </p>
                  <p className="text-[12px] font-semibold text-[var(--cf-text-3)] pt-1 tnum">
                    Version {APP_VERSION}
                  </p>
                </div>
              </div>
            </div>
          </section>
        </main>
      </div>
    </div>
  );
}

function NumericSettingRow({
  label,
  desc,
  value,
  onChange,
  icon,
}: {
  label: string;
  desc: string;
  value: string;
  onChange: (val: string) => void;
  icon?: React.ReactNode;
}) {
  return (
    <div className="p-4 flex items-center justify-between gap-3">
      <div className="flex items-center gap-3 min-w-0">
        {icon && (
          <div className="h-9 w-9 shrink-0 rounded-[12px] bg-[var(--cf-surface-3)] text-[var(--cf-text-1)] flex items-center justify-center">
            {icon}
          </div>
        )}
        <div className="min-w-0">
          <p className="text-[15px] font-semibold text-[var(--cf-text-1)]">{label}</p>
          <p className="text-[12px] text-[var(--cf-text-2)]">{desc}</p>
        </div>
      </div>
      <input
        type="text"
        inputMode="numeric"
        aria-label={label}
        value={value}
        onChange={(e) => onChange(e.target.value)}
        className="cf-recessed w-[88px] h-[44px] shrink-0 rounded-[14px] text-center text-[15px] font-semibold text-[var(--cf-text-1)] tnum"
      />
    </div>
  );
}

function Switch({
  checked,
  onChange,
  label,
}: {
  checked: boolean;
  onChange: (next: boolean) => void;
  label: string;
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex h-[32px] w-[52px] shrink-0 items-center rounded-full border transition-colors cursor-pointer ${
        checked
          ? 'bg-[var(--cf-accent-end)] border-[var(--cf-accent-end)]'
          : 'bg-[var(--cf-surface-3)] border-[var(--cf-hairline)]'
      }`}
    >
      <span
        className={`inline-block h-[24px] w-[24px] rounded-full bg-white shadow transition-transform ${
          checked ? 'translate-x-[22px]' : 'translate-x-[3px]'
        }`}
      />
    </button>
  );
}
