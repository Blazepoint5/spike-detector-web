import { useId } from 'react';

interface MetricRingProps {
  progress: number;
  valueText: string;
  unitText: string;
  label: string;
  size?: number;
  strokeWidth?: number;
  startColor?: string;
  endColor?: string;
}

/**
 * Ports Android MetricRing.kt and FIXES the "154." truncation bug:
 * Dynamically scales numeral font size based on character length so values like
 * "154.2x" or "1234.5x" always fit cleanly inside the ring with breathing room.
 */
export function MetricRing({
  progress,
  valueText,
  unitText,
  label,
  size = 116,
  strokeWidth = 8.5,
  startColor = 'var(--cf-top-peak-start)',
  endColor = 'var(--cf-top-peak-end)',
}: MetricRingProps) {
  const gradId = useId();
  const clamped = Math.max(0, Math.min(1, Number.isFinite(progress) ? progress : 0));
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const dashOffset = circumference * (1 - clamped);

  const combinedLen = valueText.length + unitText.length;
  const numeralSize =
    combinedLen >= 7 ? 17 : combinedLen === 6 ? 20 : combinedLen === 5 ? 24 : 29;
  const unitSize = Math.max(11, Math.round(numeralSize * 0.52));

  return (
    <div className="flex flex-col items-center shrink-0 select-none">
      <div
        className="relative flex items-center justify-center"
        style={{ width: size, height: size }}
      >
        <svg
          width={size}
          height={size}
          viewBox={`0 0 ${size} ${size}`}
          className="-rotate-90"
          aria-hidden="true"
        >
          <defs>
            <linearGradient id={gradId} x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stopColor={startColor} />
              <stop offset="100%" stopColor={endColor} />
            </linearGradient>
          </defs>
          <circle
            cx={size / 2}
            cy={size / 2}
            r={radius}
            fill="none"
            stroke="var(--cf-surface-3)"
            strokeWidth={strokeWidth}
          />
          {clamped > 0.005 && (
            <circle
              cx={size / 2}
              cy={size / 2}
              r={radius}
              fill="none"
              stroke={`url(#${gradId})`}
              strokeWidth={strokeWidth}
              strokeLinecap="round"
              strokeDasharray={circumference}
              strokeDashoffset={dashOffset}
              className="transition-[stroke-dashoffset] duration-500 ease-out"
            />
          )}
        </svg>
        <div
          className="absolute inset-0 flex items-center justify-center px-3 tnum whitespace-nowrap"
          aria-label={`${label}: ${valueText}${unitText}`}
        >
          <span
            className="font-bold tracking-tight text-[var(--cf-text-1)] leading-none"
            style={{ fontSize: numeralSize }}
          >
            {valueText}
          </span>
          {unitText && (
            <span
              className="font-medium text-[var(--cf-text-2)] leading-none ml-0.5"
              style={{ fontSize: unitSize }}
            >
              {unitText}
            </span>
          )}
        </div>
      </div>
      <span className="mt-1.5 text-[11px] font-semibold uppercase tracking-[0.08em] text-[var(--cf-text-2)] whitespace-nowrap">
        {label}
      </span>
    </div>
  );
}
