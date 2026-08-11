# ChoreDebt Project - Agent Guidance

This document provides general guidance for AI agents working on the ChoreDebt project. For DivKit-specific UI development guidance, see `AGENTS-DIVKIT.md`.

## Project Overview

ChoreDebt is a Spring Boot application for tracking shared expenses and debts within groups. The project follows hexagonal architecture principles.

## Architecture

### Module Structure

The project is organized into modules following hexagonal/clean architecture:

- **`domain/`**: Core business entities, models, and repository interfaces
  - Models: `Person`, `DebtOperation`, `Transaction`, etc.
  - Repository interfaces (ports): `PersonRepository`, `DebtRepository`, `AuthRepository`
  - Pure business logic, no framework dependencies

- **`usecase/`**: Application services and business logic implementations
  - Services: `GetGroupService`, `GetGroupPasswordService`, `GetHistoryService`
  - Orchestrates domain entities and repositories
  - Depends only on `domain/` module

- **`adapters/`**: Infrastructure adapters and delivery mechanisms
  - `inbound-rest/`: REST API controllers (including DivKit UI)
  - `inbound-tg/`: Telegram bot adapter
  - `outbound-db/`: Database implementations
  - Adapters depend on `usecase/`, not on each other

### Key Principles

1. **Hexagonal Architecture**: Adapters can only depend on usecase module, not on each other
2. **Dependency Inversion**: High-level modules don't depend on low-level implementations
3. **Separation of Concerns**: UI logic separated from business logic

## Key Directories

- `adapters/inbound-rest/src/main/kotlin/tk/vhhg/choredebt/div/`: DivKit UI definitions (see AGENTS-DIVKIT.md for guidance on DivKit usage for backend driven UI)
  - `page/`: UI page components (RegisterPage, MainPageContent, ProfilePage, RootNavHost)
  - `template/`: Reusable UI component templates (ButtonTemplate, PersonChipTemplate, etc.)
  - `DivController.kt`: REST controller handling DivKit requests
  - `DivCommand.kt`: Utility for constructing action URLs

- `domain/src/main/kotlin/tk/vhhg/choredebt/`:
  - `model/`: Data classes (Person, DebtOperation, etc.)
  - `port/`: Repository interfaces

- `usecase/src/main/kotlin/tk/vhhg/choredebt/service/`: Application services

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

## Backend Integration

### REST Endpoints

- `GET /div`: Returns initial DivKit UI card
  - Requires `Authorization` header for authenticated users
  - Returns `RegisterPage` for unauthenticated users
  - Returns `RootNavHost` for authenticated users

- `PATCH /div`: Processes UI actions and returns updates
  - Request body contains action URL from DivKit
  - Returns `div-patch` format updates
  - Parsed by `DivCommand` class

### Authentication

- Uses Bearer token authentication
- Tokens passed via `Authorization: Bearer <token>` header
- Token management via `AuthRepository` in domain layer
- Special URL scheme: `choredebt://set-tokens?access=...&refresh=...` sets auth tokens

### Action Processing

- Action URLs follow format: `div-action://download?url=command/param1/value1/param2/value2...`
- Values are URL-encoded; use `encodeUri()` in expressions
- `DivCommand` class parses these URLs into structured data

## Development Workflow

1. **Study existing code**: Look at similar implementations before making changes
2. **Follow patterns**: Mimic the style and structure of existing code
3. **Compile frequently**: Use `gradle :adapters:inbound-rest:compileKotlin` to check for errors
4. **Update documentation**: Add to `AGENTS-DIVKIT.md` when learning new DivKit patterns
5. **Respect architecture**: Don't violate hexagonal architecture principles

## Important Notes

- **Do not touch `inbound-tg/` module**: It's not needed for DivKit development
- **Module dependencies**: Adapters → Usecase → Domain (never adapters → other adapters)
- **No framework code in domain**: Domain module should be pure Kotlin with no Spring annotations
- **Service layer**: All business logic goes in usecase services, not in controllers
- **DivKit-specific guidance**: See `AGENTS-DIVKIT.md` for detailed UI development patterns
- **Template usage**: Use templates in `div/template/` package to reduce UI code duplication and ensure consistency

## Testing

- No specific DivKit tests exist in the codebase
- Rely on compilation success as primary validation
- Manual testing may be required for UI behavior
- Check for deprecation warnings (can usually be ignored but note for updates)

## Update Process

When implementing new features:

1. Study existing similar implementations
2. Add guidance to documentation files as you learn
3. Test with compilation and manual verification
4. Update guidance based on lessons learned

## Getting Help

- For DivKit questions: Consult `AGENTS-DIVKIT.md` and official DivKit documentation
- For architecture questions: Refer to this document and examine existing code
- Ask the user for clarification when unsure about implementation approach
