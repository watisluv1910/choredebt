# DivKit Kotlin DSL — Guide for AI Agents

This file teaches the **DivKit Kotlin DSL language only**: how to compose and customize UI with `divan-dsl`.

It is **not** about project architecture, HTTP endpoints, auth, services, or Android client wiring. Those live in `AGENTS.md`.

**Do not** unzip `divan-dsl` jars or read generated sources to invent API. Prefer this guide, existing `*.kt` UI under `div/`, and compilation feedback. Official concepts (variables, expressions, templates, actions): https://divkit.tech/docs/en/

Dependency used in this project: `com.yandex.divkit.kotlin-json-builder:divan-dsl:32.45.0`.

---

## Imports

Almost everything is available via the star import:

```kotlin
import divkit.dsl.*
```

**Exceptions — import these explicitly when needed:**

```kotlin
import divkit.dsl.core.expression   // expression("...") for @{...} values
import divkit.dsl.core.bind         // reference bind value (templates)
import divkit.dsl.core.reference    // reference<T>("name") (templates)
import divkit.dsl.scope.DivScope    // receiver type for page/extension builders
```

Enum-like constants (`vertical`, `horizontal`, `center`, `bold`, `wrap`, `number`, `visible`, `gone`, `single`, …) are properties on `DivScope`. After `import divkit.dsl.*` they resolve inside `DivScope` / `divan { }` / `template { }` blocks. **Do not** import individual enum classes.

---

## Style: prefer Kotlin inference

Write markup like a declarative tree. Let types be inferred.

```kotlin
// Preferred
fun DivScope.Greeting(): Div = column(
    items = listOf(
        text(text = "Hello", fontSize = 32, fontWeight = bold),
        text(text = "World", fontSize = 24),
    )
)

// Avoid — noisy explicit DivKit types
fun DivScope.Greeting(): Div {
    val title: Text = text(text = "Hello", fontSize = 32, fontWeight = bold)
    val items: List<Div> = listOf(title)
    val bg: List<Background> = listOf(solidBackground(color = color("#FFBCDEF0")))
    return column(items = items, background = bg)
}
```

Rules of thumb:

- Annotate **public page builders** with `: Div` (or leave inferred). That is enough.
- Do **not** annotate locals as `Text`, `Container`, `Action`, `Size`, `Border`, `List<Background>`, etc.
- Prefer `listOf(solidBackground(...))` over naming intermediate typed values.
- Named arguments only when they clarify intent; omit unused optional params.
- Use `row { }` / `column { }` / short factories instead of repeating long type names.

`reference<T>("...")` **does** need an explicit type argument — there is nothing to infer from. That is the main legitimate place for DivKit type names in markup.

---

## Card entry points

A card is a `divan { }` whose body returns `data(...)`.

```kotlin
val card = divan {
    data(
        logId = "scaffold",
        div = column(
            items = listOf(text(text = "Hello", fontSize = 18))
        )
    )
}
```

- Prefer the `data(logId = ..., div = ...)` overload (single root state).
- Serialized shape is `{ "card": ..., "templates": ... }` — templates declared with `template(...)` are collected automatically inside the same `divan` scope.

Patches (partial updates) use a sibling API:

```kotlin
divanPatch {
    patch(
        changes = listOf(
            patchChange(id = "someId", items = listOf(/* replacement children */))
        ),
        onAppliedActions = listOf(
            action(logId = "after", typed = /* ... */)
        )
    )
}
```

---

## Layout building blocks

All of these are `DivScope` factories from `divkit.dsl.*`.

| Builder | Role |
|---------|------|
| `container(...)` | Generic layout; set `orientation`, `layoutMode`, `items` |
| `row(...)` | `container(orientation = horizontal)` |
| `column(...)` | `container(orientation = vertical)` |
| `text(...)` | Label / tappable text |
| `input(...)` | Text field; bind with `textVariable` |
| `switch(...)` | Toggle / checkbox; bind with `isOnVariable` |
| `gallery(...)` | Scrollable list |
| `pager(...)` | Paged horizontal/vertical scroller |
| `state(...)` / `stateItem(...)` | Mutually exclusive subtrees by `stateId` |
| `image(...)`, `separator(...)`, … | Other primitives as needed |

### Sizing, spacing, chrome

```kotlin
width = matchParentSize()          // or wrapContentSize(), fixedSize(72)
height = fixedSize(80)
paddings = edgeInsets(all = 16)    // or top/bottom/left/right
margins = edgeInsets(top = 8)
itemSpacing = 8
lineSpacing = 8                    // with layoutMode = wrap
border = border(cornerRadius = 16)
background = listOf(solidBackground(color = color("#FFBCDEF0")))
alignmentHorizontal = center
alignmentVertical = center
contentAlignmentHorizontal = center
```

`color("#AARRGGBB")` and `url("...")` exist as `DivScope` helpers (deprecated warnings are noise; existing code uses them).

### Row / column / wrap

```kotlin
row(
    itemSpacing = 8,
    items = listOf(text(text = "L"), text(text = "R")),
)

column(
    itemSpacing = 16,
    items = listOf(text(text = "Top"), text(text = "Bottom")),
)

row(
    layoutMode = wrap,
    itemSpacing = 8,
    lineSpacing = 8,
    items = chips,
)
```

### Text and input

```kotlin
text(
    text = "Submit",
    fontSize = 32,
    fontWeight = bold,
    textColor = color("#FF000000"),
    strike = single,                 // e.g. cancelled rows
    action = action(logId = "tap", /* ... */),
)

input(
    textVariable = "username",
    hintText = "Username",
    fontSize = 32,
    keyboardType = number,           // optional; default text
)
```

### Switch (checkbox)

There is no separate checkbox. Use `switch(isOnVariable = "flag")` with a `booleanVariable`. Checked ⇔ variable is `true`.

```kotlin
row(
    items = listOf(
        text(text = "Alice", fontSize = 28),
        switch(isOnVariable = "sel_1", width = wrapContentSize()),
    ),
)
```

### State (in-card navigation)

```kotlin
state(
    id = "rootNavHost",
    height = matchParentSize(),
    states = listOf(
        stateItem(stateId = "main", div = MainContent()),
        stateItem(stateId = "profile", div = ProfileContent()),
    ),
)

action(
    logId = "nav_profile",
    url = url("div-action://set_state?state_id=0/rootNavHost/profile&temporary=false"),
)
```

Path form: `div_data_state_id/div_id/state_id` (often `0/rootNavHost/profile`).

---

## Variables

Declare on a container (or gallery/pager/etc.) via `variables = listOf(...)`:

```kotlin
stringVariable(name = "username", value = "")
booleanVariable(name = "lr_switch", value = false)   // JSON value is 0/1
integerVariable(name = "count", value = 0)
arrayVariable(name = "persons", value = listOf(mapOf("name" to "Alice")))
```

Binding:

- `input` → `textVariable = "username"`
- `switch` → `isOnVariable = "lr_switch"`

Reference in expressions as `@{username}`, `@{lr_switch}`, `@{persons}`.

Variables must be defined before use (on this element or an ancestor). Names must match exactly.

---

## Expressions and `.evaluate`

Runtime expressions are strings of the form `@{...}`.

```kotlin
// Static property
text(text = "Hello")

// Dynamic property — use .evaluate + expression(...)
text(fontSize = 28).evaluate(
    text = expression("@{showHidden ? 'Hide' : 'Show'}")
)

container(...).evaluate(
    visibility = expression("@{showHidden ? 'visible' : 'gone'}")
)
```

Rules:

- Import `expression` from `divkit.dsl.core.expression`.
- **Single quotes** for string literals inside expressions: `@{cond ? 'a' : 'b'}`.
- URL-encode path segments: `@{encodeUri(money)}`.
- Boolean negation: `@{!showHidden}`.
- Ternary and nested calls work: `@{encodeUri(lr_switch ? 'r' : 'l')}`.
- Text typed by people may contain `@{` too, and DivKit would evaluate it. Pass a finished text through `asDivText()`.
- Do **not** put `@{...}` inside a plain `url("...")` argument when the URL must be evaluated — use `.evaluate(url = expression("..."))` or a typed action’s `.evaluate`.

### Visibility

- `visible` / `invisible` / `gone` (scope constants).
- `gone` removes layout space; `invisible` keeps it.
- Dynamic: `.evaluate(visibility = expression("@{cond ? 'visible' : 'gone'}"))`.

---

## Actions

### Construction

```kotlin
action(logId = "submit", url = url("choredebt://nav?tab=debts"))

action(logId = "submit", typed = actionDownload().evaluate(
    url = expression("split/amount/@{encodeUri(money)}/reason/@{encodeUri(reason)}")
))
```

### Typed actions (prefer when available)

| Intent | DSL |
|--------|-----|
| Download / backend command | `actionDownload().evaluate(url = expression("cmd/..."))` |
| Remove array element | `actionArrayRemoveValue(variableName = "persons").evaluate(index = expression("@{index}"))` |
| Insert array element | `actionArrayInsertValue(value = dictValue(value = mapOf(...)), variableName = "transactions").evaluate(index = expression("@{len(transactions)}"))` |
| Set variable (literal) | `actionSetVariable(value = booleanValue(value = true), variableName = "flag")` |

**`actionSetVariable` cannot take an expression `value`.** For expression-driven updates use the URL form:

```kotlin
action(logId = "toggle").evaluate(
    url = expression("div-action://set_variable?name=showHidden&value=@{!showHidden}")
)
```

`TypedValue` helpers for literal inserts/sets: `dictValue`, `booleanValue`, `integerValue`, `stringValue`, etc.

### Common URL schemes (DivKit / app)

- `div-action://download?url=...` — same idea as `actionDownload`
- `div-action://set_state?state_id=...&temporary=false`
- `div-action://set_variable?name=...&value=...`
- App-specific schemes are outside this DSL guide (see `AGENTS.md`)

---

## Dynamic lists: `itemBuilder`

Build children from an array variable with prototypes and selectors:

```kotlin
container(
    layoutMode = wrap,
    itemBuilder = collectionItemBuilder(
        dataElementName = "item",
        prototypes = listOf(
            collectionItemBuilderPrototype(
                div = text(fontSize = 32).evaluate(
                    text = expression("@{item.getString('name')}")
                )
            ).evaluate(
                selector = expression("@{index != len(persons) - 1}")
            ),
            collectionItemBuilderPrototype(
                div = text(text = "↻", fontSize = 32)
            ).evaluate(
                selector = expression("@{index == len(persons) - 1}")
            ),
        ),
    ).evaluate(
        data = expression("@{persons}")
    ),
)
```

Notes:

- Inside builders, set dynamic `text` / `visibility` via `.evaluate(...)`, not by passing `expression(...)` into the static `text =` parameter of `text(...)`.
- Dict fields: `@{item.getString('field')}`.
- Length / slice: `len(persons)`, `persons.slice(0, len(persons)-1)`.
- `@{persons}` in a download URL serializes the array as JSON.

---

## Templates

Templates define reusable structure with placeholders.

### Pieces

1. `reference<T>("name")` — typed placeholder (`String`, `Action`, `Int`, `List<Background>`, …).
2. `template("unique-id") { ... }` — body builds a Div; mark params with `.defer(...)` or `+ inputRefs(...)` / `+ textRefs(...)`.
3. `render(template, ref bind value, ...)` — instantiate.
4. Optional `+ textProps(...)` / `+ inputProps(...)` to override more properties at the call site.

```kotlin
private val buttonTextReference = reference<String>("button-text")
private val buttonActionReference = reference<Action>("button-action")

private val buttonTemplate = template("button-template") {
    text(
        alignmentHorizontal = center,
        fontSize = 32,
        border = border(cornerRadius = 16),
        background = listOf(solidBackground(color = color("#FFBCDEF0"))),
        height = fixedSize(72),
        paddings = edgeInsets(top = 16, bottom = 16, left = 16, right = 16),
    ).defer(
        text = buttonTextReference,
        action = buttonActionReference,
    )
}

fun DivScope.primaryButton(label: String, url: String) = render(
    buttonTemplate,
    buttonTextReference bind label,
    buttonActionReference bind action(
        logId = "tap",
        typed = actionDownload().evaluate(url = expression(url)),
    ),
)
```

### Inputs need `inputRefs`

`textVariable` / `hintText` are deferred with the `+ inputRefs(...)` composition, not only `.defer`:

```kotlin
private val textVariableRef = reference<String>("text-variable")
private val hintRef = reference<String>("hint-ref")

private val textFieldTemplate = template("text-field-with-hint") {
    input(fontSize = 32, width = wrapContentSize()) + inputRefs(
        textVariable = textVariableRef,
        hintText = hintRef,
    )
}

fun DivScope.textFieldWithHint(textVariable: String, hint: String) = render(
    textFieldTemplate,
    textVariableRef bind textVariable,
    hintRef bind hint,
)
```

### When not to use templates

If there are no deferred parameters, a plain `DivScope` extension is simpler and clearer:

```kotlin
fun DivScope.sectionHeader(text: String, fontSize: Int = 36) = text(
    text = text,
    fontSize = fontSize,
    fontWeight = bold,
    alignmentHorizontal = center,
    width = matchParentSize(),
    paddings = edgeInsets(top = 32, bottom = 16),
)
```

Template ids must be unique in the card. Do not name a template after a built-in type (`container`, `text`, …).

---

## Minimal end-to-end example

```kotlin
import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope

fun DivScope.RegisterForm(): Div = container(
    id = "regpage",
    orientation = vertical,
    variables = listOf(
        stringVariable(name = "username", value = ""),
        stringVariable(name = "password", value = ""),
        booleanVariable(name = "lr_switch", value = false),
    ),
    items = listOf(
        input(textVariable = "username", hintText = "Username", fontSize = 32),
        input(textVariable = "password", hintText = "Password", fontSize = 32),
        row(
            itemSpacing = 16,
            items = listOf(
                text(text = "Login", fontSize = 32),
                switch(isOnVariable = "lr_switch", width = fixedSize(80), height = fixedSize(48)),
                text(text = "Register", fontSize = 32),
            ),
        ),
        text(
            text = "Submit",
            fontSize = 32,
            action = action(
                logId = "lr",
                typed = actionDownload().evaluate(
                    url = expression(
                        "lr/lr/@{encodeUri(lr_switch ? 'r' : 'l')}" +
                            "/username/@{encodeUri(username)}" +
                            "/password/@{encodeUri(password)}"
                    )
                ),
            ),
        ),
    ),
)
```

---

## Pitfalls (DSL)

| Symptom | Cause / fix |
|---------|-------------|
| Unresolved `expression` / `bind` / `reference` / `DivScope` | Add the explicit imports listed above |
| Unresolved `vertical` / `bold` / … | Must be inside `DivScope` (or `divan`/`template`); use star import |
| Expression ignored | Use `.evaluate(...)` / typed-action `.evaluate`, not raw `url("...@{...}")` |
| Wrong quotes in expressions | Use single quotes inside `@{...}` |
| Input not editable | Missing `stringVariable` or name ≠ `textVariable` |
| Switch does nothing | Need `booleanVariable` + matching `isOnVariable` |
| Template param not applied | Forgot `.defer` / `inputRefs`, or `bind` missing in `render` |
| item_builder text blank | Use `.evaluate(text = expression(...))` on the child |

---

## Updating this file

Add material here **only** when it is about the DSL: a new builder, expression pattern, template trick, or typing/style rule.

Project wiring (controllers, auth URLs, which screen uses which service) belongs in `AGENTS.md`, not here.
