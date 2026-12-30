# SOMNISENSE ADVANCED — Design System Specification

**Primary Token Source (Authoritative):** `frontend/src/styles/tokens.css` (lines 1–187) and `frontend/src/styles/index.css` (lines 1–88).  
**External Visual Reference (Reference Only — NOT Precedent Over Code):** TweakCN theme `https://tweakcn.com/themes/cmmea3qbd000004jvb99v39cd` (cannot be fetched in this offline sandbox; **code tokens in `tokens.css` take precedence**). Do not import demo/finance copy or actions.  
**Palette Name in Code:** `"Calm Clinical Telemetry"` — light-first scientific palette targeting WCAG 2.2 AA (`>= 4.5:1` text contrast; verify exact rendered pairs in Figma contrast checker).

---

## 1. Color Tokens (Exact Values from `tokens.css`)

### Surfaces & Ink
| Semantic Token | Tailwind Utility | Light Value | Dark Value (`[data-theme="dark"]` / `.dark`) | Usage |
|---|---|---|---|---|
| `--surface-canvas` | `bg-canvas` | `#f3f6f9` | `#09111a` | Page viewport background |
| `--surface-panel` | `bg-panel` | `#ffffff` | `#101b28` | Cards, sidebar, header, dialogs, form controls |
| `--surface-subtle` | `bg-subtle` | `#eef3f7` | `#152333` | Grouped metadata boxes, secondary buttons, footer notes |
| `--surface-muted` | `bg-muted` | `#e2e9f0` | `#1e3044` | Hover fills on subtle surfaces |
| `--text-primary` | `text-ink` | `#0d1b2a` | `#f1f5f9` | Headings, primary data, table values |
| `--text-secondary` | `text-ink-secondary` | `#2c4157` | `#cbd5e1` | Body prose, nav links, secondary labels |
| `--text-muted` | `text-ink-muted` | `#4b627a` | `#94a3b8` | Metadata keys, timestamps, captions |
| `--text-on-accent` | `text-ink-inverse` | `#ffffff` | `#062130` | Text on primary accent buttons |

### Borders & Brand Accents
| Semantic Token | Tailwind Utility | Light Value | Dark Value | Usage |
|---|---|---|---|---|
| `--border-subtle` | `border-border` | `#dbe4ed` | `#1e2f43` | Default card, row, and divider borders |
| `--border-strong` | `border-border-strong` | `#becbd9` | `#324863` | Emphasized containers |
| `--border-control` | `border-border-control` | `#60758c` | `#60758c` | Inputs, selects, outline/secondary buttons |
| `--accent-primary` | `bg-accent` / `text-accent` | `#0b4f6c` | `#5cc3e6` | Primary CTA, active icon, focus accents |
| `--accent-primary-hover` | `hover:bg-accent-hover` | `#083b51` | `#8fd6ee` | Hover state for primary button |
| `--accent-primary-soft` | `bg-accent-soft` | `#e6f2f6` | `#102e40` | Active nav item, icon chip, selected row |
| `--accent-primary-border` | `border-accent-border` | `#8ec0d4` | `#1e607c` | Active nav / selected card border |
| `--focus-ring` | `outline-focus` | `#0b4f6c` | `#8fd6ee` | `2px solid`, `offset: 2px` (`:focus-visible`) |
| `--success-accent` | `text-success` | `#0f766e` | `#2dd4bf` | Participant portal accent & positive check icon |
| `--success-soft` | `bg-success-soft` | `#e6f6f4` | `#0a2e2c` | Participant portal icon chip |

### Semantic Status Groups (Always Paired with Text + Icon)
| Group | Background (L / D) | Border (L / D) | Foreground (L / D) | Meaning |
|---|---|---|---|---|
| `neutral` | `#f1f5f9` / `#1e293b` | `#94a3b8` / `#475569` | `#334155` / `#e2e8f0` | Unknown, queued, stored-only, `NO RUN`, inactive |
| `info` | `#eaf3fb` / `#13284a` | `#60a5fa` / `#3b82f6` | `#1e40af` / `#bfdbfe` | Draft, active workspace badge, read-only role notice |
| `success` | `#ecfdf5` / `#05382c` | `#34d399` / `#10b981` | `#065f46` / `#a7f3d0` | Operation succeeded, finalized, `RELEASED`, `READY` (NOT clinical validation) |
| `warning` | `#fffbeb` / `#3b1c04` | `#d97706` / `#f59e0b` | `#78350f` / `#fde68a` | Non-clinical banner, `NEEDS_MAPPING`, `ABSTAINED_FULL`, `READY_WITH_WARNINGS`, prototype notices |
| `danger` | `#fef2f2` / `#3f0c0c` | `#dc2626` / `#ef4444` | `#991b1b` / `#fecaca` | Validation/API error, `BLOCKED`, `FAILED`, destructive confirmation |

> **Known CSS Token Typo Defect (Source Observation):** `PatientReleasedReportsSection.tsx:122` uses `border-status-error-border bg-status-error-bg text-status-error-fg`, which are **undefined** in `tokens.css` (should be `status-danger-*`). Tracked in `BLK-11`. Also `SettingsPage.tsx:297`, `TenantGovernancePanel.tsx:131`, and `UserGovernancePanel.tsx:253` reference `text-danger` (undefined; should be `text-status-danger-fg`). Figma must use the canonical `status-danger-*` tokens.

---

## 2. Typography, Spacing, Radii, Shadows, Motion & Layout

| Category | Token / Value | Source |
|---|---|---|
| Sans stack | `"Segoe UI Variable Text", "Segoe UI", -apple-system, BlinkMacSystemFont, "Helvetica Neue", Arial, sans-serif` | `tokens.css:54` |
| Display stack | `"Segoe UI Variable Display", "Segoe UI Variable Text", "Segoe UI", -apple-system, BlinkMacSystemFont, sans-serif` (`letter-spacing: -0.02em` on `h1`–`h3`) | `tokens.css:55`, `index.css:23-28` |
| Mono stack | `"Cascadia Mono", "Cascadia Code", ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", monospace` | `tokens.css:56` |
| Numeric alignment | `.tabular-nums` (`font-variant-numeric: tabular-nums`) on KPIs, durations, timestamps, counts, hashes | `index.css:49-51` |
| Radii | `--radius-token-sm: 0.375rem` (6px, badges), `--radius-token-md: 0.625rem` (10px, buttons/inputs/cards), `--radius-token-lg: 0.875rem` (14px, hero/dialogs) | `tokens.css:59-61` |
| Shadows | `xs`: `0 1px 2px 0 rgb(13 27 42 / 0.04)`; `sm`: `0 2px 6px -1px rgb(13 27 42 / 0.06), 0 1px 2px -1px rgb(13 27 42 / 0.04)`; `md`: `0 12px 28px -8px rgb(13 27 42 / 0.12), 0 4px 10px -4px rgb(13 27 42 / 0.06)` (darker alphas in dark theme) | `tokens.css:64-66,120-122` |
| Motion | `--duration-fast: 130ms`, `--duration-normal: 200ms`, `--ease-standard: cubic-bezier(0.2, 0, 0, 1)`; `ss-fade-up` 6px entrance; `@media (prefers-reduced-motion: reduce)` disables all transitions/animations | `tokens.css:69-71`, `index.css:60-87` |
| Hero surface | `.ss-hero-surface`: subtle dual radial gradient (`accent-primary` 9%, `success-accent` 7%) | `index.css:54-58` |
| Shell dimensions | `--sidebar-width: 16.5rem` (264px), `--topbar-height: 3.75rem` (60px), content container `max-w-7xl` (1280px), padding `px-4 sm:px-6 lg:px-8` | `tokens.css:74-75`, `AppShell.tsx:82` |

### Heading Hierarchy Observed in Pages (Tailwind classes — design recommendation for Figma text styles)
- **Page H1:** `text-2xl sm:text-3xl font-semibold tracking-tight` (24px → 30px; Portal entry hero `text-3xl sm:text-4xl lg:text-[2.75rem]`).
- **Card / Section H2:** `text-base` (16px) or `text-xl` (20px on portal entry cards), `font-semibold`.
- **Body:** `text-sm` (14px), `leading-5` / `leading-6`.
- **Table / Form / Metadata:** `text-xs` (12px), compact monospace `text-[11px]` / `text-[10px]` for eyebrow group labels and UUID/hash captions.

---

## 3. Core UI Primitives (`frontend/src/components/ui/`)

| Component | Variants / Props | Key Sizing & States |
|---|---|---|
| `Button` (`Button.tsx`) | `primary`, `secondary`, `outline`, `ghost`, `danger`; `asChild`, `loading`, `leftIcon`, `rightIcon` | `sm`: `h-8 px-2.5 text-xs`; `md`: `h-9 px-3.5 text-sm`; `lg`: `h-10 px-4 text-sm`. `loading` swaps left icon for spinner + `aria-busy="true"`; `disabled` uses `opacity-50`. |
| `Badge` (`Badge.tsx`) | `neutral`, `info`, `success`, `warning`, `danger`; `mono`, `icon` | `rounded-sm border px-2 py-0.5 text-xs font-medium leading-4`. |
| `StatusBadge` (`StatusBadge.tsx`) | `shell-only` (info/Layers), `unconnected` (neutral/Info), `planned` (neutral/Clock), `active` (success/CheckCircle2), `warning` (warning/AlertTriangle), `error` (danger/AlertCircle) | Always renders icon + text label (never color-only). |
| `Card` (`Card.tsx`) | `Card`, `CardHeader`, `CardTitle`, `CardDescription`, `CardContent` | White panel (`bg-panel`), subtle border (`border-border`), `rounded-md`/`rounded-lg`. |
| `Input` / `Label` | Standard form controls | `h-9` height, `border-border-control`, `focus-visible:outline-2 outline-focus`. |
| `EmptyState` / `ErrorState` / `LoadingState` | Icon, title, description, optional `code` badge, `onRetry` / `action` | Used uniformly for loading, empty, 403/500, and retryable network failures. |
| `IconButton` / `Tooltip` / `Separator` / `ErrorBoundary` | Radix Tooltip (`delayDuration={300}`), header icon buttons, sidebar dividers | Accessible `aria-label` required on every `IconButton`. |

---

## 4. Responsive Breakpoints & Accessibility Rules

- **Breakpoints:**
  - `< 640px` (mobile, tested at `390×844` in project UX checks): single-column stacked cards, horizontal-scroll tables (`overflow-x-auto min-w-[540px..640px]`), `MobileNavDrawer`, compact `TopHeader` (`SessionStatusControl compact`).
  - `640px–1023px` (tablet): 2-column summary grids (`sm:grid-cols-2`), drawer navigation.
  - `1024px–1439px` (laptop): persistent `264px` sidebar (`lg:block`), compact `TopHeader` controls (`WIDE_HEADER_QUERY = '(min-width: 1440px)'`, `TopHeader.tsx:15`).
  - `>= 1440px` (wide desktop): full `SessionStatusControl` labels in `TopHeader`, `max-w-7xl` content container.
- **Accessibility Targets (implemented conventions — NOT runtime audited here):**
  - Skip link `#main-content` (`AppShell.tsx:52-58`).
  - Landmark regions (`<header>`, `<aside>`, `<nav aria-label>`, `<main>`, `role="region"` for banner/notifications).
  - Non-color indicators on every status badge (icon + explicit label).
  - `role="alert"` on errors, `role="status"` + `aria-live="polite"` on feedback banners.
  - `Escape` closes `GuidedMappingModal`, `NotificationBellMenu`, `MobileNavDrawer`.
  - Charts (`EventTimelineViewer`): relative seconds (`t_rel_s`), explicit units, distinct abstention shading (never implied "normal/negative"), calm palette.
  - Reduced motion respected via global CSS rule (`index.css:76-87`).
  - **Limitation:** Static CSS tokens do NOT prove rendered WCAG 2.2 AA contrast ratios across every component combination; run automated contrast checks inside Figma and browser tooling during design QA.
