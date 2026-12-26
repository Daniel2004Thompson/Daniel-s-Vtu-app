import React from 'react';
import { useApp } from '../context/AppContext';

/**
 * Centered circular Daniel VTU app-logo spinner shown while waiting for a VTU purchase output.
 * Blocks accidental duplicate submissions and disappears automatically once the output is ready.
 */
export const PurchaseLoadingOverlay: React.FC = () => {
  const { isProcessingPurchase } = useApp();

  if (!isProcessingPurchase) return null;

  return (
    <div
      role="status"
      aria-live="polite"
      aria-label="Processing purchase, please wait"
      className="fixed inset-0 z-[55] flex items-center justify-center bg-black/30 backdrop-blur-[1px]"
    >
      <div className="relative flex h-[84px] w-[84px] items-center justify-center rounded-full bg-[#00875A]/20 shadow-2xl shadow-emerald-950/40">
        {/* Dark core disc */}
        <div className="absolute inset-[5px] rounded-full bg-[#0F2420]/95" />

        {/* Subtle static track */}
        <svg className="absolute inset-0 h-full w-full" viewBox="0 0 84 84">
          <circle
            cx="42"
            cy="42"
            r="37"
            fill="none"
            stroke="rgba(0,176,116,0.22)"
            strokeWidth="5"
          />
        </svg>

        {/* Primary rotating green arc */}
        <svg
          className="absolute inset-0 h-full w-full animate-spin"
          style={{ animationDuration: '1.05s' }}
          viewBox="0 0 84 84"
        >
          <defs>
            <linearGradient id="dvtuArcGrad" x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stopColor="#6EE7B7" />
              <stop offset="50%" stopColor="#00B074" />
              <stop offset="100%" stopColor="#00875A" stopOpacity="0.15" />
            </linearGradient>
          </defs>
          <circle
            cx="42"
            cy="42"
            r="37"
            fill="none"
            stroke="url(#dvtuArcGrad)"
            strokeWidth="5"
            strokeLinecap="round"
            strokeDasharray="165 75"
          />
        </svg>

        {/* Subtle counter-rotating inner ring */}
        <svg
          className="absolute inset-0 h-full w-full animate-spin"
          style={{ animationDuration: '1.8s', animationDirection: 'reverse' }}
          viewBox="0 0 84 84"
        >
          <circle
            cx="42"
            cy="42"
            r="28"
            fill="none"
            stroke="rgba(0,176,116,0.55)"
            strokeWidth="2.5"
            strokeLinecap="round"
            strokeDasharray="95 85"
          />
        </svg>

        {/* Center Daniel VTU app logo */}
        <div className="relative flex h-9 w-9 animate-pulse items-center justify-center rounded-full bg-gradient-to-br from-[#00B074] to-[#005A3C] text-white shadow-md shadow-emerald-900/40">
          <svg
            viewBox="0 0 24 24"
            fill="none"
            className="h-5 w-5"
            stroke="currentColor"
            strokeWidth={2.4}
            strokeLinecap="round"
            strokeLinejoin="round"
          >
            <path d="M13 2L3 14h9l-1 8 10-12h-9l1-8z" fill="currentColor" />
          </svg>
        </div>
      </div>
    </div>
  );
};
