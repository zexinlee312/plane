/**
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */

import { initPromise, i18nInstance } from "./instance";
import { FALLBACK_LANGUAGE, LANGUAGE_STORAGE_KEY } from "../constants/language";
import { resolveSupportedLanguage } from "./language-detection";
import type { TLanguage } from "../types";

export async function setLanguage(lng: TLanguage | string): Promise<void> {
  const resolved = resolveSupportedLanguage(lng) ?? FALLBACK_LANGUAGE;
  await initPromise;
  await i18nInstance.changeLanguage(resolved);
  if (typeof window !== "undefined") {
    try {
      window.localStorage?.setItem(LANGUAGE_STORAGE_KEY, resolved);
    } catch {
      // Ignore storage write errors in restricted contexts.
    }
    if (typeof document !== "undefined") {
      document.documentElement.lang = resolved;
    }
  }
}
