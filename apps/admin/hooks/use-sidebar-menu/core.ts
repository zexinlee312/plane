/**
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */

// plane imports
import {
  AiStarFourOutline,
  ImageOutline,
  LockOutline,
  MailOutline,
  SettingsOutline,
  WorkspaceOutline,
} from "@makeplane/propel/icons";
// types
import type { TSidebarMenuItem } from "./types";

export type TCoreSidebarMenuKey = "general" | "email" | "workspace" | "authentication" | "ai" | "image";

export const coreSidebarMenuLinks: Record<TCoreSidebarMenuKey, TSidebarMenuItem> = {
  general: {
    Icon: SettingsOutline,
    name: "admin_console.nav.general",
    description: "admin_console.nav.general_desc",
    href: `/general/`,
  },
  email: {
    Icon: MailOutline,
    name: "admin_console.nav.email",
    description: "admin_console.nav.email_desc",
    href: `/email/`,
  },
  workspace: {
    Icon: WorkspaceOutline,
    name: "admin_console.nav.workspaces",
    description: "admin_console.nav.workspaces_desc",
    href: `/workspace/`,
  },
  authentication: {
    Icon: LockOutline,
    name: "admin_console.nav.authentication",
    description: "admin_console.nav.authentication_desc",
    href: `/authentication/`,
  },
  ai: {
    Icon: AiStarFourOutline,
    name: "admin_console.nav.ai",
    description: "admin_console.nav.ai_desc",
    href: `/ai/`,
  },
  image: {
    Icon: ImageOutline,
    name: "admin_console.nav.image",
    description: "admin_console.nav.image_desc",
    href: `/image/`,
  },
};
