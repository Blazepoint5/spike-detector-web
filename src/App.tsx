import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { AlertCircle, X } from 'lucide-react';
import { ChatAnalysisSection, PeakListSection, type ChatTabProps } from './components/ChatTab.tsx';
import { ClipsTab } from './components/ClipsTab.tsx';
import { BatchClipSheet, QualityPickerSheet, TimeframeSheet } from './components/Modals.tsx';
import { Navigation } from './components/Navigation.tsx';
import { SettingsScreen } from './components/SettingsScreen.tsx';
import { StatusPill } from './components/StatusPill.tsx';
import { TopHeaderBar } from './components/TopHeaderBar.tsx';
import { VideoTab } from './components/VideoTab.tsx';
import { findHighestScoringPeakIndex } from './domain/chartMath.ts';
import { serializePeaksCsv, serializePeaksJson, triggerTextDownload } from './domain/exporters.ts';
import {
  extendAnalysisForWindow,
  extendPeaksForWindow,
  findPeaks,
  parseVodId,
  readChatJson,
  sanitizeRangeForLength,
  searchKeywords,
  suggestBucket,
} from './domain/spikeDetector.ts';
import {
  STATUS_BANNER_AUTO_DISMISS_MS,
  clearStaleBannerOnNewAction,
  clearStaleBannerOnTabSwitch,
  createCompletedBanner,
  createIncompleteBanner,
  shouldAutoDismissBanner,
} from './domain/statusBanner.ts';
import {
  isTimeframeActive,
  isTimeframeBoundedInside,
  type Analysis,
  type AppTab,
  type AspectMode,
  type BatchClipTarget,
  type ChatData,
  type ClipQueueJob,
  type ClipsSubTab,
  type EffectsLevel,
  type Peak,
  type SearchSortMode,
  type StatusPillState,
  type StoredClipEntry,
  type ThemePreference,
  type TimeframeRange,
  type TuneParams,
  type VodHistoryEntry,
  type VodInfo,
  type VodQuality,
} from './domain/types.ts';
import {
  createChatLoadSession,
  runChatLoadSession,
  type ChatLoadSession,
} from './services/chatLoader.ts';
import { exportTwitchClipToMp4 } from './services/hlsExporter.ts';
import { trimLocalVideoFile } from './services/localTrim.ts';
import {
  StorageQuotaError,
  clearCachedChats,
  deleteHistoryEntry,
  deleteQueueJob,
  deleteStoredClip,
  enforceHistoryLimit,
  loadCachedChat,
  loadHistoryEntries,
  loadPrefs,
  loadQueueJobs,
  loadStoredClips,
  saveHistoryEntry,
  savePrefs,
  saveQueueJob,
  saveStoredClip,
} from './services/storage.ts';
import {
  buildBatchTargetsFromKeys,
  buildVodStubFromQueueJob,
  didDetectionParamsChange,
  findPreferredPeakAfterRescore,
  getPeakSelectionKey,
  needsReanalyzeAfterTimeframeChange,
  resolveBatchSourceMode,
  resolveSelectedIndicesSet,
  resolveSelectedPeakIndex,
} from './domain/workbenchState.ts';
import {
  fetchVodInfo,
  fetchVodQualities,
  pickPreviewQuality,
} from './services/vodService.ts';

function triggerBlobDownload(blob: Blob, fileName: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = fileName;
  a.rel = 'noopener';
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export default function App() {
  const initialPrefs = useMemo(() => loadPrefs(), []);
  const [themePreference, setThemePreference] = useState<ThemePreference>(
    initialPrefs.themePreference
  );
  const [systemPrefersDark, setSystemPrefersDark] = useState<boolean>(() =>
    typeof window !== 'undefined' && typeof window.matchMedia === 'function'
      ? window.matchMedia('(prefers-color-scheme: dark)').matches
      : false
  );
  const [effectsLevel, setEffectsLevel] = useState<EffectsLevel>(initialPrefs.effectsLevel);
  const [tuneParams, setTuneParams] = useState<TuneParams>(initialPrefs.tuneParams);
  const [historyLimit, setHistoryLimit] = useState(initialPrefs.historyLimit);
  const [fastLandscapeExport, setFastLandscapeExport] = useState(initialPrefs.fastLandscapeExport);

  const [activeTab, setActiveTab] = useState<AppTab>('chat');
  const [clipsSubTab, setClipsSubTab] = useState<ClipsSubTab>('queue');
  const [showSettings, setShowSettings] = useState(false);

  const [vodInput, setVodInput] = useState('');
  const [vodInfo, setVodInfo] = useState<VodInfo | null>(null);
  const [importedFileName, setImportedFileName] = useState<string | null>(null);
  const [chatData, setChatData] = useState<ChatData | null>(null);
  const [analysis, setAnalysis] = useState<Analysis | null>(null);
  const [suggestedBucketSec, setSuggestedBucketSec] = useState<number | null>(null);
  const [timeframe, setTimeframe] = useState<TimeframeRange>({ startSec: null, endSec: null });
  const [chartZoomToTimeframe, setChartZoomToTimeframe] = useState(true);

  const [selectedPeakKey, setSelectedPeakKey] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [activeSearchQuery, setActiveSearchQuery] = useState<string | null>(null);
  const [searchResults, setSearchResults] = useState<Peak[]>([]);
  const [searchSortMode, setSearchSortMode] = useState<SearchSortMode>('rank');
  const [isMultiSelectMode, setIsMultiSelectMode] = useState(false);
  const [selectedPeakKeys, setSelectedPeakKeys] = useState<Set<string>>(new Set());

  // Studio / Clip Editor state
  const [startSec, setStartSec] = useState(0);
  const [endSec, setEndSec] = useState(30);
  const [hasCustomTrim, setHasCustomTrim] = useState(false);
  const [aspectMode, setAspectMode] = useState<AspectMode>('16:9');
  const [activePeakTitle, setActivePeakTitle] = useState('');
  const [activePeakNumber, setActivePeakNumber] = useState<number | null>(null);
  const [qualities, setQualities] = useState<VodQuality[]>([]);
  const [selectedQuality, setSelectedQuality] = useState<VodQuality | null>(null);
  const [previewStreamUrl, setPreviewStreamUrl] = useState<string | null>(null);
  const [previewQualityLabel, setPreviewQualityLabel] = useState('');
  const [isLoadingPreview, setIsLoadingPreview] = useState(false);
  const [isLoadingQualities, setIsLoadingQualities] = useState(false);
  const [previewError, setPreviewError] = useState<string | null>(null);

  // Local file trim state
  const [localFile, setLocalFile] = useState<File | null>(null);
  const [localFileUrl, setLocalFileUrl] = useState<string | null>(null);
  const [localFileResolution, setLocalFileResolution] = useState<string | null>(null);
  const [isTrimmingLocal, setIsTrimmingLocal] = useState(false);
  const [trimStatusText, setTrimStatusText] = useState('');
  const [isExportingRemote, setIsExportingRemote] = useState(false);
  const [remoteExportStatusText, setRemoteExportStatusText] = useState('');

  // Persisted collections
  const [queueJobs, setQueueJobs] = useState<ClipQueueJob[]>([]);
  const [storedClips, setStoredClips] = useState<StoredClipEntry[]>([]);
  const [historyEntries, setHistoryEntries] = useState<VodHistoryEntry[]>([]);

  // Modals
  const [showTimeframeSheet, setShowTimeframeSheet] = useState(false);
  const [showQualitySheet, setShowQualitySheet] = useState(false);
  const [showBatchSheet, setShowBatchSheet] = useState(false);

  // Operation state
  const [isFetchingChat, setIsFetchingChat] = useState(false);
  const [isImportingJson, setIsImportingJson] = useState(false);
  const [failedChunksCount, setFailedChunksCount] = useState(0);
  const [statusPill, setStatusPill] = useState<StatusPillState>({ kind: 'hidden' });
  const [errorText, setErrorText] = useState<string | null>(null);

  const loadSessionRef = useRef<ChatLoadSession | null>(null);
  const chatAbortControllerRef = useRef<AbortController | null>(null);
  const clipAbortControllerRef = useRef<AbortController | null>(null);
  const activeAbortRef = useRef<AbortController | null>(null);
  const timeframeForVodRef = useRef<string | null>(null);
  const fileImportRef = useRef<HTMLInputElement | null>(null);
  const currentHistoryIdRef = useRef<string | null>(null);

  // Track OS prefers-color-scheme when themePreference === 'system'
  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return;
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    setSystemPrefersDark(mq.matches);
    const onChange = (e: MediaQueryListEvent) => setSystemPrefersDark(e.matches);
    mq.addEventListener('change', onChange);
    return () => mq.removeEventListener('change', onChange);
  }, []);

  const isDarkTheme =
    themePreference === 'system' ? systemPrefersDark : themePreference === 'dark';

  // Sync theme & effects attributes on <html>
  useEffect(() => {
    const root = document.documentElement;
    root.classList.toggle('dark', isDarkTheme);
    root.dataset.effects = effectsLevel;
    savePrefs({ themePreference, effectsLevel, tuneParams, historyLimit, fastLandscapeExport });
  }, [isDarkTheme, themePreference, effectsLevel, tuneParams, historyLimit, fastLandscapeExport]);

  // Auto-dismiss transient terminal success/sync banners after a short timeout
  useEffect(() => {
    if (!shouldAutoDismissBanner(statusPill)) return;
    const timer = window.setTimeout(() => {
      setStatusPill((prev) => (prev === statusPill ? { kind: 'hidden' } : prev));
    }, STATUS_BANNER_AUTO_DISMISS_MS);
    return () => window.clearTimeout(timer);
  }, [statusPill]);

  const switchTab = useCallback(
    (nextTab: AppTab) => {
      setActiveTab((curr) => {
        if (curr !== nextTab) {
          setStatusPill((prev) => clearStaleBannerOnTabSwitch(prev));
        }
        return nextTab;
      });
    },
    []
  );

  // Cancel multi-select on Escape when no modal/drawer is covering the workbench
  useEffect(() => {
    if (!isMultiSelectMode || showSettings || showBatchSheet || showTimeframeSheet || showQualitySheet) {
      return;
    }
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setIsMultiSelectMode(false);
        setSelectedPeakKeys(new Set());
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [isMultiSelectMode, showSettings, showBatchSheet, showTimeframeSheet, showQualitySheet]);

  // Hydrate IndexedDB on boot
  useEffect(() => {
    let alive = true;
    (async () => {
      const [hist, clips, jobs] = await Promise.all([
        loadHistoryEntries(),
        loadStoredClips(),
        loadQueueJobs(),
      ]);
      if (!alive) return;
      setHistoryEntries(hist);
      setStoredClips(clips);
      setQueueJobs(jobs);
    })();
    return () => {
      alive = false;
    };
  }, []);

  // Revoke local file blob URL on change/unmount
  useEffect(() => {
    return () => {
      if (localFileUrl) URL.revokeObjectURL(localFileUrl);
    };
  }, [localFileUrl]);

  const effectiveBucketSec = tuneParams.autoBucket
    ? suggestedBucketSec ?? tuneParams.bucket
    : tuneParams.bucket;

  const knownVodLengthSeconds =
    (vodInfo?.lengthSeconds && vodInfo.lengthSeconds > 0 ? vodInfo.lengthSeconds : null) ??
    (analysis?.lengthSeconds && analysis.lengthSeconds > 0 ? analysis.lengthSeconds : null) ??
    (chatData?.videoLength && chatData.videoLength > 0 ? chatData.videoLength : null);

  const isPartialChatFetch =
    chatData !== null && (chatData.fetchedStartSec !== null || chatData.fetchedEndSec !== null);

  const displayedSearchResults = useMemo(() => {
    if (searchSortMode === 'time') {
      return [...searchResults].sort((a, b) => a.t - b.t);
    }
    return searchResults;
  }, [searchResults, searchSortMode]);

  const displayedMoments = useMemo(() => {
    if (activeSearchQuery !== null) return displayedSearchResults;
    return analysis?.peaks ?? [];
  }, [activeSearchQuery, displayedSearchResults, analysis]);

  const selectedPeakIndex = useMemo(
    () => resolveSelectedPeakIndex(displayedMoments, selectedPeakKey),
    [displayedMoments, selectedPeakKey]
  );

  const selectedPeakIndices = useMemo(
    () => resolveSelectedIndicesSet(displayedMoments, selectedPeakKeys),
    [displayedMoments, selectedPeakKeys]
  );

  const needsReanalyzeForTimeframe = useMemo(
    () => needsReanalyzeAfterTimeframeChange(timeframe, chatData),
    [timeframe, chatData]
  );

  const handleStartSecEdit = useCallback((sec: number) => {
    setStartSec(sec);
    setHasCustomTrim(true);
  }, []);

  const handleEndSecEdit = useCallback((sec: number) => {
    setEndSec(sec);
    setHasCustomTrim(true);
  }, []);

  const syncPeakToEditor = useCallback(
    (
      peak: Peak | undefined,
      idx: number,
      info: VodInfo | null = vodInfo,
      opts?: { preserveCustomTrim?: boolean }
    ) => {
      if (!peak) return;
      setSelectedPeakKey(getPeakSelectionKey(peak));
      setActivePeakNumber(idx + 1);
      if (!opts?.preserveCustomTrim) {
        setStartSec(peak.start);
        setEndSec(Math.max(peak.start + 1, peak.end));
        setHasCustomTrim(false);
      }
      setActivePeakTitle(
        peak.topWords
          ? `${peak.topWords}`
          : info?.title
            ? `${info.title} · Peak #${idx + 1}`
            : `Peak #${idx + 1}`
      );
    },
    [vodInfo]
  );

  const rescoreChat = useCallback(
    (
      data: ChatData,
      info: VodInfo | null,
      params: TuneParams,
      tf: TimeframeRange,
      opts?: {
        search?: string | null;
        fileName?: string | null;
        persistHistory?: boolean;
        preserveEditorTrim?: boolean;
      }
    ) => {
      const sanitizedTf = sanitizeRangeForLength(
        tf,
        info?.lengthSeconds && info.lengthSeconds > 0 ? Math.floor(info.lengthSeconds) : null
      );
      const suggested = suggestBucket(data, sanitizedTf.startSec, sanitizedTf.endSec);
      const effBucket = params.autoBucket ? suggested : params.bucket;
      setSuggestedBucketSec(suggested);

      const rawAnalysis = findPeaks(data, {
        bucket: effBucket,
        top: params.top,
        before: params.before,
        after: params.after,
        gap: params.gap,
        smartFilter: params.smartFilter,
        maxGap: params.maxGap,
        rangeStartSec: sanitizedTf.startSec,
        rangeEndSec: sanitizedTf.endSec,
        clampToRange: params.clampToTimeframe,
      });

      const clampEnd = params.clampToTimeframe
        ? sanitizedTf.endSec ?? (info?.lengthSeconds ? Math.floor(info.lengthSeconds) : null)
        : null;
      const extended = extendAnalysisForWindow(rawAnalysis, effBucket, clampEnd);
      setAnalysis(extended);
      setSelectedPeakKeys(new Set());
      setIsMultiSelectMode(false);

      const preserveTrim = Boolean(opts?.preserveEditorTrim);
      const searchQ = opts?.search !== undefined ? opts.search : activeSearchQuery;
      if (searchQ && data.messages.length > 0) {
        const rawHits = searchKeywords(data, searchQ, {
          bucket: effBucket,
          top: params.top,
          before: params.before,
          after: params.after,
          rangeStartSec: sanitizedTf.startSec,
          rangeEndSec: sanitizedTf.endSec,
          clampToRange: params.clampToTimeframe,
        });
        const hits = extendPeaksForWindow(rawHits, effBucket, clampEnd);
        setSearchResults(hits);
        const preferred = findPreferredPeakAfterRescore(hits, selectedPeakKey);
        if (preferred) {
          syncPeakToEditor(preferred.peak, preferred.index, info, {
            preserveCustomTrim: preserveTrim,
          });
        } else {
          setSelectedPeakKey(null);
          setActivePeakNumber(null);
        }
      } else {
        setSearchResults([]);
        const preferred = findPreferredPeakAfterRescore(extended.peaks, selectedPeakKey);
        if (preferred) {
          syncPeakToEditor(preferred.peak, preferred.index, info, {
            preserveCustomTrim: preserveTrim,
          });
        } else {
          setSelectedPeakKey(null);
          setActivePeakNumber(null);
        }
      }

      if (opts?.persistHistory !== false) {
        const topScore = extended.peaks.reduce((m, p) => Math.max(m, p.score), 0);
        const histId = currentHistoryIdRef.current ?? `${info?.vodId ?? 'local'}_${Date.now()}`;
        currentHistoryIdRef.current = histId;
        const entry: VodHistoryEntry = {
          id: histId,
          vodId: info?.vodId ?? 'local',
          title: info?.title || opts?.fileName || importedFileName || 'Imported Chat',
          channelName: info?.channelName || (opts?.fileName ? 'Local JSON' : ''),
          thumbnailUrl: info?.thumbnailUrl || '',
          lengthSeconds: extended.lengthSeconds,
          messageCount: extended.messageCount,
          totalMessageCount: extended.totalMessageCount,
          peakCount: extended.peaks.length,
          topScore,
          bucketSec: effBucket,
          rangeStartSec: extended.rangeStartSec,
          rangeEndSec: extended.rangeEndSec,
          isPartial: data.fetchedStartSec !== null || data.fetchedEndSec !== null,
          coverageFraction: data.coverageFraction ?? 1,
          importedFileName: opts?.fileName ?? importedFileName,
          analyzedAt: Date.now(),
          analysis: extended,
          loadedIntervals: data.loadedIntervals,
          missingIntervals: data.missingIntervals,
        };
        saveHistoryEntry(entry, data, historyLimit)
          .then((updated) => setHistoryEntries(updated))
          .catch((err) => {
            if (err instanceof StorageQuotaError) setErrorText(err.message);
          });
      }
    },
    [activeSearchQuery, historyLimit, importedFileName, selectedPeakKey, syncPeakToEditor]
  );

  const handleAnalyze = useCallback(async () => {
    setErrorText(null);
    setStatusPill((prev) => clearStaleBannerOnNewAction(prev));
    let vodId: string;
    try {
      vodId = parseVodId(vodInput);
    } catch (err) {
      setErrorText(err instanceof Error ? err.message : 'Invalid VOD ID.');
      return;
    }

    chatAbortControllerRef.current?.abort();
    const controller = new AbortController();
    chatAbortControllerRef.current = controller;
    activeAbortRef.current = controller;

    // Clear stale timeframe if switching from a different prior VOD/file
    const effectiveTf =
      timeframeForVodRef.current !== null && timeframeForVodRef.current !== vodId
        ? { startSec: null, endSec: null }
        : timeframe;
    if (effectiveTf !== timeframe) setTimeframe(effectiveTf);
    timeframeForVodRef.current = vodId;

    setIsFetchingChat(true);
    setImportedFileName(null);
    setPreviewStreamUrl(null);
    setPreviewError(null);
    setQualities([]);
    setSelectedQuality(null);
    setFailedChunksCount(0);
    setActiveSearchQuery(null);
    setSearchResults([]);
    setSelectedPeakKey(null);
    setHasCustomTrim(false);
    currentHistoryIdRef.current = `${vodId}_${Date.now()}`;
    setStatusPill({ kind: 'running', text: 'Loading VOD info...', progress: null, cancellable: true });

    try {
      const info = await fetchVodInfo(vodId, controller.signal);
      setVodInfo(info);

      const usePartial = tuneParams.fetchOnlyTimeframe && isTimeframeActive(effectiveTf);
      const session = createChatLoadSession(
        info,
        usePartial ? effectiveTf.startSec : null,
        usePartial ? effectiveTf.endSec : null
      );
      loadSessionRef.current = session;

      const result = await runChatLoadSession(session, controller.signal, (prog) => {
        setStatusPill({
          kind: 'running',
          text: prog.statusText,
          progress: prog.coverageFraction,
          cancellable: true,
        });
      });

      setChatData(result.chatData);
      setFailedChunksCount(result.progress.failedChunks);
      rescoreChat(result.chatData, info, tuneParams, effectiveTf, { search: null, fileName: null });

      if (result.cancelled) {
        setStatusPill(
          createCompletedBanner(
            `Cancelled · ${result.progress.messageCount.toLocaleString()} msgs (${Math.round(result.progress.coverageFraction * 100)}% loaded)`
          )
        );
      } else if (result.progress.failedChunks > 0) {
        setStatusPill(
          createIncompleteBanner(
            `Loaded ${Math.round(result.progress.coverageFraction * 100)}% · ${result.progress.failedChunks} incomplete section(s)`,
            'retry_chunks'
          )
        );
      } else {
        setStatusPill(
          createCompletedBanner(
            `Analyzed ${result.progress.messageCount.toLocaleString()} messages`
          )
        );
      }
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') {
        setStatusPill({ kind: 'hidden' });
      } else {
        setErrorText(err instanceof Error ? err.message : 'Failed to analyze VOD.');
        setStatusPill({ kind: 'hidden' });
      }
    } finally {
      setIsFetchingChat(false);
    }
  }, [vodInput, tuneParams, timeframe, rescoreChat]);

  const handleRetryFailedChunks = useCallback(async () => {
    const session = loadSessionRef.current;
    if (!session) return;
    setErrorText(null);
    chatAbortControllerRef.current?.abort();
    const controller = new AbortController();
    chatAbortControllerRef.current = controller;
    activeAbortRef.current = controller;
    setIsFetchingChat(true);
    setStatusPill({ kind: 'running', text: 'Retrying missing chat sections...', progress: null, cancellable: true });

    try {
      const result = await runChatLoadSession(
        session,
        controller.signal,
        (prog) => {
          setStatusPill({
            kind: 'running',
            text: prog.statusText,
            progress: prog.coverageFraction,
            cancellable: true,
          });
        },
        true
      );
      setChatData(result.chatData);
      setFailedChunksCount(result.progress.failedChunks);
      rescoreChat(result.chatData, session.vodInfo, tuneParams, timeframe);
      if (result.progress.failedChunks > 0) {
        setStatusPill(
          createIncompleteBanner(
            `Loaded ${Math.round(result.progress.coverageFraction * 100)}% · ${result.progress.failedChunks} incomplete section(s)`,
            'retry_chunks'
          )
        );
      } else {
        setStatusPill(
          createCompletedBanner(
            `Loaded ${Math.round(result.progress.coverageFraction * 100)}% of chat`
          )
        );
      }
    } catch (err) {
      if (!(err instanceof DOMException && err.name === 'AbortError')) {
        setErrorText(err instanceof Error ? err.message : 'Retry failed.');
      }
      setStatusPill({ kind: 'hidden' });
    } finally {
      setIsFetchingChat(false);
    }
  }, [rescoreChat, tuneParams, timeframe]);

  const handleCancelOperation = useCallback(() => {
    activeAbortRef.current?.abort();
  }, []);

  const handlePasteVod = useCallback(async () => {
    setErrorText(null);
    try {
      const text = await navigator.clipboard.readText();
      if (text.trim()) setVodInput(text.trim());
    } catch {
      setErrorText('Clipboard access denied by browser. Paste directly into the box.');
    }
  }, []);

  const handleImportJsonFile = useCallback(
    async (file: File) => {
      setErrorText(null);
      setIsImportingJson(true);
      setStatusPill({ kind: 'running', text: `Reading ${file.name}...`, progress: null, cancellable: false });
      try {
        const text = await file.text();
        const data = readChatJson(text);
        loadSessionRef.current = null;
        const effectiveTf =
          timeframeForVodRef.current !== null && timeframeForVodRef.current !== 'local'
            ? { startSec: null, endSec: null }
            : timeframe;
        if (effectiveTf !== timeframe) setTimeframe(effectiveTf);
        timeframeForVodRef.current = 'local';

        setFailedChunksCount(0);
        setVodInfo(null);
        setImportedFileName(file.name);
        setChatData(data);
        setActiveSearchQuery(null);
        setSearchResults([]);
        setSelectedPeakKey(null);
        setHasCustomTrim(false);
        setPreviewStreamUrl(null);
        currentHistoryIdRef.current = `local_${Date.now()}`;
        rescoreChat(data, null, tuneParams, effectiveTf, { search: null, fileName: file.name });
        setStatusPill(
          createCompletedBanner(`Imported ${data.messages.length.toLocaleString()} messages`)
        );
      } catch (err) {
        setErrorText(err instanceof Error ? err.message : 'Failed to import JSON chat file.');
        setStatusPill({ kind: 'hidden' });
      } finally {
        setIsImportingJson(false);
      }
    },
    [rescoreChat, tuneParams, timeframe]
  );

  const handleLoadPreview = useCallback(async () => {
    if (!vodInfo) return;
    setPreviewError(null);
    setIsLoadingPreview(true);
    try {
      const list = qualities.length > 0 ? qualities : await fetchVodQualities(vodInfo.vodId);
      if (qualities.length === 0) setQualities(list);
      const preview = pickPreviewQuality(list);
      const chosen = selectedQuality ?? list[0] ?? null;
      if (chosen && !selectedQuality) setSelectedQuality(chosen);
      if (!preview?.proxiedUrl) throw new Error('No playable preview stream returned.');
      setPreviewStreamUrl(preview.proxiedUrl);
      setPreviewQualityLabel(preview.name || preview.resolution);
    } catch (err) {
      setPreviewError(err instanceof Error ? err.message : 'Could not load HLS preview.');
    } finally {
      setIsLoadingPreview(false);
    }
  }, [vodInfo, qualities, selectedQuality]);

  const handleRefreshQualities = useCallback(async () => {
    if (!vodInfo) return;
    setIsLoadingQualities(true);
    setPreviewError(null);
    try {
      const list = await fetchVodQualities(vodInfo.vodId);
      setQualities(list);
      if (!selectedQuality && list.length > 0) setSelectedQuality(list[0]);
    } catch (err) {
      setErrorText(err instanceof Error ? err.message : 'Failed to fetch qualities.');
    } finally {
      setIsLoadingQualities(false);
    }
  }, [vodInfo, selectedQuality]);

  const handleSelectLocalFile = useCallback((file: File) => {
    setLocalFile(file);
    const url = URL.createObjectURL(file);
    setLocalFileUrl((prev) => {
      if (prev) URL.revokeObjectURL(prev);
      return url;
    });
    setLocalFileResolution(null);
    // Probe real dimensions & duration without upscaling
    const probe = document.createElement('video');
    probe.preload = 'metadata';
    probe.src = url;
    probe.onloadedmetadata = () => {
      if (probe.videoWidth > 0 && probe.videoHeight > 0) {
        setLocalFileResolution(`${probe.videoWidth}×${probe.videoHeight}`);
      }
      if (Number.isFinite(probe.duration) && probe.duration > 0) {
        setEndSec((curr) => Math.min(Math.floor(probe.duration), Math.max(startSec + 4, curr)));
      }
    };
  }, [startSec]);

  const handleTrimLocalFile = useCallback(async () => {
    if (!localFile) return;
    setErrorText(null);
    clipAbortControllerRef.current?.abort();
    const controller = new AbortController();
    clipAbortControllerRef.current = controller;
    activeAbortRef.current = controller;

    setIsTrimmingLocal(true);
    setTrimStatusText('Preparing...');
    setStatusPill({ kind: 'running', text: 'Trimming local video...', progress: 0, cancellable: true });

    try {
      const result = await trimLocalVideoFile({
        file: localFile,
        startSec,
        endSec,
        aspect: aspectMode,
        signal: controller.signal,
        onProgress: (frac, text) => {
          setTrimStatusText(text);
          setStatusPill({ kind: 'running', text, progress: frac, cancellable: true });
        },
      });

      const fileName = `clipfinder_${vodInfo?.vodId ?? 'local'}_${startSec}-${endSec}.${result.fileExtension}`;
      const entry: StoredClipEntry = {
        id: `clip_${Date.now()}`,
        vodId: vodInfo?.vodId ?? 'local',
        vodTitle: vodInfo?.title || localFile.name,
        channelName: vodInfo?.channelName || 'Local file',
        thumbnailUrl: vodInfo?.thumbnailUrl || '',
        clipLabel: activePeakTitle || `Clip ${startSec}s–${endSec}s`,
        startSec,
        endSec,
        durationSec: result.durationSec,
        aspect: aspectMode,
        outputResolution: `${result.outputWidth}×${result.outputHeight}`,
        mimeType: result.mimeType,
        fileSizeBytes: result.blob.size,
        fileName,
        sourceType: 'local_file',
        saved: false,
        createdAt: Date.now(),
        blob: result.blob,
      };

      triggerBlobDownload(result.blob, fileName);
      try {
        await saveStoredClip(entry);
        setStoredClips((prev) => [entry, ...prev]);
      } catch (storageErr) {
        if (storageErr instanceof StorageQuotaError) {
          setErrorText(`${storageErr.message} Your clip was downloaded directly.`);
        }
      }

      setStatusPill(
        createCompletedBanner(
          `Trimmed ${result.outputWidth}×${result.outputHeight} ${result.fileExtension.toUpperCase()}`
        )
      );
    } catch (err) {
      if (!(err instanceof DOMException && err.name === 'AbortError')) {
        setErrorText(err instanceof Error ? err.message : 'Local video trimming failed.');
      }
      setStatusPill({ kind: 'hidden' });
    } finally {
      setIsTrimmingLocal(false);
      setTrimStatusText('');
    }
  }, [localFile, startSec, endSec, aspectMode, vodInfo, activePeakTitle]);

  const handleCreateRemoteClip = useCallback(async () => {
    if (!vodInfo) return;
    setErrorText(null);
    clipAbortControllerRef.current?.abort();
    const controller = new AbortController();
    clipAbortControllerRef.current = controller;
    activeAbortRef.current = controller;

    setIsExportingRemote(true);
    setRemoteExportStatusText('Fetching qualities...');
    setStatusPill({ kind: 'running', text: 'Preparing MP4 clip...', progress: 0.02, cancellable: true });

    try {
      const list = qualities.length > 0 ? qualities : await fetchVodQualities(vodInfo.vodId, controller.signal);
      if (qualities.length === 0) setQualities(list);
      const preferred = selectedQuality ?? list[0] ?? null;
      if (preferred && !selectedQuality) setSelectedQuality(preferred);

      const result = await exportTwitchClipToMp4({
        qualities: list,
        preferredQuality: preferred,
        startSec,
        endSec,
        aspect: aspectMode,
        fastLandscapeExport,
        signal: controller.signal,
        onProgress: (frac, text) => {
          setRemoteExportStatusText(text);
          setStatusPill({ kind: 'running', text, progress: frac, cancellable: true });
        },
      });

      const fileName = `clipfinder_${vodInfo.vodId}_${Math.floor(result.actualStartSec)}-${Math.floor(result.actualEndSec)}.${result.fileExtension}`;
      const resLabel =
        result.outputWidth > 0 && result.outputHeight > 0
          ? `${result.outputWidth}×${result.outputHeight}`
          : result.qualityUsed.resolution || 'Source';

      const entry: StoredClipEntry = {
        id: `clip_${Date.now()}`,
        vodId: vodInfo.vodId,
        vodTitle: vodInfo.title,
        channelName: vodInfo.channelName,
        thumbnailUrl: vodInfo.thumbnailUrl,
        clipLabel: activePeakTitle || `Clip ${Math.floor(result.actualStartSec)}s–${Math.floor(result.actualEndSec)}s`,
        startSec: result.actualStartSec,
        endSec: result.actualEndSec,
        durationSec: result.durationSec,
        aspect: aspectMode,
        outputResolution: resLabel,
        mimeType: result.mimeType,
        fileSizeBytes: result.blob.size,
        fileName,
        sourceType: 'remote_vod',
        saved: false,
        createdAt: Date.now(),
        blob: result.blob,
      };

      triggerBlobDownload(result.blob, fileName);
      try {
        await saveStoredClip(entry);
        setStoredClips((prev) => [entry, ...prev]);
      } catch (storageErr) {
        if (storageErr instanceof StorageQuotaError) {
          setErrorText(`${storageErr.message} Your clip was downloaded directly.`);
        }
      }

      const modeNote = result.method === 'remux_16_9' ? 'MP4 remux' : result.fileExtension.toUpperCase();
      setStatusPill(
        createCompletedBanner(
          `Exported ${resLabel} ${modeNote} (${Math.round(result.durationSec)}s)`
        )
      );
    } catch (err) {
      if (!(err instanceof DOMException && err.name === 'AbortError')) {
        setErrorText(err instanceof Error ? err.message : 'Failed to create clip from Twitch VOD.');
      }
      setStatusPill({ kind: 'hidden' });
    } finally {
      setIsExportingRemote(false);
      setRemoteExportStatusText('');
    }
  }, [vodInfo, qualities, selectedQuality, startSec, endSec, aspectMode, fastLandscapeExport, activePeakTitle]);

  const handleApplySettings = useCallback(
    (draft: { params: TuneParams; historyLimit: number; fastLandscapeExport: boolean }) => {
      const detectionChanged = didDetectionParamsChange(tuneParams, draft.params);
      setTuneParams(draft.params);
      setHistoryLimit(draft.historyLimit);
      setFastLandscapeExport(draft.fastLandscapeExport);
      enforceHistoryLimit(draft.historyLimit)
        .then((list) => setHistoryEntries(list))
        .catch(() => {});
      if (chatData && detectionChanged) {
        // Re-score cached chat without re-downloading!
        rescoreChat(chatData, vodInfo, draft.params, timeframe, {
          preserveEditorTrim: hasCustomTrim,
        });
        setStatusPill(createCompletedBanner('Re-scored cached chat with new settings'));
      }
      setShowSettings(false);
    },
    [tuneParams, chatData, vodInfo, timeframe, hasCustomTrim, rescoreChat]
  );

  const handleApplyInlineDetection = useCallback(
    (nextParams: TuneParams) => {
      setTuneParams(nextParams);
      if (chatData) {
        rescoreChat(chatData, vodInfo, nextParams, timeframe, {
          preserveEditorTrim: hasCustomTrim,
        });
        setStatusPill(createCompletedBanner('Re-scored cached chat with updated filters'));
      }
    },
    [chatData, vodInfo, timeframe, hasCustomTrim, rescoreChat]
  );

  const handleApplyDefaultPadding = useCallback(
    (beforeSec: number, afterSec: number) => {
      const nextParams: TuneParams = { ...tuneParams, before: beforeSec, after: afterSec };
      setTuneParams(nextParams);
      if (chatData) {
        rescoreChat(chatData, vodInfo, nextParams, timeframe, {
          preserveEditorTrim: hasCustomTrim,
        });
        setStatusPill(
          createCompletedBanner(`Updated default padding (-${beforeSec}s / +${afterSec}s)`)
        );
      }
    },
    [tuneParams, chatData, vodInfo, timeframe, hasCustomTrim, rescoreChat]
  );

  const handleExportCsv = useCallback(() => {
    const highestIdx = findHighestScoringPeakIndex(displayedMoments);
    const csv = serializePeaksCsv(displayedMoments, vodInfo, effectiveBucketSec, highestIdx);
    triggerTextDownload(
      csv,
      `clipfinder_${vodInfo?.vodId ?? 'peaks'}.csv`,
      'text/csv;charset=utf-8'
    );
  }, [displayedMoments, vodInfo, effectiveBucketSec]);

  const handleExportJson = useCallback(() => {
    const highestIdx = findHighestScoringPeakIndex(displayedMoments);
    const json = serializePeaksJson(displayedMoments, vodInfo, effectiveBucketSec, highestIdx);
    triggerTextDownload(
      json,
      `clipfinder_${vodInfo?.vodId ?? 'peaks'}.json`,
      'application/json;charset=utf-8'
    );
  }, [displayedMoments, vodInfo, effectiveBucketSec]);

  const handleLoadHistory = useCallback(
    async (entry: VodHistoryEntry) => {
      setErrorText(null);
      setStatusPill((prev) => clearStaleBannerOnNewAction(prev));
      currentHistoryIdRef.current = entry.id;
      const info: VodInfo | null =
        entry.vodId !== 'local'
          ? {
              vodId: entry.vodId,
              title: entry.title,
              channelName: entry.channelName,
              thumbnailUrl: entry.thumbnailUrl,
              lengthSeconds: entry.lengthSeconds,
            }
          : null;
      setVodInfo(info);
      if (info) setVodInput(info.vodId);
      setImportedFileName(entry.importedFileName ?? null);
      timeframeForVodRef.current = entry.vodId === 'local' ? 'local' : entry.vodId;
      setTimeframe({ startSec: entry.rangeStartSec, endSec: entry.rangeEndSec });
      setAnalysis(entry.analysis);
      setActiveSearchQuery(null);
      setSearchResults([]);
      setSelectedPeakKey(null);
      setHasCustomTrim(false);
      if (entry.analysis.peaks.length > 0) {
        syncPeakToEditor(entry.analysis.peaks[0], 0, info);
      }
      const cached = await loadCachedChat(entry.id);
      setChatData(cached);
      setSuggestedBucketSec(entry.bucketSec);
      setActiveTab('chat');
      setStatusPill(
        createCompletedBanner(
          cached ? 'Loaded cached analysis' : 'Loaded history summary (re-analyze for search)'
        )
      );
    },
    [syncPeakToEditor]
  );

  const handleQueueBatch = useCallback(
    async (targets: BatchClipTarget[], aspect: AspectMode, quality: VodQuality | null) => {
      const sourceMode = resolveBatchSourceMode(vodInfo, localFile);
      if (sourceMode === 'none') return;

      const now = Date.now();
      const newJobs: ClipQueueJob[] = targets.map((t, i) => ({
        jobId: `job_${now}_${i}_${t.peakIndex}`,
        vodId: vodInfo?.vodId ?? 'local',
        vodTitle: vodInfo?.title || localFile?.name || importedFileName || 'Clip plan',
        channelName: vodInfo?.channelName || (sourceMode === 'local_file' ? 'Local file' : ''),
        thumbnailUrl: vodInfo?.thumbnailUrl || '',
        clipLabel: `Peak #${t.rank}`,
        startSec: t.startSec,
        endSec: t.endSec,
        aspect,
        qualityPreferred: quality?.name,
        qualityResolution: quality?.resolution ?? '',
        qualityName: sourceMode === 'local_file' ? 'Local source' : quality?.name ?? 'Source',
        status: 'queued',
        progressText: 'Waiting in queue...',
        progressFraction: null,
        sourceType: sourceMode,
        createdAt: now + i,
      }));
      for (const j of newJobs) {
        await saveQueueJob(j).catch(() => {});
      }
      setQueueJobs((prev) => [...newJobs, ...prev]);
      setIsMultiSelectMode(false);
      setSelectedPeakKeys(new Set());
      setClipsSubTab('queue');
      switchTab('clips');

      clipAbortControllerRef.current?.abort();
      const controller = new AbortController();
      clipAbortControllerRef.current = controller;
      activeAbortRef.current = controller;

      const updateJob = async (jobId: string, patch: Partial<ClipQueueJob>) => {
        setQueueJobs((prev) => {
          const updated = prev.map((j) => (j.jobId === jobId ? { ...j, ...patch } : j));
          const target = updated.find((j) => j.jobId === jobId);
          if (target) saveQueueJob(target).catch(() => {});
          return updated;
        });
      };

      if (sourceMode === 'local_file' && localFile) {
        setIsTrimmingLocal(true);
        let doneCount = 0;
        try {
          for (const job of newJobs) {
            if (controller.signal.aborted) {
              await updateJob(job.jobId, {
                status: 'failed',
                progressText: 'Cancelled',
                progressFraction: null,
              });
              continue;
            }
            await updateJob(job.jobId, {
              status: 'cutting',
              progressText: 'Starting trim...',
              progressFraction: 0.02,
            });
            setStatusPill({
              kind: 'running',
              text: `Batch ${doneCount + 1}/${newJobs.length}: ${job.clipLabel}`,
              progress: doneCount / newJobs.length,
              cancellable: true,
            });

            try {
              const res = await trimLocalVideoFile({
                file: localFile,
                startSec: job.startSec,
                endSec: job.endSec,
                aspect: job.aspect,
                signal: controller.signal,
                onProgress: (frac, text) => {
                  setQueueJobs((prev) =>
                    prev.map((j) =>
                      j.jobId === job.jobId
                        ? { ...j, status: 'cutting', progressText: text, progressFraction: frac }
                        : j
                    )
                  );
                  setStatusPill({
                    kind: 'running',
                    text: `Batch ${doneCount + 1}/${newJobs.length} (${job.clipLabel}): ${text}`,
                    progress: (doneCount + frac) / newJobs.length,
                    cancellable: true,
                  });
                },
              });

              const fileName = `clipfinder_local_${Math.floor(job.startSec)}-${Math.floor(job.endSec)}.${res.fileExtension}`;
              const clipEntry: StoredClipEntry = {
                id: `clip_${Date.now()}_${job.jobId}`,
                vodId: 'local',
                vodTitle: localFile.name,
                channelName: 'Local file',
                thumbnailUrl: '',
                clipLabel: `${job.clipLabel} · ${localFile.name}`,
                startSec: job.startSec,
                endSec: job.endSec,
                durationSec: res.durationSec,
                aspect: job.aspect,
                outputResolution: `${res.outputWidth}×${res.outputHeight}`,
                mimeType: res.mimeType,
                fileSizeBytes: res.blob.size,
                fileName,
                sourceType: 'local_file',
                saved: false,
                createdAt: Date.now(),
                blob: res.blob,
              };

              triggerBlobDownload(res.blob, fileName);
              try {
                await saveStoredClip(clipEntry);
                setStoredClips((prev) => [clipEntry, ...prev]);
              } catch (storageErr) {
                if (storageErr instanceof StorageQuotaError) {
                  setErrorText(`${storageErr.message} Your clip was downloaded directly.`);
                }
              }
              await deleteQueueJob(job.jobId);
              setQueueJobs((prev) => prev.filter((j) => j.jobId !== job.jobId));
              doneCount++;
            } catch (jobErr) {
              if (jobErr instanceof DOMException && jobErr.name === 'AbortError') {
                await updateJob(job.jobId, {
                  status: 'failed',
                  progressText: 'Cancelled',
                  progressFraction: null,
                });
              } else {
                await updateJob(job.jobId, {
                  status: 'failed',
                  progressText: 'Trim failed',
                  progressFraction: null,
                  errorMessage: jobErr instanceof Error ? jobErr.message : 'Trim failed.',
                });
              }
            }
          }
          setStatusPill(
            doneCount < newJobs.length
              ? createIncompleteBanner(
                  `Batch finished: ${doneCount}/${newJobs.length} clip(s) trimmed`
                )
              : createCompletedBanner(
                  `Batch finished: ${doneCount}/${newJobs.length} clip(s) trimmed`
                )
          );
        } finally {
          setIsTrimmingLocal(false);
          setTrimStatusText('');
        }
        return;
      }

      if (!vodInfo) return;
      setIsExportingRemote(true);

      try {
        const list = qualities.length > 0 ? qualities : await fetchVodQualities(vodInfo.vodId, controller.signal);
        if (qualities.length === 0) setQualities(list);
        const chosen = quality ?? selectedQuality ?? list[0] ?? null;

        let doneCount = 0;
        for (const job of newJobs) {
          if (controller.signal.aborted) {
            await updateJob(job.jobId, {
              status: 'failed',
              progressText: 'Cancelled',
              progressFraction: null,
            });
            continue;
          }
          await updateJob(job.jobId, {
            status: 'downloading',
            progressText: 'Starting...',
            progressFraction: 0.02,
          });
          setStatusPill({
            kind: 'running',
            text: `Batch ${doneCount + 1}/${newJobs.length}: ${job.clipLabel}`,
            progress: doneCount / newJobs.length,
            cancellable: true,
          });

          try {
            const res = await exportTwitchClipToMp4({
              qualities: list,
              preferredQuality: chosen,
              startSec: job.startSec,
              endSec: job.endSec,
              aspect: job.aspect,
              fastLandscapeExport,
              signal: controller.signal,
              onProgress: (frac, text) => {
                setQueueJobs((prev) =>
                  prev.map((j) =>
                    j.jobId === job.jobId
                      ? {
                          ...j,
                          status: frac > 0.55 ? 'cutting' : 'downloading',
                          progressText: text,
                          progressFraction: frac,
                        }
                      : j
                  )
                );
                setStatusPill({
                  kind: 'running',
                  text: `Batch ${doneCount + 1}/${newJobs.length} (${job.clipLabel}): ${text}`,
                  progress: (doneCount + frac) / newJobs.length,
                  cancellable: true,
                });
              },
            });

            const fileName = `clipfinder_${vodInfo.vodId}_${Math.floor(res.actualStartSec)}-${Math.floor(res.actualEndSec)}.${res.fileExtension}`;
            const resLabel =
              res.outputWidth > 0 && res.outputHeight > 0
                ? `${res.outputWidth}×${res.outputHeight}`
                : res.qualityUsed.resolution || 'Source';

            const clipEntry: StoredClipEntry = {
              id: `clip_${Date.now()}_${job.jobId}`,
              vodId: vodInfo.vodId,
              vodTitle: vodInfo.title,
              channelName: vodInfo.channelName,
              thumbnailUrl: vodInfo.thumbnailUrl,
              clipLabel: `${job.clipLabel} · ${vodInfo.title}`,
              startSec: res.actualStartSec,
              endSec: res.actualEndSec,
              durationSec: res.durationSec,
              aspect: job.aspect,
              outputResolution: resLabel,
              mimeType: res.mimeType,
              fileSizeBytes: res.blob.size,
              fileName,
              sourceType: 'remote_vod',
              saved: false,
              createdAt: Date.now(),
              blob: res.blob,
            };

            triggerBlobDownload(res.blob, fileName);
            try {
              await saveStoredClip(clipEntry);
              setStoredClips((prev) => [clipEntry, ...prev]);
            } catch (storageErr) {
              if (storageErr instanceof StorageQuotaError) {
                setErrorText(`${storageErr.message} Your clip was downloaded directly.`);
              }
            }
            await deleteQueueJob(job.jobId);
            setQueueJobs((prev) => prev.filter((j) => j.jobId !== job.jobId));
            doneCount++;
          } catch (jobErr) {
            if (jobErr instanceof DOMException && jobErr.name === 'AbortError') {
              await updateJob(job.jobId, {
                status: 'failed',
                progressText: 'Cancelled',
                progressFraction: null,
              });
            } else {
              await updateJob(job.jobId, {
                status: 'failed',
                progressText: 'Export failed',
                progressFraction: null,
                errorMessage: jobErr instanceof Error ? jobErr.message : 'Export failed.',
              });
            }
          }
        }

        setStatusPill(
          doneCount < newJobs.length
            ? createIncompleteBanner(
                `Batch finished: ${doneCount}/${newJobs.length} clip(s) exported`
              )
            : createCompletedBanner(
                `Batch finished: ${doneCount}/${newJobs.length} clip(s) exported`
              )
        );
      } catch (err) {
        if (!(err instanceof DOMException && err.name === 'AbortError')) {
          setErrorText(err instanceof Error ? err.message : 'Batch export failed.');
        }
        setStatusPill({ kind: 'hidden' });
      } finally {
        setIsExportingRemote(false);
        setRemoteExportStatusText('');
      }
    },
    [vodInfo, localFile, importedFileName, qualities, selectedQuality, fastLandscapeExport, switchTab]
  );

  const isBusy = isFetchingChat || isImportingJson || isTrimmingLocal || isExportingRemote;
  const clipsBadgeCount =
    queueJobs.filter((j) => j.status !== 'failed').length +
    storedClips.filter((c) => !c.saved).length;

  const chatProps: ChatTabProps = {
    vodInput,
    onVodInputChange: setVodInput,
    onPasteVod: handlePasteVod,
    onAnalyze: handleAnalyze,
    onImportJson: () => fileImportRef.current?.click(),
    isFetchingChat,
    isBusy,
    failedChunksCount,
    onRetryFailedChunks: handleRetryFailedChunks,
    timeframe,
    knownVodLengthSeconds,
    isPartialChatFetch,
    needsReanalyzeForTimeframe,
    onOpenTimeframe: () => setShowTimeframeSheet(true),
    onClearTimeframe: () => {
      const next: TimeframeRange = { startSec: null, endSec: null };
      timeframeForVodRef.current = vodInfo?.vodId ?? (importedFileName ? 'local' : null);
      setTimeframe(next);
      if (chatData && isTimeframeBoundedInside(next, chatData)) {
        rescoreChat(chatData, vodInfo, tuneParams, next);
      }
    },
    onOpenSettings: () => setShowSettings(true),
    vodInfo,
    importedFileName,
    chatData,
    analysis,
    tuneParams,
    effectiveBucketSec,
    onApplyInlineDetection: handleApplyInlineDetection,
    chartZoomToTimeframe,
    onToggleZoom: setChartZoomToTimeframe,
    selectedPeakIndex,
    onSelectPeak: (idx) => syncPeakToEditor(displayedMoments[idx], idx),
    searchQuery,
    activeSearchQuery,
    searchSortMode,
    onSearchQueryChange: setSearchQuery,
    onRunSearch: (qOverride) => {
      const q = (qOverride ?? searchQuery).trim();
      if (!q || !chatData) return;
      setSearchQuery(q);
      setActiveSearchQuery(q);
      const clampEnd = tuneParams.clampToTimeframe
        ? timeframe.endSec ?? (knownVodLengthSeconds ? Math.floor(knownVodLengthSeconds) : null)
        : null;
      const raw = searchKeywords(chatData, q, {
        bucket: effectiveBucketSec,
        top: tuneParams.top,
        before: tuneParams.before,
        after: tuneParams.after,
        rangeStartSec: timeframe.startSec,
        rangeEndSec: timeframe.endSec,
        clampToRange: tuneParams.clampToTimeframe,
      });
      const hits = extendPeaksForWindow(raw, effectiveBucketSec, clampEnd);
      setSearchResults(hits);
      if (hits.length > 0) syncPeakToEditor(hits[0], 0);
    },
    onClearSearch: () => {
      setSearchQuery('');
      setActiveSearchQuery(null);
      setSearchResults([]);
      if (analysis && analysis.peaks.length > 0) syncPeakToEditor(analysis.peaks[0], 0);
    },
    onSearchSortChange: setSearchSortMode,
    displayedMoments,
    isMultiSelectMode,
    selectedPeakIndices,
    onToggleMultiSelect: () => {
      setIsMultiSelectMode((prev) => !prev);
      setSelectedPeakKeys(new Set());
    },
    onToggleCheckPeak: (idx) => {
      const target = displayedMoments[idx];
      if (!target) return;
      const key = getPeakSelectionKey(target);
      setSelectedPeakKeys((prev) => {
        const next = new Set(prev);
        if (next.has(key)) next.delete(key);
        else next.add(key);
        return next;
      });
    },
    onSelectAllOrClear: () => {
      const allKeys = displayedMoments.map(getPeakSelectionKey);
      const allSelected =
        allKeys.length > 0 && allKeys.every((k) => selectedPeakKeys.has(k));
      setSelectedPeakKeys(allSelected ? new Set() : new Set(allKeys));
    },
    onOpenBatchSheet: () => setShowBatchSheet(true),
    onPlayPeak: (idx) => {
      syncPeakToEditor(displayedMoments[idx], idx);
      switchTab('video');
      if (vodInfo && !previewStreamUrl && !localFile) {
        handleLoadPreview();
      }
    },
    onClipPeak: (idx) => {
      syncPeakToEditor(displayedMoments[idx], idx);
      switchTab('video');
    },
    onExportCsv: handleExportCsv,
    onExportJson: handleExportJson,
    hasCachedChat: Boolean(chatData?.messages.length),
  };

  const batchTargets = useMemo(
    () => buildBatchTargetsFromKeys(displayedMoments, selectedPeakKeys),
    [displayedMoments, selectedPeakKeys]
  );

  return (
    <div className="cf-app-canvas min-h-dvh lg:h-dvh lg:overflow-hidden">
      <input
        ref={fileImportRef}
        type="file"
        accept=".json,application/json"
        className="hidden"
        onChange={(e) => {
          const f = e.target.files?.[0];
          if (f) handleImportJsonFile(f);
          e.target.value = '';
        }}
      />

      <Navigation
        activeTab={activeTab}
        isSettingsOpen={showSettings}
        onSelectTab={(tab) => {
          setShowSettings(false);
          switchTab(tab);
        }}
        clipsBadgeCount={clipsBadgeCount}
        onImportJson={() => fileImportRef.current?.click()}
        onOpenSettings={() => setShowSettings(true)}
        disableImport={isBusy}
      />

      {/* Main Content Shell: padded bottom on mobile for floating nav, left rail on >=640px, locked to viewport height on >=1024px */}
      <div className="cf-main-shell sm:pl-[76px] pb-28 sm:pb-6 lg:pb-0 min-h-dvh lg:h-full lg:min-h-0 flex flex-col">
        <div className="max-w-[1440px] w-full mx-auto flex-1 min-h-0 flex flex-col">
          <TopHeaderBar onOpenSettings={() => setShowSettings(true)} />

          {/* Status & Error Banners */}
          {(statusPill.kind !== 'hidden' || errorText) && (
            <div className="px-4 sm:px-5 pb-3 space-y-2 shrink-0">
              {statusPill.kind !== 'hidden' && (
                <StatusPill
                  state={statusPill}
                  onCancel={handleCancelOperation}
                  onDismiss={() => setStatusPill({ kind: 'hidden' })}
                  onRetry={handleRetryFailedChunks}
                />
              )}
              {errorText && (
                <div
                  role="alert"
                  className="cf-card flex items-start gap-2.5 p-3.5 border border-[var(--cf-error)]/40 bg-[var(--cf-error-bg)]"
                >
                  <AlertCircle className="h-5 w-5 text-[var(--cf-error-text)] shrink-0 mt-0.5" />
                  <p className="text-[13px] font-medium text-[var(--cf-error-text)] flex-1 break-words">
                    {errorText}
                  </p>
                  <button
                    type="button"
                    onClick={() => setErrorText(null)}
                    aria-label="Dismiss error"
                    className="inline-flex h-8 w-8 items-center justify-center rounded-full text-[var(--cf-error-text)] cursor-pointer shrink-0"
                  >
                    <X className="h-4 w-4" />
                  </button>
                </div>
              )}
            </div>
          )}

          {/* Responsive Panes:
              - <640px: Single column matching Android screenshots
              - 640-1023px: Two panes on Chat tab (analysis | peaks)
              - >=1024px: Locked 3-pane workbench (analysis | peak list | clip editor) with independent scroll */}
          <main
            className={
              activeTab === 'chat'
                ? 'px-4 sm:px-5 lg:px-0 flex-1 min-h-0 flex flex-col'
                : 'px-4 sm:px-5 flex-1 min-h-0 lg:overflow-y-auto cf-pane-scroll lg:py-4'
            }
          >
            {activeTab === 'chat' && (
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-[minmax(290px,1.05fr)_minmax(290px,0.95fr)_minmax(316px,1fr)] gap-5 lg:gap-0 lg:flex-1 lg:min-h-0 lg:items-stretch lg:divide-x lg:divide-[var(--cf-hairline)]">
                <div className="min-w-0 lg:h-full lg:min-h-0 lg:overflow-y-auto lg:overscroll-y-contain cf-pane-scroll lg:px-5 lg:py-4 lg:transform-gpu">
                  <ChatAnalysisSection {...chatProps} />
                </div>
                <div className="min-w-0 lg:h-full lg:min-h-0 lg:overflow-y-auto lg:overscroll-y-contain cf-pane-scroll lg:px-5 lg:pb-4 lg:transform-gpu">
                  <PeakListSection {...chatProps} />
                </div>
                <div className="hidden lg:block min-w-0 lg:h-full lg:min-h-0 lg:overflow-y-auto lg:overscroll-y-contain cf-pane-scroll lg:px-5 lg:py-4 lg:transform-gpu">
                  <VideoTab
                    vodInfo={vodInfo}
                    activeTitle={activePeakTitle}
                    activePeakNumber={activePeakNumber}
                    startSec={startSec}
                    endSec={endSec}
                    onStartSecChange={handleStartSecEdit}
                    onEndSecChange={handleEndSecEdit}
                    aspectMode={aspectMode}
                    onAspectModeChange={setAspectMode}
                    qualities={qualities}
                    selectedQuality={selectedQuality}
                    previewStreamUrl={previewStreamUrl}
                    previewQualityLabel={previewQualityLabel}
                    isLoadingPreview={isLoadingPreview}
                    previewError={previewError}
                    onLoadPreview={handleLoadPreview}
                    onOpenQualitySheet={() => {
                      setShowQualitySheet(true);
                      if (qualities.length === 0) handleRefreshQualities();
                    }}
                    localFile={localFile}
                    localFileUrl={localFileUrl}
                    localFileResolution={localFileResolution}
                    onSelectLocalFile={handleSelectLocalFile}
                    onClearLocalFile={() => {
                      setLocalFile(null);
                      setLocalFileUrl(null);
                      setLocalFileResolution(null);
                    }}
                    onTrimLocalFile={handleTrimLocalFile}
                    isTrimmingLocal={isTrimmingLocal}
                    trimStatusText={trimStatusText}
                    onCreateRemoteClip={handleCreateRemoteClip}
                    isExportingRemote={isExportingRemote}
                    remoteExportStatusText={remoteExportStatusText}
                    fastLandscapeExport={fastLandscapeExport}
                    preRollSec={tuneParams.before}
                    postRollSec={tuneParams.after}
                    onApplyDefaultPadding={handleApplyDefaultPadding}
                    onExportPeaksCsv={handleExportCsv}
                    onExportPeaksJson={handleExportJson}
                    hasPeaks={displayedMoments.length > 0}
                  />
                </div>
              </div>
            )}

            {activeTab === 'video' && (
              <div className="max-w-3xl mx-auto">
                <VideoTab
                  vodInfo={vodInfo}
                  activeTitle={activePeakTitle}
                  activePeakNumber={activePeakNumber}
                  startSec={startSec}
                  endSec={endSec}
                  onStartSecChange={handleStartSecEdit}
                  onEndSecChange={handleEndSecEdit}
                  aspectMode={aspectMode}
                  onAspectModeChange={setAspectMode}
                  qualities={qualities}
                  selectedQuality={selectedQuality}
                  previewStreamUrl={previewStreamUrl}
                  previewQualityLabel={previewQualityLabel}
                  isLoadingPreview={isLoadingPreview}
                  previewError={previewError}
                  onLoadPreview={handleLoadPreview}
                  onOpenQualitySheet={() => {
                    setShowQualitySheet(true);
                    if (qualities.length === 0) handleRefreshQualities();
                  }}
                  localFile={localFile}
                  localFileUrl={localFileUrl}
                  localFileResolution={localFileResolution}
                  onSelectLocalFile={handleSelectLocalFile}
                  onClearLocalFile={() => {
                    setLocalFile(null);
                    setLocalFileUrl(null);
                    setLocalFileResolution(null);
                  }}
                  onTrimLocalFile={handleTrimLocalFile}
                  isTrimmingLocal={isTrimmingLocal}
                  trimStatusText={trimStatusText}
                  onCreateRemoteClip={handleCreateRemoteClip}
                  isExportingRemote={isExportingRemote}
                  remoteExportStatusText={remoteExportStatusText}
                  fastLandscapeExport={fastLandscapeExport}
                  preRollSec={tuneParams.before}
                  postRollSec={tuneParams.after}
                  onApplyDefaultPadding={handleApplyDefaultPadding}
                  onExportPeaksCsv={handleExportCsv}
                  onExportPeaksJson={handleExportJson}
                  hasPeaks={displayedMoments.length > 0}
                />
              </div>
            )}

            {activeTab === 'clips' && (
              <div className="max-w-3xl mx-auto">
                <ClipsTab
                  subTab={clipsSubTab}
                  onSubTabChange={setClipsSubTab}
                  queueJobs={queueJobs}
                  clips={storedClips}
                  historyEntries={historyEntries}
                  onDeleteQueueJob={async (jobId) => {
                    await deleteQueueJob(jobId);
                    setQueueJobs((prev) => prev.filter((j) => j.jobId !== jobId));
                  }}
                  onSaveClip={async (clipId) => {
                    const target = storedClips.find((c) => c.id === clipId);
                    if (!target) return;
                    const updated = { ...target, saved: true };
                    await saveStoredClip(updated).catch(() => {});
                    setStoredClips((prev) => prev.map((c) => (c.id === clipId ? updated : c)));
                  }}
                  onSaveAllUnsaved={async () => {
                    const unsaved = storedClips.filter((c) => !c.saved);
                    if (unsaved.length === 0) return;
                    const updatedMap = new Map(unsaved.map((c) => [c.id, { ...c, saved: true }]));
                    await Promise.all(
                      Array.from(updatedMap.values()).map((c) => saveStoredClip(c).catch(() => {}))
                    );
                    setStoredClips((prev) => prev.map((c) => updatedMap.get(c.id) ?? c));
                  }}
                  onDeleteClip={async (clipId) => {
                    await deleteStoredClip(clipId);
                    setStoredClips((prev) => prev.filter((c) => c.id !== clipId));
                  }}
                  onDownloadClip={(clip) => {
                    if (clip.blob) triggerBlobDownload(clip.blob, clip.fileName);
                  }}
                  onLoadHistory={handleLoadHistory}
                  onDeleteHistory={async (id) => {
                    await deleteHistoryEntry(id);
                    setHistoryEntries((prev) => prev.filter((e) => e.id !== id));
                  }}
                  onOpenQueueInEditor={(job) => {
                    if (job.sourceType === 'remote_vod' && (!vodInfo || vodInfo.vodId !== job.vodId)) {
                      const stub = buildVodStubFromQueueJob(job);
                      if (stub) {
                        setVodInfo(stub);
                        setVodInput(job.vodId);
                        setQualities([]);
                        setSelectedQuality(null);
                        setPreviewStreamUrl(null);
                      }
                    }
                    setStartSec(Math.floor(job.startSec));
                    setEndSec(Math.floor(job.endSec));
                    setHasCustomTrim(false);
                    setAspectMode(job.aspect);
                    setActivePeakNumber(null);
                    setActivePeakTitle(`${job.clipLabel} · ${job.vodTitle}`);
                    switchTab('video');
                  }}
                />
              </div>
            )}
          </main>
        </div>
      </div>

      {/* Settings: Full-screen on <1024px, slide-over drawer on >=1024px */}
      {showSettings && (
        <SettingsScreen
          themePreference={themePreference}
          effectsLevel={effectsLevel}
          currentParams={tuneParams}
          suggestedBucketSec={suggestedBucketSec}
          historyLimit={historyLimit}
          fastLandscapeExport={fastLandscapeExport}
          onChangeThemePreference={setThemePreference}
          onSelectEffectsLevel={setEffectsLevel}
          onApplyDraft={handleApplySettings}
          onClearCachedChats={clearCachedChats}
          onBack={() => setShowSettings(false)}
        />
      )}

      {/* Modals / Sheets */}
      {showTimeframeSheet && (
        <TimeframeSheet
          initialRange={timeframe}
          vodLengthSeconds={knownVodLengthSeconds}
          fetchOnlyTimeframe={tuneParams.fetchOnlyTimeframe}
          onApply={(next, nextFetchOnly) => {
            const nextParams = { ...tuneParams, fetchOnlyTimeframe: nextFetchOnly };
            setTuneParams(nextParams);
            timeframeForVodRef.current = vodInfo?.vodId ?? (importedFileName ? 'local' : null);
            setTimeframe(next);
            if (chatData && isTimeframeBoundedInside(next, chatData)) {
              rescoreChat(chatData, vodInfo, nextParams, next);
            }
          }}
          onClear={() => {
            const next: TimeframeRange = { startSec: null, endSec: null };
            timeframeForVodRef.current = vodInfo?.vodId ?? (importedFileName ? 'local' : null);
            setTimeframe(next);
            if (chatData && isTimeframeBoundedInside(next, chatData)) {
              rescoreChat(chatData, vodInfo, tuneParams, next);
            }
          }}
          onClose={() => setShowTimeframeSheet(false)}
        />
      )}

      {showQualitySheet && (
        <QualityPickerSheet
          qualities={qualities}
          selectedQuality={selectedQuality}
          clipDurationSec={Math.max(1, endSec - startSec)}
          isLoading={isLoadingQualities}
          onSelect={(q) => setSelectedQuality(q)}
          onRefresh={handleRefreshQualities}
          onClose={() => setShowQualitySheet(false)}
        />
      )}

      {showBatchSheet && (
        <BatchClipSheet
          initialTargets={batchTargets}
          initialPreRollSec={tuneParams.before}
          initialPostRollSec={tuneParams.after}
          initialAspect={aspectMode}
          qualities={qualities}
          initialQuality={selectedQuality}
          isLoadingQualities={isLoadingQualities}
          sourceMode={resolveBatchSourceMode(vodInfo, localFile)}
          localFileName={localFile?.name ?? null}
          onRefreshQualities={handleRefreshQualities}
          onQueue={handleQueueBatch}
          onClose={() => setShowBatchSheet(false)}
        />
      )}
    </div>
  );
}
