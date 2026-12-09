/**
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */

import { useEffect, useRef, useState } from "react";
import { observer } from "mobx-react";
import { useTheme as useNextTheme } from "next-themes";
import { Icon } from "@makeplane/propel/components/icon";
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
import { Avatar } from "@makeplane/propel/components/avatar";
import { IconButton } from "@makeplane/propel/elements/icon-button";
import { LogOutOutline, PaletteOutline, TranslateOutline, UserCogOutline } from "@makeplane/propel/icons";
// plane internal packages
import { API_BASE_URL } from "@plane/constants";
import { SUPPORTED_LANGUAGES, resolveSupportedLanguage, setLanguage, useTranslation } from "@plane/i18n";
import type { TLanguage } from "@plane/i18n";
import { AuthService, UserService } from "@plane/services";
import { getFileURL } from "@plane/utils";
// hooks
import { useTheme, useUser } from "@/hooks/store";

// service initialization
const authService = new AuthService();
const userService = new UserService();
const PRIORITY_LANGUAGE_CODES: TLanguage[] = ["zh-CN", "zh-TW", "en"];

export const AdminSidebarDropdown = observer(function AdminSidebarDropdown() {
  const { t, currentLocale } = useTranslation();
  const resolvedLocale = resolveSupportedLanguage(currentLocale) ?? "en";
  const currentLangOption = SUPPORTED_LANGUAGES.find((l) => l.value === resolvedLocale);
  // store hooks
  const { isSidebarCollapsed } = useTheme();
  const { currentUser, signOut } = useUser();
  // hooks
  const { resolvedTheme, setTheme } = useNextTheme();
  // state
  const [csrfToken, setCsrfToken] = useState<string | undefined>(undefined);
  // refs
  // A Base UI menu closes (and unmounts its rows) on item press, so a submit button inside the
  // panel would be detached before the browser ran the default action. The sign-out form lives
  // outside the menu and the row submits it explicitly.
  const signOutFormRef = useRef<HTMLFormElement>(null);

  const handleThemeSwitch = () => {
    const newTheme = resolvedTheme === "dark" ? "light" : "dark";
    setTheme(newTheme);
  };

  const handleLanguageChange = async (lng: TLanguage) => {
    await setLanguage(lng);
    if (currentUser?.id) {
      await userService.updateProfile({ language: lng }).catch(() => {});
    }
  };

  const handleSignOut = () => signOut();

  const priorityLanguages = PRIORITY_LANGUAGE_CODES.map((code) =>
    SUPPORTED_LANGUAGES.find((opt) => opt.value === code)
  ).filter((opt): opt is (typeof SUPPORTED_LANGUAGES)[number] => Boolean(opt));
  const otherLanguages = SUPPORTED_LANGUAGES.filter((opt) => !PRIORITY_LANGUAGE_CODES.includes(opt.value));

  const getSidebarMenuItems = () => (
    <MenuContent side={isSidebarCollapsed ? "right" : "bottom"} align={isSidebarCollapsed ? "start" : "end"}>
      <MenuGroup>
        <MenuLabel>{currentUser?.email}</MenuLabel>
        <MenuItem
          icon={<Icon icon={PaletteOutline} />}
          label={resolvedTheme === "dark" ? t("admin_console.switch_to_light") : t("admin_console.switch_to_dark")}
          onClick={handleThemeSwitch}
        />
        <MenuSubmenu>
          <MenuSubmenuTrigger
            icon={<TranslateOutline className="size-4" />}
            label={t("language")}
            trailing={
              <span className="text-caption-sm-regular text-tertiary">
                {currentLangOption?.label ?? resolvedLocale}
              </span>
            }
          />
          <MenuSubmenuContent>
            <div className="w-52">
              <MenuGroup>
                {priorityLanguages.map((lang) => (
                  <MenuItem
                    key={lang.value}
                    label={lang.label}
                    selected={resolvedLocale === lang.value}
                    onClick={() => void handleLanguageChange(lang.value)}
                  />
                ))}
              </MenuGroup>
              <MenuSeparator />
              <div className="max-h-60 overflow-y-auto">
                {otherLanguages.map((lang) => (
                  <MenuItem
                    key={lang.value}
                    label={lang.label}
                    selected={resolvedLocale === lang.value}
                    onClick={() => void handleLanguageChange(lang.value)}
                  />
                ))}
              </div>
            </div>
          </MenuSubmenuContent>
        </MenuSubmenu>
      </MenuGroup>
      <MenuSeparator />
      <MenuItem
        variant="danger"
        icon={<Icon icon={LogOutOutline} />}
        label={t("sign_out")}
        onClick={() => signOutFormRef.current?.requestSubmit()}
      />
    </MenuContent>
  );

  useEffect(() => {
    if (csrfToken === undefined)
      void authService.requestCSRFToken().then((data) => data?.csrf_token && setCsrfToken(data.csrf_token));
  }, [csrfToken]);

  return (
    <div className="flex h-header shrink-0 items-center gap-2 border-b border-subtle px-3">
      <form
        ref={signOutFormRef}
        className="hidden"
        method="POST"
        action={`${API_BASE_URL}/api/instances/admins/sign-out/`}
        onSubmit={handleSignOut}
      >
        <input type="hidden" name="csrfmiddlewaretoken" value={csrfToken} />
      </form>
      {isSidebarCollapsed ? (
        <div className="flex w-full justify-center">
          <Menu>
            <MenuTrigger
              render={
                <IconButton variant="ghost" size="lg" type="button" aria-label={t("admin_console.instance_admin")}>
                  <Icon icon={UserCogOutline} />
                </IconButton>
              }
            />
            {getSidebarMenuItems()}
          </Menu>
        </div>
      ) : (
        <>
          <div className="grid size-8 shrink-0 place-items-center rounded-md bg-layer-1" aria-hidden="true">
            <UserCogOutline className="size-5 text-primary" />
          </div>
          <h4 className="min-w-0 flex-1 truncate text-body-md-medium text-primary">
            {t("admin_console.instance_admin")}
          </h4>
          {currentUser && (
            <Menu>
              <MenuTrigger
                render={
                  <IconButton variant="ghost" size="lg" type="button" aria-label="Account menu">
                    <Avatar
                      alt={currentUser.display_name ?? "Admin user"}
                      fallback={currentUser.display_name?.[0]?.toUpperCase()}
                      src={getFileURL(currentUser.avatar_url)}
                      size="sm"
                    />
                  </IconButton>
                }
              />
              {getSidebarMenuItems()}
            </Menu>
          )}
        </>
      )}
    </div>
  );
});
