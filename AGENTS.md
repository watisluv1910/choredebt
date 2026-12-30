# ChoreDebt Project - Agent Guidance

This document provides general guidance for AI agents working on the ChoreDebt project.

For **DivKit Kotlin DSL syntax only** (how to compose UI with `divan-dsl`), see `AGENTS-DIVKIT.md`. Do not put DSL tutorials here; do not put architecture, HTTP, or auth details in `AGENTS-DIVKIT.md`.

## Project Overview

ChoreDebt is a Spring Boot application for tracking shared expenses and debts within groups. The project follows hexagonal architecture principles. See [ARCHITECTURE.md](ARCHITECTURE.md) for modules, the web/worker split, live updates, and the daily job.

## Architecture

### Module Structure

The project is organized into modules following hexagonal/clean architecture:

- **`domain/`**: Core business entities, models, and repository interfaces
  - Models: `Person`, `DebtOperation`, `Transaction`, etc.
  - Ports: `PersonRepository`, `DebtRepository`, `AuthRepository`, `PushDeliveryPort`, …
  - Pure business logic, no framework dependencies

- **`usecase/`**: Application services and business logic implementations
  - Services: `GetGroupService`, `JoinGroupService`, `GetHistoryService` (Telegram date-window),
    `GetHistoryPageService` / `GetHistoryTransactionService` / `GetLatestHistoryTransactionService`
    (DivKit history), balance/debt services
  - Orchestrates domain entities and repositories
  - Depends only on `domain/` module

- **`web/`**: HTTP application (`ChoredebtWebApplication`) — inbound-web, inbound-rest, outbound-db,
  outbound-keycloak, outbound-push
- **`worker/`**: Telegram worker (`ChoredebtWorkerApplication`) — inbound-tg, outbound-db, outbound-push,
  daily chore job

Adapters depend on `usecase/`, not on each other. Classpath is the gate between
web and worker: no `web`/`worker` Spring profiles.

### Key Principles

1. **Hexagonal Architecture**: Adapters can only depend on usecase module, not on each other
2. **Dependency Inversion**: High-level modules don't depend on low-level implementations
3. **Separation of Concerns**: UI markup (DivKit DSL) is separate from business logic in usecase services

## Key Directories

- `adapters/inbound-rest/src/main/kotlin/tk/vhhg/choredebt/div/`: DivKit UI and REST delivery
  - `page/`: Screen/card builders (`RegisterPage`, `DebtsPage`, `BottomNavBar`, `HistoryRow`, …)
  - `template/`: Reusable DSL helpers/templates (`textFieldWithHint`, `numberField`, `navButton`, …)
  - Controllers / factories: `DivController`, `DebtsDivController`, `DebtsCardFactory`
  - `DivCommand.kt`: Parses/builds action path URLs for backend commands
  - `sse/`: Server-sent events for live card updates

- `domain/src/main/kotlin/tk/vhhg/choredebt/`:
  - `model/`: Data classes
  - `port/`: Repository interfaces

- `usecase/src/main/kotlin/tk/vhhg/choredebt/service/`: Application services

- `adapters/inbound-web/src/main/`: Browser UI
  - `kotlin/.../web/`: Page controllers, `WebAuthInterceptor`, `WebFormats`
  - `resources/templates/`: Thymeleaf pages; `fragments/shell.html` holds the common head and header
  - `resources/static/`: `css/app.css`, one script per page, `js/live.js`, `js/pwa.js`, `sw.js`

## Build System

- **Build tool**: Gradle with Kotlin DSL
- **Language**: Kotlin
- **Framework**: Spring Boot

### Common Commands

- Compile DivKit UI module: `gradle :adapters:inbound-rest:compileKotlin`
- Use `--console=plain` to reduce output noise
- Gradle daemon is pre-started for faster builds
- **Gradle timeouts**: If gradle compilation times out (takes >2 minutes), this is normal. Do NOT attempt to stop gradle daemons or kill processes. Wait for user assistance and retry compilation as needed.
- **NEVER use timeout command**: Do NOT run gradle with `timeout 300 gradle ...` or any other timeout length. Use the regular gradle command without timeout wrappers.
- Only compile, do not run the whole application unless specifically requested

### Dependencies

Key dependencies in `adapters/inbound-rest`:

- `com.yandex.divkit.kotlin-json-builder:divan-dsl:32.45.0`: DivKit Kotlin DSL
- `org.springframework.boot:spring-boot-starter-webmvc`: Spring Web MVC
- Project modules: `:usecase`

## DivKit UI in this project

UI is built with the DivKit Kotlin DSL (`AGENTS-DIVKIT.md`). Cards are typically produced as JSON strings via helpers like:

```kotlin
private fun card(div: DivScope.() -> Div) = divan { data(logId = "scaffold", div = div()) }
```

### Layout of screens (current)

Authenticated main flow is **multiple DivViews** (not a single in-card `state` host):

- Debts card, splitter widget, bottom nav, history rows are separate cards assembled by `DebtsCardFactory` / controllers
- Bottom nav items fire `choredebt://nav?tab=<id>` (handled in the Android app)
- Register/login remains a DivKit form (`RegisterPage`) served for unauthenticated clients

Older in-card navigation (`RootNavHost` + `div-action://set_state`) existed in previous commits and is valid DSL, but is not the current multi-card architecture.

### REST / Div endpoints (high level)

- `GET /div`: Initial DivKit UI (register vs authenticated scaffold depending on auth)
- `PATCH /div`: Processes UI actions; returns `div-patch` updates (`divanPatch { patch(...) }`)
- History paging and debts-related routes live on the debts/div controllers (e.g. history cursor API returning row card JSON)

Exact paths and DTOs: read the controllers under `div/`.

### Authentication and custom URL schemes

- Bearer tokens issued by Keycloak: `Authorization: Bearer <token>`
- Token install from UI: `choredebt://set-tokens?access=...&refresh=...`
- Tab navigation: `choredebt://nav?tab=...`
- Backend commands often go through download-style actions whose path is parsed by `DivCommand` (`command/param/value/...` with `encodeUri` on values)

### Variables that survive full card re-parse

Card-local `booleanVariable(...)` resets when the card JSON is replaced. State that must survive a full re-render (e.g. `showHidden` on the debts card, `currentDestination` on the nav bar) is declared in an **external** Android `DivVariableController` attached to that DivView. The card may reference `@{showHidden}` / `@{currentDestination}` without declaring those variables in-card.

### Action / patch conventions

- Prefer typed DSL actions (`actionDownload`, `actionArrayInsertValue`, …) described in `AGENTS-DIVKIT.md`
- Patches may update structure via `patchChange` and/or run `onAppliedActions` (e.g. insert into a client array variable) with empty `changes`
- Domain data for screens comes from usecase services; controllers/factories call services and pass results into `DivScope` builders

### UI code organization

- Page builders: `internal fun DivScope.Name(...): Div = ...`
- Shared visuals: `div/template/` (full `template`/`render` **or** simple `DivScope` extensions)
- Mimic existing pages; keep business rules in usecase, not in DSL files

## Browser UI in this project

- Server-rendered Thymeleaf with HTMX and small scripts; no framework and no build step
- The app is stateless: no `HttpSession`, no flash attributes. A `POST` redirects back with `?notice=` / `?error=`, or
  returns an HTMX fragment
- Every unsafe request carries the CSRF token: hidden `_csrf` field, or header `X-XSRF-TOKEN` from scripts
- `PersonId`, `ChoreId`, and other value classes have mangled getters that Spring EL cannot read; use the helpers in
  `WebFormats`
- Mark a region that must refresh live with an `id` and `data-live="debts|chores|members"`
- Raise the number in `CACHE` of `sw.js` after changing a file listed in its `OFFLINE_FILES`
- Notification texts live in `PushFormatter`, debt sentences for every channel in `DebtFormatter`

## Development Workflow

1. Study existing similar implementations
2. Follow patterns already in the tree
3. Compile frequently: `gradle :adapters:inbound-rest:compileKotlin`
4. Document **DSL** discoveries in `AGENTS-DIVKIT.md`; document **project/architecture** discoveries here
5. Respect hexagonal boundaries

## Important Notes

- **Do not touch `inbound-tg/`** unless the task is explicitly about the Telegram adapter
- **Module dependencies**: Adapters → Usecase → Domain (never adapters → other adapters)
- **No framework code in domain**: Domain module should be pure Kotlin with no Spring annotations
- **Service layer**: Business logic in usecase services, not controllers
- **DivKit DSL**: Learn from `AGENTS-DIVKIT.md` and existing `div/**/*.kt` — do not extract DSL jars for guidance
- Prefer Kotlin type inference in DivKit markup (see style section in `AGENTS-DIVKIT.md`)

## Testing

- Prefer compilation and existing unit/controller tests under `adapters/inbound-rest/src/test` and
  `adapters/inbound-web/src/test`
- Manual client checks may still be needed for visual/interaction behavior
- Deprecation warnings from `DivScope.color` / `DivScope.url` are expected noise

## Getting Help

- DivKit **language**: `AGENTS-DIVKIT.md` and https://divkit.tech/docs/en/
- Architecture / endpoints / auth: this file and the controllers/services in the repo
- Ask the user when the intended product behavior is unclear
