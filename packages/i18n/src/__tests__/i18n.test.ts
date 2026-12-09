/**
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */

import assert from "node:assert/strict";
import { afterEach, describe, it } from "node:test";
import {
  FALLBACK_LANGUAGE,
  LANGUAGE_STORAGE_KEY,
  detectInitialLanguage,
  initPromise,
  resolveSupportedLanguage,
  setLanguage,
} from "../index";
import { i18nInstance } from "../core/instance";

const originalWindow = globalThis.window;
const originalDocument = globalThis.document;

function createStorageMock(initial: Record<string, string> = {}) {
  const store = new Map<string, string>(Object.entries(initial));
  return {
    getItem: (key: string) => store.get(key) ?? null,
    setItem: (key: string, value: string) => {
      store.set(key, value);
    },
    removeItem: (key: string) => {
      store.delete(key);
    },
    clear: () => {
      store.clear();
    },
  };
}

function setMockBrowserEnv(
  localStorage: ReturnType<typeof createStorageMock>,
  navigator: { languages: string[]; language: string },
  documentElement?: { lang: string }
) {
  Object.defineProperty(globalThis, "window", {
    configurable: true,
    writable: true,
    value: { localStorage, navigator },
  });
  if (documentElement) {
    Object.defineProperty(globalThis, "document", {
      configurable: true,
      writable: true,
      value: { documentElement },
    });
  }
}

function clearMockWindow() {
  Object.defineProperty(globalThis, "window", {
    configurable: true,
    writable: true,
    value: undefined,
  });
}

afterEach(() => {
  Object.defineProperty(globalThis, "window", {
    configurable: true,
    writable: true,
    value: originalWindow,
  });
  Object.defineProperty(globalThis, "document", {
    configurable: true,
    writable: true,
    value: originalDocument,
  });
});

describe("@plane/i18n language detection & switching", () => {
  it("resolves Chinese and standard BCP-47 locale variants", () => {
    assert.equal(resolveSupportedLanguage("zh"), "zh-CN");
    assert.equal(resolveSupportedLanguage("zh-CN"), "zh-CN");
    assert.equal(resolveSupportedLanguage("zh_cn"), "zh-CN");
    assert.equal(resolveSupportedLanguage("zh-Hans-CN"), "zh-CN");
    assert.equal(resolveSupportedLanguage("zh-SG"), "zh-CN");

    assert.equal(resolveSupportedLanguage("zh-TW"), "zh-TW");
    assert.equal(resolveSupportedLanguage("zh-HK"), "zh-TW");
    assert.equal(resolveSupportedLanguage("zh-MO"), "zh-TW");
    assert.equal(resolveSupportedLanguage("zh-Hant"), "zh-TW");

    assert.equal(resolveSupportedLanguage("en-US"), "en");
    assert.equal(resolveSupportedLanguage("ja-JP"), "ja");
    assert.equal(resolveSupportedLanguage("uk-UA"), "ua");
    assert.equal(resolveSupportedLanguage("pt-PT"), "pt-BR");
    assert.equal(resolveSupportedLanguage("vi"), "vi-VN");
    assert.equal(resolveSupportedLanguage("tr"), "tr-TR");
    assert.equal(resolveSupportedLanguage(""), undefined);
    assert.equal(resolveSupportedLanguage("xx-unknown"), undefined);
  });

  it("detects initial language from localStorage first, then navigator.languages", () => {
    clearMockWindow();
    assert.equal(detectInitialLanguage(), FALLBACK_LANGUAGE);

    const localStorage = createStorageMock({ [LANGUAGE_STORAGE_KEY]: "zh-CN" });
    setMockBrowserEnv(localStorage, { languages: ["en-US"], language: "en-US" });
    assert.equal(detectInitialLanguage(), "zh-CN");

    localStorage.clear();
    setMockBrowserEnv(localStorage, { languages: ["zh-Hans-CN", "en-US"], language: "en-US" });
    assert.equal(detectInitialLanguage(), "zh-CN");

    setMockBrowserEnv(localStorage, { languages: ["zh-HK"], language: "zh-HK" });
    assert.equal(detectInitialLanguage(), "zh-TW");
  });

  it("switches language to zh-CN and back to en with proper translations and persistence", async () => {
    const localStorage = createStorageMock();
    const documentElement = { lang: "en" };
    setMockBrowserEnv(localStorage, { languages: ["en-US"], language: "en-US" }, documentElement);

    await initPromise;
    await setLanguage("zh-CN");

    assert.equal(i18nInstance.language, "zh-CN");
    assert.equal(localStorage.getItem(LANGUAGE_STORAGE_KEY), "zh-CN");
    assert.equal(documentElement.lang, "zh-CN");
    assert.equal(i18nInstance.t("greetings.morning"), "早上好");
    assert.equal(i18nInstance.t("greetings.afternoon"), "下午好");
    assert.equal(i18nInstance.t("sidebar.projects"), "项目");
    assert.equal(i18nInstance.t("sidebar.work_items"), "工作项");
    assert.equal(i18nInstance.t("weekdays.monday"), "星期一");
    assert.equal(i18nInstance.t("auth.common.welcome_back"), "欢迎回到 Plane。");
    assert.equal(i18nInstance.t("admin_console.instance_admin"), "实例管理");

    await setLanguage("en");
    assert.equal(i18nInstance.language, "en");
    assert.equal(localStorage.getItem(LANGUAGE_STORAGE_KEY), "en");
    assert.equal(documentElement.lang, "en");
    assert.equal(i18nInstance.t("greetings.morning"), "Good morning");
    assert.equal(i18nInstance.t("sidebar.projects"), "Projects");
  });
});
