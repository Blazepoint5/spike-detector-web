declare module 'mux.js' {
  export interface TransmuxedSegment {
    type: 'video' | 'audio' | 'combined';
    initSegment: Uint8Array;
    data: Uint8Array;
    captions?: unknown[];
    metadata?: unknown[];
  }

  export interface TransmuxerOptions {
    keepOriginalTimestamps?: boolean;
    remux?: boolean;
    baseMediaDecodeTime?: number;
  }

  export class Transmuxer {
    constructor(options?: TransmuxerOptions);
    on(event: 'data', listener: (segment: TransmuxedSegment) => void): void;
    on(event: 'done', listener: () => void): void;
    on(event: 'log', listener: (event: unknown) => void): void;
    off(event: string, listener: (...args: unknown[]) => void): void;
    push(data: Uint8Array): void;
    flush(): void;
    reset(): void;
    resetCaptions(): void;
    setBaseMediaDecodeTime(baseMediaDecodeTime: number): void;
  }

  const muxjs: {
    mp4: {
      Transmuxer: typeof Transmuxer;
    };
  };

  export default muxjs;
}
