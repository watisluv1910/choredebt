# DivKit Development Guide for AI Agents

**For general project information (architecture, build system, modules), see `AGENTS.md`. This file focuses specifically on DivKit UI development.**

## Purpose of This File

This document is a living reference guide for AI agents working with DivKit in the ChoreDebt project. Its purpose is to:

1. **Accumulate knowledge** about DivKit patterns as you implement features
2. **Provide practical guidance** based on real implementation experience in this project
3. **Serve as a quick reference** for DivKit DSL syntax, patterns, and best practices
4. **Document project-specific conventions** for backend-driven UI development

**IMPORTANT**: Every time you implement a new DivKit feature or discover a new pattern, you MUST update this file with your learnings. This creates a virtuous cycle where each agent benefits from the collective knowledge of previous agents.

## Core DivKit Concepts

### DSL Basics

- Use `divan { ... }` to create a DivKit card
- Inside `divan`, call `data(logId = "id", states = ...)` to define UI
- Use `singleRoot(div = ...)` for single-state layouts
- Elements are created using factory functions: `container()`, `text()`, `input()`, `switch()`, etc.

### Variables and Data Binding

- Define variables in `variables` parameter: `listOf(stringVariable(name = "var", value = ""))`
- Input elements bind via `textVariable = "varName"`
- Switch elements bind via `isOnVariable = "varName"` (requires `booleanVariable`)
- Variables are referenced in expressions: `@{varName}`

### Expression Syntax

- Expressions are evaluated at runtime: `@{expression}`
- Ternary operator: `@{condition ? 'trueValue' : 'falseValue'}`
- URL encoding: `@{encodeUri(variable)}`
- Nested expressions: `@{encodeUri(booleanVar ? 'r' : 'l')}`
- **Always use single quotes** inside expressions for string literals

### Actions and HATEOAS

- Actions enable interactivity: `action(logId = "...", url = url("..."))`
- Project uses custom URL schemes:
  - `div-action://download?url=...` triggers backend actions
  - `choredebt://set-tokens?access=...&refresh=...` sets auth tokens
- Use `DivCommand` for constructing action URLs:
  ```kotlin
  val cmd = DivCommand("commandName") {
      put("paramKey", "variableName")
  }
  // cmd.action generates: div-action://download?url=commandName/paramKey/@{encodeUri(variableName)}/...
  ```
- Or manually construct URLs with expressions

## Project Structure for DivKit UI

- **Location**: `adapters/inbound-rest/src/main/kotlin/tk/vhhg/choredebt/div/`
- **Pages**: `page/` subdirectory contains UI components
- **Controller**: `DivController.kt` handles HTTP requests
- **Command parser**: `DivCommand.kt` parses action URLs

### File Organization Pattern

```
page/
├── RegisterPage.kt        # Authentication form
├── MainPageContent.kt     # Main dashboard content (returns Div, not state)
├── ProfilePage.kt         # User profile content (returns Div, not state)
└── RootNavHost.kt         # Navigation state container
```

## State Management and Navigation

### Multi-Page Navigation Pattern

Use `state` element to create navigation between screens within a single card:

```kotlin
// RootNavHost.kt - Navigation container only
internal fun DivScope.RootNavHost(...): Div = state(
    id = "rootNavHost",
    states = listOf(
        stateItem(stateId = "main", div = MainPageContent(...)),
        stateItem(stateId = "profile", div = ProfilePage(...))
    )
)

// MainPageContent.kt - Page content only (no state wrapper)
internal fun DivScope.MainPageContent(...): Div = gallery(...)

// ProfilePage.kt - Page content only (no state wrapper)  
internal fun DivScope.ProfilePage(...): Div = container(...)
```

### Navigation Actions

```kotlin
// Navigate to profile
action(
    logId = "nav_profile",
    url = url("div-action://set_state?state_id=0/rootNavHost/profile&temporary=false")
)

// Navigate back to main
action(
    logId = "nav_back",
    url = url("div-action://set_state?state_id=0/rootNavHost/main&temporary=false")
)
```

**Navigation Path Format**: `div_data_state_id/div_id/state_id`
- `0`: Index of state in data (usually 0 for single state)
- `rootNavHost`: ID of the state element
- `profile`: Target stateId
- `temporary=false`: Persistent state change

## Common UI Patterns

### Container Layouts

```kotlin
container(
    id = "uniqueId",
    orientation = vertical, // or horizontal
    items = listOf(...),
    width = matchParentSize(), // or wrapContentSize(), fixedSize(value)
    paddings = edgeInsets(top = 16, bottom = 16, left = 16, right = 16)
)
```

**Shortcut functions**: Use `row()` for `container(orientation = horizontal)` and `column()` for `container(orientation = vertical)`:

```kotlin
row(
    items = listOf(text("Left"), text("Right")),
    itemSpacing = 8
)

column(
    items = listOf(text("Top"), text("Bottom")),
    itemSpacing = 16
)
```

**Wrap layout**: For wrapping containers (like person chips), use `layoutMode = wrap`:

```kotlin
row(
    layoutMode = wrap,
    paddings = edgeInsets(all = 16),
    itemSpacing = 8,
    lineSpacing = 8,
    items = listOf(...)
)
```

### Text Elements

```kotlin
text(
    text = "Hello",
    fontSize = 32,
    fontWeight = bold,
    alignmentHorizontal = center,
    actions = listOf(action(...))
)
```

### Input Forms

```kotlin
input(
    textVariable = "username",
    hintText = "Username",
    fontSize = 32,
    alignmentHorizontal = center
)
```

### Switch Elements (Binary Choice)

```kotlin
// Define boolean variable
booleanVariable(name = "toggleState", value = false)

// Use switch element
switch(
    isOnVariable = "toggleState",
    width = fixedSize(80),
    height = fixedSize(48),
    alignmentHorizontal = center
)

// Layout with labels
container(
    orientation = horizontal,
    items = listOf(
        text(text = "Off", fontSize = 32),
        switch(isOnVariable = "toggleState"),
        text(text = "On", fontSize = 32)
    )
)
```

### Dynamic Lists

```kotlin
// Map backend data to UI elements
container(
    layoutMode = wrap,
    items = getGroupService(user.second).map { person: Person ->
        text(
            text = person.name,
            fontSize = 28,
            background = listOf(solidBackground(color = color("#0E000000")))
        )
    }
)
```

### Bottom App Bar Pattern

Use a container with vertical orientation containing a state element and a bottom navigation bar:

```kotlin
internal fun DivScope.RootNavHost(
    user: Pair<String, PersonId>,
    // ... services
): Div = container(
    orientation = vertical,
    items = listOf(
        state(
            id = "rootNavHost",
            height = matchParentSize(),  // Takes remaining space
            states = listOf(
                stateItem(stateId = "main", div = MainPageContent(...)),
                stateItem(stateId = "profile", div = ProfilePage(...))
            )
        ),
        container(
            orientation = horizontal,
            height = fixedSize(80),  // Fixed height bottom bar
            width = matchParentSize(),
            paddings = edgeInsets(top = 8, bottom = 8, left = 16, right = 16),
            itemSpacing = 8,
            items = listOf(
                text(
                    text = "Main",
                    fontSize = 32,
                    alignmentHorizontal = center,
                    alignmentVertical = center,
                    width = matchParentSize(),  // Equal width distribution
                    height = matchParentSize(),
                    border = border(cornerRadius = 16),
                    background = listOf(solidBackground(color = color("#FFBCDEF0"))),
                    actions = listOf(action(
                        logId = "nav_main",
                        url = url("div-action://set_state?state_id=0/rootNavHost/main&temporary=false")
                    ))
                ),
                text(
                    text = "Profile",
                    fontSize = 32,
                    alignmentHorizontal = center,
                    alignmentVertical = center,
                    width = matchParentSize(),  // Equal width distribution  
                    height = matchParentSize(),
                    border = border(cornerRadius = 16),
                    background = listOf(solidBackground(color = color("#FFD0B0D0"))),
                    actions = listOf(action(
                        logId = "nav_profile",
                        url = url("div-action://set_state?state_id=0/rootNavHost/profile&temporary=false")
                    ))
                )
            )
        )
    )
)
```

**Key Points:**
- State element uses `matchParentSize()` to occupy remaining space
- Bottom bar uses `fixedSize()` for consistent height
- Navigation buttons use `matchParentSize()` width for equal distribution
- Remove navigation buttons from individual pages when using bottom bar

## Backend Integration Patterns

### Service Usage

Profile pages and other UI components use services from `@usecase/` module:

```kotlin
internal fun DivScope.ProfilePage(
    user: Pair<String, PersonId>,  // From auth: username and PersonId
    getGroupService: GetGroupService,  // Get people in same group
    getGroupPasswordService: GetGroupPasswordService,  // Get group password
): Div = container(...)
```

### Action URL Format

Backend expects: `command/param1/value1/param2/value2...`
- Values must be URL-encoded: `@{encodeUri(variable)}`
- Parsed by `DivCommand` class in backend

### Patch Updates

The backend supports PATCH requests to update parts of the UI:
- `PATCH /div` processes actions and returns UI updates
- Returns `div-patch` format for partial UI updates
- Controller uses `divanPatch { patch(changes = ...) }` to generate patches
- On-applied actions can be specified for post-update operations

Example patch generation:
```kotlin
divanPatch {
    patch(
        changes = listOf(
            patchChange(
                id = "regpage",
                items = listOf(RootNavHost(...))
            )
        ),
        onAppliedActions = listOf(
            action(
                logId = "stokens",
                url = url("choredebt://set-tokens?access=...&refresh=...")
            )
        )
    )
}
```

## Complete Examples

### Register Page with Switch

```kotlin
internal fun DivScope.RegisterPage(): Div {
    infix fun String.withHint(hint: String) = input(
        textVariable = this,
        hintText = hint,
        fontSize = 32,
    )
    return container(
        id = "regpage",
        variables = listOf(
            stringVariable(name = "username", value = ""),
            stringVariable(name = "password", value = ""),
            booleanVariable(name = "lr_switch", value = false), // Login/Register toggle
            stringVariable(name = "grp", value = ""),
        ),
        orientation = vertical,
        items = listOf(
            "username" withHint "Username",
            "password" withHint "Password",
            container(
                orientation = horizontal,
                items = listOf(
                    text(text = "Login", fontSize = 32),
                    switch(isOnVariable = "lr_switch"),
                    text(text = "Register", fontSize = 32)
                )
            ),
            "grp" withHint "Group password (optional)",
            text(
                text = "Submit",
                fontSize = 32,
                action = action(logId = "lr").evaluate(
                    // Convert boolean to string in URL
                    url = expression("div-action://download?url=lr/lr/@{encodeUri(lr_switch ? 'r' : 'l')}/username/@{encodeUri(username)}/password/@{encodeUri(password)}/grp/@{encodeUri(grp)}")
                )
            )
        )
    )
}
```

### Profile Page Pattern

```kotlin
internal fun DivScope.ProfilePage(
    user: Pair<String, PersonId>,
    getGroupService: GetGroupService,
    getGroupPasswordService: GetGroupPasswordService,
): Div = container(
    id = "profilePage",
    orientation = vertical,
    items = listOf(
        // Back navigation
        container(
            orientation = horizontal,
            items = listOf(
                text(
                    text = "←",
                    fontSize = 32,
                    actions = listOf(action(
                        logId = "nav_back",
                        url = url("div-action://set_state?state_id=0/rootNavHost/main&temporary=false")
                    ))
                )
            )
        ),
        // User info
        text(text = "Username: ${user.first}", fontSize = 32),
        // Group members
        text(text = "Group Members", fontSize = 36, fontWeight = bold),
        container(
            layoutMode = wrap,
            items = getGroupService(user.second).map { person ->
                text(text = person.name, fontSize = 28, ...)
            }
        ),
        // Group password
        text(text = "Group Password", fontSize = 36, fontWeight = bold),
        text(text = getGroupPasswordService(user.second), fontSize = 32)
    )
)
```

## DSL Reference

### Essential Imports

```kotlin
import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.core.bind
import divkit.dsl.core.reference
import divkit.dsl.scope.DivScope
```

### Common Functions

| Function | Purpose |
|----------|---------|
| `container()` | Layout container |
| `text()` | Text display |
| `input()` | Text input field |
| `switch()` | Toggle switch |
| `gallery()` | Scrollable list |
| `state()` | State container |
| `action()` | User interaction |
| `url()` | URL for actions |
| `expression()` | Dynamic expression |
| `template()` | Create reusable UI component |
| `reference()` | Create typed placeholder for template |
| `bind()` | Bind value to template reference |
| `defer()` | Defer element property to reference |
| `render()` | Instantiate template with bindings |
| `inputRefs()` | Defer input element properties |

### Variable Types

- `stringVariable(name, value)`
- `integerVariable(name, value)`  
- `arrayVariable(name, value)`
- `booleanVariable(name, value)`

## Verified DSL Signatures (divan-dsl 32.45.0)

Signatures below were verified against the `divan-dsl-32.45.0-sources.jar`. This is the authoritative
reference when a signature is in doubt; trust it over older examples in this file.

### Card construction & serialization

- `fun divan(init: DivScope.() -> Data): Divan` — `Divan` has three public fields:
  `card: Data`, `templates: Map<String, Div>`, `supplements`. The JSON shape is
  `{ "card": {...}, "templates": {...} }` — this is what the Android client expects
  (`JSONObject.getJSONObject("templates")` + `getJSONObject("card")`).
- `data(logId: String, div: Div, ...): Data` (the `DataUtils.kt` overload) creates a single-state
  `Data`. There is a second `data(logId: String, states: List<Data.State>, ...)` overload in
  `Data.kt`; prefer the `div =` one. Keep a `card {}` helper so every page returns a valid
  `{templates, card}` JSON string:
  ```kotlin
  private fun card(div: DivScope.() -> Div) = divan { data(logId = "scaffold", div = div()) }
  private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this) // tools.jackson
  ```

### Actions

- `fun DivScope.action(logId: String? = null, url: Url? = null, typed: ActionTyped? = null, ...): Action`
- `fun Action.evaluate(url: ExpressionProperty<Url>? = null, isEnabled/logId/logUrl/referer/target...): Action`
  — **use `.evaluate(url = expression("..."))` whenever the URL contains `@{...}` expressions or a
  custom scheme.** Do NOT bake `@{...}` into a plain `url("...")` string argument.
- Typed actions are built via `fun DivScope.action(typed = <TypedAction>.evaluate(...))`. Example:
  `action(typed = actionDownload().evaluate(url = expression("split/...@{...}")))`.
- **`actionSetVariable(value: TypedValue?, variableName: String?)`** — its `.evaluate(...)` only
  exposes `variableName: ExpressionProperty<String>`; **it cannot take an expression `value`.** To set
  a variable to an expression, use the URL form instead:
  ```kotlin
  action(logId = "toggle").evaluate(
      url = expression("div-action://set_variable?name=showHidden&value=@{!showHidden}")
  )
  ```
  URL forms of typed actions follow `div-action://<type>?<params>`; for `set_variable` the params are
  `name=<var>&value=<value>` (confirmed in DivKit interaction docs).
- `TypedValue` is a sealed interface with: `StringValue`, `IntegerValue`, `NumberValue`, `ColorValue`,
  `BooleanValue`, `UrlValue`, `DictValue`, `ArrayValue`. Helpers: `integerValue(value=...)`,
  `booleanValue(value=...)`, `dictValue(value = mapOf(...))`, etc. These are what `actionSetVariable`
  / `actionArrayInsertValue` `value` params take.
- `Action.evaluate` on `actionDownload()` (and other typed actions) exposes its own expression fields
  (e.g. `url`), which is how expression values get into typed actions.

### Elements

- `fun DivScope.text(text: String? = null, action: Action? = null, fontSize: Int? = null,
  alignmentHorizontal: AlignmentHorizontal? = null, border: Border? = null,
  background: List<Background>? = null, visibility: Visibility? = null, ...): Text`
  `text` is nullable (default `null`), so you can pass no text and set it via evaluate.
- `fun Text.evaluate(text: ExpressionProperty<String>? = null, visibility: ExpressionProperty<Visibility>? = null, ...)`
  — used for dynamic text and dynamic visibility: `text(...).evaluate(text = expression("@{...}"))`.
- `fun DivScope.gallery(id: String? = null, height: Size? = null, orientation: Gallery.Orientation? = null,
  items: List<Div>? = null, ...)` — `orientation = vertical` works (`vertical` is a DivScope enum
  property). Use `height = matchParentSize()` for a scrollable full-height list card.
- `fun DivScope.container(id: String? = null, orientation: Container.Orientation? = null,
  items: List<Div>? = null, variables: List<Variable>? = null, ...): Container`
- `fun DivScope.row(items: List<Div>? = null, ...): Container` — shorthand for
  `container(orientation = horizontal)`.
- `fun DivScope.switch(isOnVariable: String? = null, ...): Switch` — the `div-switch` element
  (use as a checkbox); `is_on_variable` is required. `checked` ⟺ `is_on_variable == true`.
- `fun <T : Div> DivScope.render(template: Template<T>, resolutions: List<Resolution<out Any>>): T`
  — template render results are `Div` and can be placed directly in an `items` list.

### Variables & expressions

- `fun DivScope.stringVariable(name: String, value: String): StringVariable`
- `fun DivScope.booleanVariable(name: String, value: Boolean): BooleanVariable`
  (note: serializes as `"value": 0/1` in JSON, not `true/false`).
- `fun expression(...)` lives in `divkit.dsl.core.expression` — always import it explicitly.
- Boolean negation in expressions: `@{!showHidden}`. Ternary with single-quoted literals:
  `@{cond ? 'a' : ''}`. URL-encode values with `@{encodeUri(variable)}`.
- Enum value properties (`vertical`, `center`, `bold`, `number`, ...) are available on `DivScope`
  after `import divkit.dsl.*` — do not import individual enum classes.

### Visibility

- `visible` / `invisible` / `gone`. `gone` removes the element from layout (takes no space);
  `invisible` keeps space. Visibility is inherited from parent (parent hidden ⇒ children hidden).
- Dynamic collapse: `container(...).evaluate(visibility = expression("@{showHidden ? 'visible' : 'gone'}"))`.

### Deprecations (acceptable, consistent with existing code)

- `DivScope.color(argb: String)` and `DivScope.url(url: String)` are deprecated in favor of
  standalone `color()`/`url()`; within a `DivScope` receiver the receiver version still wins, so the
  deprecated overloads are used throughout the codebase. Treat the resulting warnings as noise.

### Layout and Sizing

- `wrapContentSize()`: Size to content
- `fixedSize(value)`: Fixed size in dp
- `matchParentSize()`: Fill available space
- `edgeInsets()`: Padding and margins

## Best Practices

1. **Follow Existing Patterns**: Mimic style in similar existing pages
2. **Variables for State**: Bind interactive elements to variables
3. **Unique IDs**: Container IDs should be unique within page
4. **URL Encoding**: Always use `@{encodeUri(var)}` for URL parameters
5. **Service Layer**: Use `@usecase/` services, not direct repository access
6. **Separation of Concerns**: Navigation logic in `RootNavHost`, page content in separate files
7. **Use Templates for Reusability**: Create template components for common UI patterns (buttons, input fields, etc.)

## Common Pitfalls

- **Undefined Variables**: Define variables before referencing them
- **Name Mismatch**: Ensure variable names match between definition and usage
- **URL Format**: Action URLs must match backend expected format
- **State Path**: Navigation path may need adjustment based on hierarchy
- **Expression Quotes**: Use single quotes inside expressions: `@{var ? 'yes' : 'no'}`

## Documentation Map

Quick reference linking DivKit concepts to official documentation:

- **Visibility**: https://divkit.tech/docs/en/concepts/visual
- **Actions & Interactions**: https://divkit.tech/docs/en/concepts/interaction  
- **Variables**: https://divkit.tech/docs/en/concepts/variables
- **Expressions**: https://divkit.tech/docs/en/concepts/expressions
- **Embedded Functions**: https://divkit.tech/docs/en/concepts/functions
- **Android Integration**: https://divkit.tech/docs/en/quickstart/android
- **update_structure action**: https://divkit.tech/docs/en/concepts/divs/2/div-action-update-structure
- **array_remove_value action**: https://divkit.tech/docs/en/concepts/divs/2/div-action-array-remove-value
- **item_builder (Dynamic Lists)**: https://divkit.tech/docs/en/concepts/item_builder

## Visibility Patterns

Based on DivKit documentation:
- `visibility` property accepts values: `visible`, `invisible`, `gone`
- `gone` removes element from layout (doesn't take space), unlike `invisible`
- Visibility inheritance: child elements inherit parent container visibility
- Use expression: `@{condition ? 'visible' : 'gone'}` for dynamic visibility
- Use `text(...).evaluate(visibility = expression(...))` when type inference fails

## Typed Actions Guide

DivKit supports typed actions which are preferred over URL-based actions for better type safety and clarity.

### Key Typed Actions

- **`actionDownload()`**: For backend commands (replaces `div-action://download?url=...`)
  ```kotlin
  action(logId = "submit", typed = actionDownload().evaluate(
      url = expression("split/selected/@{persons}/money/@{encodeUri(money)}/reason/@{encodeUri(reason)}")
  ))
  ```
  
- **`actionArrayRemoveValue()`**: For removing elements from arrays
  ```kotlin
  action(logId = "remove", typed = actionArrayRemoveValue(variableName = "persons").evaluate(
      index = expression("@{index}")
  ))
  ```
  
- **`actionSetVariable()`**: For setting variable values (not yet used in project)

### Migration from URL Actions

| URL Action | Typed Action Equivalent |
|------------|-------------------------|
| `div-action://download?url=command/...` | `actionDownload()` with `url = expression("command/...")` |
| `div-action://array_remove_value?...` | `actionArrayRemoveValue()` |
| `div-action://set_state?...` | `actionSetState()` (not yet used) |

### Benefits
- Type safety and compile-time validation
- No manual URL encoding (`@{encodeUri(...)}` still needed for values)
- Clearer intent in code

## Array Operations Guide

### Array Structure
- Store person data as maps: `mapOf("name" to person.name)`
- Include reset button as last element: `+ listOf(mapOf("name" to "↻"))`
- Access fields: `@{item.getString('name')}`

### Array Functions
- `len(array)`: Returns array length
- `array.slice(start, end)`: Returns subset of array (exclusive of end)
  - Example: `@{persons.slice(0, len(persons)-1)}` excludes last element (reset button)
  - **Note**: Currently not used; UI sends entire `persons` array including reset button

### Array Actions
- Use typed action: `actionArrayRemoveValue(variableName = "persons")` with `index = expression("@{index}")`
- `@{array_variable}` in expressions serializes array as JSON string (e.g., `[{"name":"alice"},{"name":"bob"}]`)

### item_builder with Selector Patterns
```kotlin
container(
    itemBuilder = collectionItemBuilder(
        dataElementName = "item",
        prototypes = listOf(
            collectionItemBuilderPrototype(
                div = text(
                    text = expression("@{item.getString('name')}"),
                    action = action(logId = "remove_person", typed = actionArrayRemoveValue(variableName = "persons").evaluate(
                        index = expression("@{index}")
                    ))
                )
            ).evaluate(
                selector = expression("@{index != len(persons) - 1}")
            ),
            collectionItemBuilderPrototype(
                div = text(
                    text = expression("@{item.getString('name')}"),
                    action = action(logId = "reset", typed = actionDownload().evaluate(
                        url = expression("reset_persons")
                    ))
                )
            ).evaluate(
                selector = expression("@{index == len(persons) - 1}")
            )
        )
    ).evaluate(
        data = expression("@{persons}")
    )
)

// Submit button action - sends entire persons array including reset button
text(
    text = "Submit",
    action = action(logId = "submit_split", typed = actionDownload().evaluate(
        url = expression("split/selected/@{persons}/money/@{encodeUri(money)}/reason/@{encodeUri(reason)}")
    ))
)
```

### Key Patterns
- **Selector**: Use `selector = expression("@{index == len(persons) - 1}")` for last element (reset button)
- **Multiple prototypes**: Different behavior for regular items vs reset button
- **Typed actions**: Prefer `actionArrayRemoveValue` and `actionDownload` over URL actions

## Template Patterns

DivKit provides a template system for creating reusable UI components. Templates allow defining parameterized UI elements that can be instantiated with different values.

### Core Concepts

- **References**: Typed placeholders for template parameters created with `reference<T>("name")`
- **Template Definition**: Created with `template("template-name") { ... }` containing a UI element with deferred properties
- **Deferred Properties**: Use `.defer(property = reference)` to make element properties customizable
- **Rendering**: Call `render(template, bindings...)` to instantiate template with specific values

### Essential Imports

```kotlin
import divkit.dsl.*
import divkit.dsl.core.bind
import divkit.dsl.core.reference
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
```

### Example: Button Template

```kotlin
// ButtonTemplate.kt
private val buttonTextReference = reference<String>("button-text")
private val buttonActionReference = reference<Action>("button-action")

private val buttonTemplate = template("button-template") {
    text(
        alignmentHorizontal = center,
        text = "Submit",  // Default value (overridden by deferred reference)
        fontSize = 32,
        border = border(cornerRadius = 16),
        background = listOf(solidBackground(color = color("#FFBCDEF0"))),
        height = fixedSize(72),
        width = wrapContentSize(),
        paddings = edgeInsets(top = 16, bottom = 16, left = 16, right = 16),
        action = action(logId = "submit_split", typed = actionDownload().evaluate(
            url = expression("split/selected/@{persons}/money/@{encodeUri(money)}/reason/@{encodeUri(reason)}")
        ))
    ).defer(
        text = buttonTextReference,
        action = buttonActionReference,
    )
}

fun DivScope.buttonTemplate(text: String, url: String) = render(
    buttonTemplate,
    buttonTextReference bind text,
    buttonActionReference bind action(
        logId = "submit_split", typed = actionDownload().evaluate(
            url = expression(url)
        )
    )
)
```

### Example: Text Field with Hint Template

```kotlin
// TextFieldWithHintTemplate.kt
private val textVariableRef = reference<String>("text-variable")
private val hintRef = reference<String>("hint-ref")

private val textFieldWithHintTemplate = template("text-field-with-hint") {
    input(
        fontSize = 32,
    ) + inputRefs(
        textVariable = textVariableRef,
        hintText = hintRef,
    )
}

fun DivScope.textFieldWithHint(textVariable: String, hint: String) = render(
    textFieldWithHintTemplate,
    textVariableRef bind textVariable,
    hintRef bind hint,
)
```

### Usage in Pages

Import template functions and use them like regular UI elements:

```kotlin
// MainPage.kt
import tk.vhhg.choredebt.div.template.buttonTemplate

buttonTemplate(
    text = "Submit",
    url = "split/selected/@{persons}/money/@{encodeUri(money)}/reason/@{encodeUri(reason)}"
)

// RegisterPage.kt  
import tk.vhhg.choredebt.div.template.textFieldWithHint

textFieldWithHint(textVariable = "username", hint = "Username")
```

### Key Points

1. **Reference Types**: Must match the expected property type (`String` for text, `Action` for actions)
2. **Defer Syntax**: Use `.defer(property = reference)` on element builder calls
3. **Input Refs**: For `input` elements, use `+ inputRefs(...)` to defer `textVariable` and `hintText`
4. **Binding Values**: Use `reference bind value` in `render()` call
5. **Default Values**: Elements in template can have default values; deferred references override them
6. **Template Names**: Should be unique within the application

### Benefits

- **Reusability**: Common UI patterns defined once
- **Consistency**: Ensures uniform styling across pages
- **Maintainability**: Changes to template affect all usages
- **Type Safety**: Compile-time validation of parameter types

## Template Implementation Learnings

Based on recent template refactoring work, here are key insights for creating effective DivKit templates:

### Enum Types for Template References

When creating references for enum values, use the proper enum types from DivKit DSL:

```kotlin
// Correct enum types for common properties
private val orientationRef = reference<Container.Orientation>("orientation")
private val keyboardTypeRef = reference<Input.KeyboardType>("keyboard-type")
private val alignmentRef = reference<AlignmentHorizontal>("alignment")
private val fontWeightRef = reference<FontWeight>("font-weight")
private val layoutModeRef = reference<Container.LayoutMode>("layout-mode")

// Usage in template with defer()
text(
    alignmentHorizontal = center,
    fontWeight = bold
).defer(
    alignmentHorizontal = alignmentRef,
    fontWeight = fontWeightRef
)
```

**Important**: Enum values like `center`, `bold`, `horizontal`, `vertical`, `number` are available as properties on `DivScope` after importing `divkit.dsl.*`. Do NOT import individual enum classes.

### Extension Functions vs Full Templates

**Use extension functions** for simple composition without deferred properties:

```kotlin
// Simple extension function (no template)
fun DivScope.sectionHeader(text: String, fontSize: Int = 36) = this.text(
    text = text,
    fontSize = fontSize,
    fontWeight = bold,
    alignmentHorizontal = center,
    width = matchParentSize(),
    paddings = edgeInsets(top = 32, bottom = 16)
)

// Usage
sectionHeader(text = "Group Members")
```

**Use full templates** when you need:
- Multiple customizable properties
- Deferred references for dynamic values
- Reusable UI with parameterized styling

### Template Composition with *Props and *Refs

Templates can be further customized at call site using `*Props` and `*Refs` composition:

```kotlin
// Template defines core styling
private val personChipTemplate = template("person-chip") {
    text(
        border = border(cornerRadius = 16),
        background = listOf(solidBackground(color = color("#0E000000"))),
        height = fixedSize(64),
        paddings = edgeInsets(all = 10)
    ).defer(
        text = textRef,
        fontSize = fontSizeRef
    )
}

// Can add additional styling at usage
personChip(text = "Alice", fontSize = 28) + textProps(
    background = listOf(solidBackground(color = color("#40000000")))
)
```

### Created Templates Reference

The following templates have been implemented in `adapters/inbound-rest/src/main/kotlin/tk/vhhg/choredebt/div/template/`:

1. **NavButtonTemplate.kt**: Navigation buttons with customizable text, background color, and actions
2. **PersonChipTemplate.kt**: Person display chips with consistent border, background, and padding
3. **TextFieldWithHintTemplate.kt**: Text input fields with hint text and consistent styling
4. **NumberFieldTemplate.kt**: Number input fields with `keyboardType = number`
5. **ButtonTemplate.kt**: General-purpose buttons (pre-existing)
6. **SwitchExtensions.kt**: Extension function for labeled switches (not a template)
7. **TextExtensions.kt**: Extension functions for section headers (not a template)

### Best Practices

1. **Template Naming**: Use descriptive names like `person-chip-template` (hyphenated in template ID)
2. **Reference Types**: Always specify correct type parameter in `reference<T>()`
3. **Default Values**: Set reasonable defaults in template definition
4. **Directory Structure**: Keep templates in `div/template/` package
5. **Imports**: Use `import divkit.dsl.*` and `import divkit.dsl.core.*` for references
6. **Deprecation Notes**: `DivScope.color()` and `DivScope.url()` are deprecated - use standalone `color()` and `url()` functions

### When NOT to Use Templates

For one-off patterns or simple composition, prefer extension functions. The `wrapRow` pattern was removed because it was only used in one place (`ProfilePage.kt`) and inlining made the code clearer.

## Toast Notification Pattern (Not Currently Used)

Based on Android quickstart guide:
- URL scheme: `notification://show-toast?text=Message%20Text`
- Requires Android client `DivActionHandler` implementation
- Use in ternary expressions for user feedback:
```kotlin
url = expression("@{len(persons) > 0 ? 'div-action://download?url=...' : 'notification://show-toast?text=Select%20at%20least%20one%20person'}")
```

**Current Implementation**: Toast notifications removed per user request. UI sends entire `persons` array including reset button; backend should handle filtering.

## Array-Based Transaction Display Pattern (Current)

### Overview

Transaction history is stored in a client-side `transactions` array variable and rendered dynamically using `item_builder`. When a new transaction is created (via `split`), the backend returns a patch with `onAppliedActions` that inserts a dictionary into the `transactions` array using `actionArrayInsertValue`.

### Frontend: Item-Builder with Placeholder

The `transactions` array starts with a single placeholder element at index 0. The item-builder uses selectors to:
- Render an invisible placeholder for index 0 (`height = fixedSize(0)`)
- Render transaction cards for indices > 0

```kotlin
// Variable definition
arrayVariable(
    name = "transactions",
    value = listOf(mapOf("type" to "placeholder"))
),

// Item-builder in gallery
container(
    orientation = vertical,
    itemBuilder = collectionItemBuilder(
        dataElementName = "item",
        prototypes = listOf(
            collectionItemBuilderPrototype(
                div = container(height = fixedSize(0))
            ).evaluate(
                selector = expression("@{index == 0}")
            ),
            collectionItemBuilderPrototype(
                div = container(
                    orientation = vertical,
                    ...
                    items = listOf(
                        text(fontSize = 28, fontWeight = bold)
                            .evaluate(text = expression("@{item.getString('reason')}")),
                        text(fontSize = 24)
                            .evaluate(text = expression("@{item.getString('total')}")),
                    )
                )
            ).evaluate(
                selector = expression("@{index > 0}")
            )
        )
    ).evaluate(
        data = expression("@{transactions}")
    )
)
```

**Important**: When using `text = expression(...)` inside item-builders, use `.evaluate(text = expression(...))` pattern rather than passing expression directly to `text()` constructor.

### Backend: Patch with onAppliedActions

The `split` command handler returns an empty patch with an `onAppliedActions` list that uses `actionArrayInsertValue`:

```kotlin
return divanPatch {
    patch(
        changes = listOf(),
        onAppliedActions = listOf(
            action(
                logId = "add_txn",
                typed = actionArrayInsertValue(
                    value = dictValue(
                        value = mapOf(
                            "reason" to "Transaction for $reason",
                            "total" to "Total: $money",
                            "eachAmount" to "Each pays: ${transaction.eachAmount}",
                            "participants" to "Participants: $participants"
                        )
                    ),
                    variableName = "transactions"
                ).evaluate(
                    index = expression("@{len(transactions)}")
                )
            )
        )
    )
}
```

### Key Points

- **`actionArrayInsertValue(value, variableName)`**: Inserts a value into an array variable
- **`dictValue(value = mapOf(...))`**: Creates a dictionary value to insert into the array
- **Index**: Use `@{len(arrayName)}` to append at the end
- **Selector**: `@{index == 0}` for placeholder, `@{index > 0}` for transaction items
- **No UI changes in patch**: The patch has empty `changes`; the array insertion happens client-side via `onAppliedActions`
- **Access dict fields**: Use `@{item.getString('fieldName')}` in item-builder expressions

## Debts Screen

### External `DivVariableController` for state that survives full re-render

Card-local `booleanVariable(...)` resets whenever the card is re-parsed (e.g. after a split returns a
fresh page). To keep state across re-renders (e.g. a show/hide toggle), store the variable in an
external controller attached to the DivView:

```kotlin
// Android (Compose):
val variableController = remember { DivVariableController().apply {
    declare(Variable.BooleanVariable("showHidden", false))
} }
DivView(div) {
    divVariableController(variableController)
}
```

The card may just reference the variable by name (`@{showHidden}`) without having to decare it in-card.

### `div-switch` as a checkbox

There is no separate checkbox element; use `switch(isOnVariable = "...")`. Checked ⟺ `is_on_variable
== true`. For a list of checkboxes where the group size is known server-side, declare one boolean
variable per member (`sel_<id>`) and render one `switch` per member.

## History page (`GET /div/history`)

Cursor-paginated history lives on **`DebtsDivController`** (not a separate controller):

- `GET /div/history?limit=20&cursor=<id>` → `HistoryPageDTO { items: List<String>, nextCursor: Long? }`
- Each `items` entry is a full DivKit card JSON string (`divan { data(logId = "historyRow", div = HistoryRow(op)) }`)
- Row DSL: `div/page/HistoryRow.kt` — one card per `DebtOperation` (no merging by `transactionId`)
- Presentation: `amount > 0` ⇒ person2 owes person1; else person1 owes person2. Cancelled rows get a
  "Cancelled" badge + strikethrough (`strike = single`) + muted text color
- Cursor is the raw row `id` (`Long`); `@RequestParam cursor: Long?`, `limit: Long?` (default 20,
  clamped to 1..100); Spring returns 400 on non-numeric query values

## Update This File

**CRITICAL**: When you implement new DivKit features:

1. Study existing similar implementations
2. **Add your learnings to this file** with clear examples
3. Test with compilation and manual verification
4. Update guidance based on lessons learned

This file should grow more comprehensive with each agent's contributions, making future DivKit development faster and more reliable.