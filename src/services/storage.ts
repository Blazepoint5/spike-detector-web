import {
  DEFAULT_HISTORY_LIMIT,
  DEFAULT_TUNE_PARAMS,
  type ChatData,
  type ClipQueueJob,
  type EffectsLevel,
  type StoredClipEntry,
  type ThemePreference,
  type TuneParams,
  type VodHistoryEntry,
} from '../domain/types.ts';

const DB_NAME = 'clipfinder_db';
const DB_VERSION = 1;
const STORE_HISTORY = 'history';
const STORE_CHATS = 'chats';
const STORE_CLIPS = 'clips';
const STORE_JOBS = 'jobs';

const PREFS_KEY = 'clipfinder_prefs_v1';

export interface StoredPrefs {
  themePreference: ThemePreference;
  effectsLevel: EffectsLevel;
  tuneParams: TuneParams;
  historyLimit: number;
  fastLandscapeExport: boolean;
}

export const DEFAULT_PREFS: StoredPrefs = {
  themePreference: 'system',
  effectsLevel: 'rich',
  tuneParams: { ...DEFAULT_TUNE_PARAMS },
  historyLimit: DEFAULT_HISTORY_LIMIT,
  fastLandscapeExport: true,
};

export function loadPrefs(): StoredPrefs {
  try {
    const raw = localStorage.getItem(PREFS_KEY);
    if (!raw) return { ...DEFAULT_PREFS, tuneParams: { ...DEFAULT_TUNE_PARAMS } };
    const parsed = JSON.parse(raw) as Partial<StoredPrefs>;
    const themePreference: ThemePreference =
      parsed.themePreference === 'light' ||
      parsed.themePreference === 'dark' ||
      parsed.themePreference === 'system'
        ? parsed.themePreference
        : 'system';
    const effects: EffectsLevel =
      parsed.effectsLevel === 'rich' ||
      parsed.effectsLevel === 'balanced' ||
      parsed.effectsLevel === 'lite'
        ? parsed.effectsLevel
        : 'rich';
    const historyLimit =
      parsed.historyLimit === 0 ||
      parsed.historyLimit === 5 ||
      parsed.historyLimit === 10 ||
      parsed.historyLimit === 20 ||
      parsed.historyLimit === 25 ||
      parsed.historyLimit === 50
        ? parsed.historyLimit
        : DEFAULT_HISTORY_LIMIT;
    return {
      themePreference,
      effectsLevel: effects,
      historyLimit,
      fastLandscapeExport:
        typeof parsed.fastLandscapeExport === 'boolean' ? parsed.fastLandscapeExport : true,
      tuneParams: {
        ...DEFAULT_TUNE_PARAMS,
        ...(parsed.tuneParams ?? {}),
      },
    };
  } catch {
    return { ...DEFAULT_PREFS, tuneParams: { ...DEFAULT_TUNE_PARAMS } };
  }
}

export function savePrefs(prefs: StoredPrefs): void {
  try {
    localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // Ignore localStorage quota failure; UI continues normally
  }
}

function isQuotaError(err: unknown): boolean {
  if (!err || typeof err !== 'object') return false;
  const name = (err as { name?: string }).name;
  return name === 'QuotaExceededError' || name === 'NS_ERROR_DOM_QUOTA_REACHED';
}

export class StorageQuotaError extends Error {
  constructor() {
    super('Browser storage is full. Delete old clips or history entries and try again.');
    this.name = 'StorageQuotaError';
  }
}

let dbPromise: Promise<IDBDatabase> | null = null;

function openDb(): Promise<IDBDatabase> {
  if (dbPromise) return dbPromise;
  dbPromise = new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      reject(new Error('IndexedDB is unavailable in this browser.'));
      return;
    }
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_HISTORY)) {
        db.createObjectStore(STORE_HISTORY, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_CHATS)) {
        db.createObjectStore(STORE_CHATS, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_CLIPS)) {
        db.createObjectStore(STORE_CLIPS, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_JOBS)) {
        db.createObjectStore(STORE_JOBS, { keyPath: 'jobId' });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error ?? new Error('Failed to open IndexedDB'));
  });
  return dbPromise;
}

async function idbGetAll<T>(storeName: string): Promise<T[]> {
  try {
    const db = await openDb();
    return await new Promise<T[]>((resolve, reject) => {
      const tx = db.transaction(storeName, 'readonly');
      const store = tx.objectStore(storeName);
      const req = store.getAll();
      req.onsuccess = () => resolve((req.result ?? []) as T[]);
      req.onerror = () => reject(req.error);
    });
  } catch {
    return [];
  }
}

async function idbGet<T>(storeName: string, key: string): Promise<T | null> {
  try {
    const db = await openDb();
    return await new Promise<T | null>((resolve, reject) => {
      const tx = db.transaction(storeName, 'readonly');
      const store = tx.objectStore(storeName);
      const req = store.get(key);
      req.onsuccess = () => resolve((req.result as T) ?? null);
      req.onerror = () => reject(req.error);
    });
  } catch {
    return null;
  }
}

async function idbPut<T>(storeName: string, value: T): Promise<void> {
  const db = await openDb();
  return new Promise<void>((resolve, reject) => {
    const tx = db.transaction(storeName, 'readwrite');
    tx.oncomplete = () => resolve();
    tx.onerror = () => {
      if (isQuotaError(tx.error)) reject(new StorageQuotaError());
      else reject(tx.error ?? new Error('Failed to save to IndexedDB'));
    };
    tx.onabort = () => {
      if (isQuotaError(tx.error)) reject(new StorageQuotaError());
      else reject(tx.error ?? new Error('Storage transaction aborted'));
    };
    tx.objectStore(storeName).put(value);
  });
}

async function idbDelete(storeName: string, key: string): Promise<void> {
  try {
    const db = await openDb();
    return await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(storeName, 'readwrite');
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
      tx.objectStore(storeName).delete(key);
    });
  } catch {
    // Ignore delete failures
  }
}

async function idbClear(storeName: string): Promise<void> {
  try {
    const db = await openDb();
    return await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(storeName, 'readwrite');
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
      tx.objectStore(storeName).clear();
    });
  } catch {
    // Ignore clear failures
  }
}

export async function loadHistoryEntries(): Promise<VodHistoryEntry[]> {
  const rows = await idbGetAll<VodHistoryEntry>(STORE_HISTORY);
  return rows.sort((a, b) => b.analyzedAt - a.analyzedAt);
}

export async function saveHistoryEntry(
  entry: VodHistoryEntry,
  chatData: ChatData | null,
  historyLimit: number
): Promise<VodHistoryEntry[]> {
  await idbPut(STORE_HISTORY, entry);
  if (chatData) {
    try {
      await idbPut(STORE_CHATS, { id: entry.id, chatData });
    } catch (err) {
      if (isQuotaError(err) || err instanceof StorageQuotaError) {
        await enforceHistoryLimit(historyLimit).catch(() => {});
        throw new StorageQuotaError();
      }
      throw err;
    }
  }
  return enforceHistoryLimit(historyLimit);
}

export async function loadCachedChat(historyId: string): Promise<ChatData | null> {
  const row = await idbGet<{ id: string; chatData: ChatData }>(STORE_CHATS, historyId);
  return row?.chatData ?? null;
}

export async function clearCachedChats(): Promise<void> {
  await idbClear(STORE_CHATS);
}

export async function deleteHistoryEntry(id: string): Promise<void> {
  await idbDelete(STORE_HISTORY, id);
  await idbDelete(STORE_CHATS, id);
}

export async function enforceHistoryLimit(limit: number): Promise<VodHistoryEntry[]> {
  const all = await loadHistoryEntries();
  if (limit <= 0 || all.length <= limit) return all;
  const keep = all.slice(0, limit);
  const drop = all.slice(limit);
  await Promise.all(drop.map((e) => deleteHistoryEntry(e.id)));
  return keep;
}

export async function loadStoredClips(): Promise<StoredClipEntry[]> {
  const rows = await idbGetAll<StoredClipEntry>(STORE_CLIPS);
  return rows.sort((a, b) => b.createdAt - a.createdAt);
}

export async function saveStoredClip(clip: StoredClipEntry): Promise<void> {
  await idbPut(STORE_CLIPS, clip);
}

export async function deleteStoredClip(id: string): Promise<void> {
  await idbDelete(STORE_CLIPS, id);
}

export async function loadQueueJobs(): Promise<ClipQueueJob[]> {
  const rows = await idbGetAll<ClipQueueJob>(STORE_JOBS);
  const recovered: ClipQueueJob[] = [];
  for (const job of rows) {
    if (job.status === 'queued' || job.status === 'downloading' || job.status === 'cutting') {
      const updated: ClipQueueJob = {
        ...job,
        status: 'failed',
        progressText: 'Interrupted before finishing',
        progressFraction: null,
        errorMessage: 'Page refreshed or closed while this job was active. Open the VOD at this timestamp or trim a local file.',
      };
      recovered.push(updated);
      await idbPut(STORE_JOBS, updated).catch(() => {});
    } else {
      recovered.push(job);
    }
  }
  return recovered.sort((a, b) => b.createdAt - a.createdAt);
}

export async function saveQueueJob(job: ClipQueueJob): Promise<void> {
  await idbPut(STORE_JOBS, job);
}

export async function deleteQueueJob(jobId: string): Promise<void> {
  await idbDelete(STORE_JOBS, jobId);
}

export async function getStorageUsage(): Promise<{ usageBytes: number; quotaBytes: number } | null> {
  try {
    if (!navigator.storage?.estimate) return null;
    const est = await navigator.storage.estimate();
    return {
      usageBytes: est.usage ?? 0,
      quotaBytes: est.quota ?? 0,
    };
  } catch {
    return null;
  }
}
