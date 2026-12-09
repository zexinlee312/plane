/**
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */

import { FALLBACK_LANGUAGE, LANGUAGE_STORAGE_KEY, SUPPORTED_LANGUAGES } from "../constants/language";
import type { TLanguage } from "../types";

const TRADITIONAL_CHINESE_MARKERS = new Set(["zh-tw", "zh-hk", "zh-mo", "zh-hant"]);

/**
 * Resolves any BCP-47 locale tag or short code to a supported Plane `TLanguage`.
 * Normalizes Chinese variants (e.g. `zh`, `zh-Hans`, `zh_CN` -> `zh-CN`;
 * `zh-Hant`, `zh-TW`, `zh-HK`, `zh-MO` -> `zh-TW`) and falls back to base-language matching.
 */
export function resolveSupportedLanguage(raw?: string | null): TLanguage | undefined {
  if (!raw) return undefined;
  const trimmed = raw.trim();
  if (!trimmed) return undefined;

  const normalized = trimmed.replace(/_/g, "-").toLowerCase();

  const exact = SUPPORTED_LANGUAGES.find((option) => option.value.toLowerCase() === normalized);
  if (exact) return exact.value;

  if (normalized === "zh" || normalized.startsWith("zh-")) {
    const parts = normalized.split("-");
    const prefixTwo = parts.slice(0, 2).join("-");
    if (
      TRADITIONAL_CHINESE_MARKERS.has(normalized) ||
      TRADITIONAL_CHINESE_MARKERS.has(prefixTwo) ||
      parts.includes("hant")
    ) {
      return "zh-TW";
    }
    return "zh-CN";
  }

  const base = normalized.split("-")[0];
  if (!base) return undefined;
  if (base === "uk") return "ua";

  const baseMatch = SUPPORTED_LANGUAGES.find((option) => {
    const optionLower = option.value.toLowerCase();
    return optionLower === base || optionLower.split("-")[0] === base;
  });
  return baseMatch?.value;
}

/**
 * Detects the initial UI language on the client from saved localStorage or browser locale,
 * returning `FALLBACK_LANGUAGE` during SSR or when no supported match is found.
 */
export function detectInitialLanguage(): TLanguage {
  if (typeof window === "undefined") return FALLBACK_LANGUAGE;

  try {
    const stored = window.localStorage?.getItem(LANGUAGE_STORAGE_KEY);
    const resolvedStored = resolveSupportedLanguage(stored);
    if (resolvedStored) return resolvedStored;
  } catch {
    // Ignore storage access errors in restricted contexts.
  }

  const candidates = [
    ...(Array.isArray(window.navigator?.languages) ? window.navigator.languages : []),
    window.navigator?.language,
  ];

  for (const candidate of candidates) {
    const resolved = resolveSupportedLanguage(candidate);
    if (resolved) return resolved;
  }

  return FALLBACK_LANGUAGE;
}
