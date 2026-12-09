/**
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */

import { useCallback } from "react";
import { observer } from "mobx-react";
// plane imports
import {
  Menu,
  MenuContent,
  MenuGroup,
  MenuItem,
  MenuLabel,
  MenuSeparator,
  MenuSubmenu,
  MenuSubmenuContent,
  MenuSubmenuTrigger,
  MenuTrigger,
} from "@makeplane/propel/components/menu";
import { Tooltip } from "@makeplane/propel/components/tooltip";
import { TranslateOutline } from "@makeplane/propel/icons";
import { setToast } from "@plane/blocks/toast";
import {
  PENDING_LANGUAGE_STORAGE_KEY,
  SUPPORTED_LANGUAGES,
  resolveSupportedLanguage,
  setLanguage,
  useTranslation,
} from "@plane/i18n";
import type { ILanguageOption, TLanguage } from "@plane/i18n";
import { cn } from "@plane/utils";
// hooks
import { useUser, useUserProfile } from "@/hooks/store/user";

const PRIORITY_LANGUAGE_CODES: TLanguage[] = ["zh-CN", "zh-TW", "en"];

const LANGUAGE_BADGE_MAP: Partial<Record<TLanguage, string>> = {
  "zh-CN": "简",
  "zh-TW": "繁",
  en: "EN",
  ja: "JA",
  ko: "KO",
};

function getLanguageBadge(locale: TLanguage): string {
  return LANGUAGE_BADGE_MAP[locale] ?? locale.split("-")[0]?.toUpperCase() ?? "EN";
}

function splitLanguageOptions(): { priority: ILanguageOption[]; others: ILanguageOption[] } {
  const prioritySet = new Set<TLanguage>(PRIORITY_LANGUAGE_CODES);
  const priority = PRIORITY_LANGUAGE_CODES.map((code) => SUPPORTED_LANGUAGES.find((opt) => opt.value === code)).filter(
    (opt): opt is ILanguageOption => Boolean(opt)
  );
  const others = SUPPORTED_LANGUAGES.filter((opt) => !prioritySet.has(opt.value));
  return { priority, others };
}

const { priority: PRIORITY_LANGUAGES, others: OTHER_LANGUAGES } = splitLanguageOptions();

export function useLanguageSwitcherAction() {
  const { t, currentLocale } = useTranslation();
  const { data: currentUser } = useUser();
  const { data: userProfile, updateUserProfile } = useUserProfile();

  const resolvedLocale = resolveSupportedLanguage(currentLocale) ?? "en";
  const currentOption = SUPPORTED_LANGUAGES.find((opt) => opt.value === resolvedLocale);
  const isAuthenticated = Boolean(currentUser?.id || userProfile?.id);

  const selectLanguage = useCallback(
    async (lng: TLanguage) => {
      try {
        await setLanguage(lng);
        if (typeof window !== "undefined") {
          try {
            if (isAuthenticated) {
              localStorage.removeItem(PENDING_LANGUAGE_STORAGE_KEY);
            } else {
              localStorage.setItem(PENDING_LANGUAGE_STORAGE_KEY, lng);
            }
          } catch {
            // Ignore storage access errors.
          }
        }
        if (isAuthenticated) {
          await updateUserProfile({ language: lng });
          setToast({
            type: "success",
            title: t("common.success"),
            message: t("entity.update.success", { entity: t("language") }),
          });
        }
      } catch {
        setToast({
          type: "error",
          title: t("common.error.label"),
          message: t("entity.update.failed", { entity: t("language") }),
        });
      }
    },
    [isAuthenticated, t, updateUserProfile]
  );

  return {
    resolvedLocale,
    currentOption,
    selectLanguage,
  };
}

type LanguageSwitcherProps = {
  variant?: "compact" | "pill";
  align?: "start" | "end";
  className?: string;
};

export const LanguageSwitcher = observer(function LanguageSwitcher({
  variant = "compact",
  align = "end",
  className,
}: LanguageSwitcherProps) {
  const { t } = useTranslation();
  const { resolvedLocale, currentOption, selectLanguage } = useLanguageSwitcherAction();
  const badge = getLanguageBadge(resolvedLocale);

  return (
    <Menu>
      <Tooltip label={t("quick_language_switch")} side="bottom">
        <MenuTrigger
          render={
            <button
              type="button"
              aria-label={t("quick_language_switch")}
              data-testid="language-switcher-trigger"
              className={cn(
                "inline-flex cursor-pointer items-center gap-1 rounded-md text-secondary transition-colors hover:bg-layer-transparent-hover hover:text-primary data-popup-open:bg-layer-transparent-active data-popup-open:text-primary",
                variant === "pill"
                  ? "border border-subtle bg-surface-1 px-2.5 py-1.5 text-caption-md-medium"
                  : "h-7 px-2 text-caption-md-medium",
                className
              )}
            >
              <TranslateOutline className="size-4 shrink-0" />
              <span>{variant === "pill" ? (currentOption?.label ?? badge) : badge}</span>
            </button>
          }
        />
      </Tooltip>
      <MenuContent side="bottom" align={align}>
        <div className="w-52">
          <MenuGroup>
            <MenuLabel>{t("language")}</MenuLabel>
            {PRIORITY_LANGUAGES.map((lang) => (
              <MenuItem
                key={lang.value}
                label={lang.label}
                selected={resolvedLocale === lang.value}
                onClick={() => void selectLanguage(lang.value)}
              />
            ))}
          </MenuGroup>
          <MenuSeparator />
          <div className="max-h-60 overflow-y-auto">
            {OTHER_LANGUAGES.map((lang) => (
              <MenuItem
                key={lang.value}
                label={lang.label}
                selected={resolvedLocale === lang.value}
                onClick={() => void selectLanguage(lang.value)}
              />
            ))}
          </div>
        </div>
      </MenuContent>
    </Menu>
  );
});

export const LanguageSubmenu = observer(function LanguageSubmenu() {
  const { t } = useTranslation();
  const { resolvedLocale, currentOption, selectLanguage } = useLanguageSwitcherAction();

  return (
    <MenuSubmenu>
      <MenuSubmenuTrigger
        icon={<TranslateOutline className="size-4" />}
        label={t("language")}
        trailing={
          <span className="text-caption-sm-regular text-tertiary">
            {currentOption?.label ?? getLanguageBadge(resolvedLocale)}
          </span>
        }
      />
      <MenuSubmenuContent>
        <div className="w-52">
          <MenuGroup>
            {PRIORITY_LANGUAGES.map((lang) => (
              <MenuItem
                key={lang.value}
                label={lang.label}
                selected={resolvedLocale === lang.value}
                onClick={() => void selectLanguage(lang.value)}
              />
            ))}
          </MenuGroup>
          <MenuSeparator />
          <div className="max-h-60 overflow-y-auto">
            {OTHER_LANGUAGES.map((lang) => (
              <MenuItem
                key={lang.value}
                label={lang.label}
                selected={resolvedLocale === lang.value}
                onClick={() => void selectLanguage(lang.value)}
              />
            ))}
          </div>
        </div>
      </MenuSubmenuContent>
    </MenuSubmenu>
  );
});
