# Compose and Compose Multiplatform conventions

Rules follow `FORMAT.md`. Window is `any` for every rule here.

In rule bodies, bare names (API, COMP, STATE, EFFECTS, PREV, KMP, EXPECT, RESSETUP, RESUSE, KOTLIN) refer to the page named in that rule's Source line or the same-topic page: API and COMP are the androidx Compose guidelines, STATE and EFFECTS and PREV are developer.android.com Compose pages, KMP and EXPECT and RES* and KOTLIN are kotlinlang.org pages.

## Naming

### NAME-01: Name a `@Composable` function that returns `Unit` in PascalCase.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (conventions.py)
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "MUST name any function that returns `Unit` and bears the `@Composable` annotation using `PascalCase`"

### NAME-02: Name a `Unit` composable after a noun, not a verb or verb phrase.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "the name MUST be that of a noun, not a verb or verb phrase"

Write `ProfileCard`, not `DrawProfileCard`.

### NAME-03: Name a `@Composable` function that returns a value in camelCase, like any Kotlin function.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (conventions.py)
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "MUST follow the standard Kotlin Coding Conventions for the naming of functions"

Also stated at EFFECTS: "Composables with a return type should be named the way you'd name a normal Kotlin function, starting with a lowercase letter."

### NAME-04: Prefix a `@Composable` factory function that internally calls `remember` with `remember`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (conventions.py)
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "MUST prefix any `@Composable` factory function that internally `remember {}`s"

Example from STATE: `rememberMyAppState(windowSizeClass)` returns a `@Stable` state holder.

### NAME-05: Suffix a top-level file in a platform source set with the source set name.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/coding-conventions.html, "files with top-level declarations in platform-specific source sets should have a suffix associated with the name of the source set"

`Platform.android.kt` in `androidMain`, `Platform.jvm.kt` in `jvmMain`, `Platform.ios.kt` in `iosMain`.

### NAME-06: Give a file in `commonMain` no source set suffix.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/coding-conventions.html, "As for the common source set, files with top-level declarations should not have a suffix."

### NAME-07: Do not name a `CompositionLocal` key with "CompositionLocal" or "Local" as a noun suffix.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "MUST NOT name `CompositionLocal` keys using \"CompositionLocal\" or \"Local\" as a noun suffix."

A `Local` prefix is allowed (`LocalContentColor`): "MAY use "Local" as a prefix for a CompositionLocal key name if no other, more descriptive name is suitable."

## Composable API shape

### API-01: Do not make one composable both emit UI and return a value.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "MUST NOT expose any single `@Composable` function that both emits tree nodes and returns a value."

### API-02: Give every composable that emits UI a `modifier` parameter.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (conventions.py)
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-component-api-guidelines.md, "Every component that emits UI should have a modifier parameter."

Applies to public and reusable composables. A private one-off root may omit it.

### API-03: Name the `Modifier` parameter `modifier` and make it the first optional parameter.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (conventions.py)
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "MUST be named "`modifier`" and MUST appear as the first optional parameter"

### API-04: Default the `modifier` parameter to `Modifier`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (conventions.py)
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "the default value of the `modifier` parameter MUST be `Modifier`"

Write `modifier: Modifier = Modifier`, exactly: other modifiers go in the chain inside, not in the default. Applies to `public` and `internal` composables; a `private` one may take a required `modifier`, which makes each call site place it (the guideline addresses component APIs).

### API-05: Accept only one `Modifier` parameter per composable.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (conventions.py)
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "Element functions MUST NOT accept multiple `Modifier` parameters."

### API-06: Apply the received `modifier` to the root node the composable emits, exactly once.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "Element functions MUST provide their modifier parameter to the Compose UI node they emit"

### API-07: Chain extra modifiers after the received `modifier`, never before it.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (conventions.py)
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "Element functions MUST NOT concatenate additional modifiers to the beginning of the received modifier parameter"

Write `modifier.padding(8.dp)`, not `Modifier.padding(8.dp).then(modifier)`.

### API-08: Order parameters: required, then `modifier`, then optional, then one trailing `@Composable` lambda.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-component-api-guidelines.md, "The order of parameters in a component must be as follows:"

The list that follows in COMP is required parameters, a single `modifier`, optional parameters, an optional trailing `@Composable` lambda.

### API-09: Name the single slot lambda `content` and put it last.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "SHOULD use the name "`content`" for a `@Composable` function parameter if they accept only one"

COMP: "trailing `@Composable` lambda representing the main content of the component, usually named `content`." Also API: "SHOULD place their primary or most common `@Composable` function parameter in the last parameter position".

### API-10: Do not pass a `ViewModel` down to child composables.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/tooling/previews, "You shouldn't pass the `ViewModel` instances down to other composable functions."

Only the screen-level composable obtains the `ViewModel`; it passes plain values and lambdas down.

## State and side effects

### STATE-01: Hoist state as a `value` plus an `onValueChange` pair.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/state, "The general pattern for state hoisting in Jetpack Compose is to replace the state variable with two parameters"

The two parameters are `value: T` and `onValueChange: (T) -> Unit`. STATE also allows more specific events: "you are not limited to `onValueChange`."

### STATE-02: Prefer stateless composables that take state as parameters.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-component-api-guidelines.md, "Prefer stateless components where state is passed as a parameter"

### STATE-03: Offer a stateful wrapper next to the stateless version for reusable components.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/state, "you often want to expose both a stateful and a stateless version of the same composable"

The stateful version holds `remember`ed state and calls the stateless one.

### STATE-04: Never use `null` as a sentinel meaning "remember my own state internally".

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "MUST NOT use `null` as a sentinel indicating that the composable function should internally `remember {}` its own state."

Provide a default hoisted state object instead: "SHOULD provide default state implementations remembered as default arguments."

### STATE-05: Wrap state created in a composable in `remember { mutableStateOf(...) }`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (conventions.py)
- Source: https://developer.android.com/develop/ui/compose/state, "`remember` stores objects in the Composition, and forgets the object when the composable that called `remember` is removed from the Composition."

A bare `mutableStateOf` in a composable body resets on every recomposition.

### STATE-06: Use `rememberSaveable` for state that must survive configuration change or process recreation.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/state, "While `remember` helps you retain state across recompositions, the state is not retained across configuration changes. For this, you must use `rememberSaveable`."

Use `rememberSaveable` for user input such as text fields.

### STATE-07: Collect a `Flow` on Android with `collectAsStateWithLifecycle()`.

- Scope: `android`; window: `any`
- Level: `should`
- Check: `script` (conventions.py)
- Source: https://developer.android.com/develop/ui/compose/state, "Use this API as the recommended way to collect flows on Android apps."

### STATE-08: Collect a `Flow` in shared (`commonMain`) code with `collectAsStateWithLifecycle()`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (conventions.py)
- Source: https://kotlinlang.org/docs/multiplatform/compose-lifecycle.html, "To use the multiplatform `Lifecycle` implementation, add the following dependency to your `commonMain` source set"

The dependency is `org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose`, which has the function for every Compose Multiplatform target. The Android page that calls it Android-only (https://developer.android.com/develop/ui/compose/state) describes the Jetpack artifact. Use `collectAsState()` only where no `LifecycleOwner` exists, such as a desktop tray outside any window.

### STATE-09: Keep composition free of side effects; run them in an effect API.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/side-effects, "**you should use the Effect APIs so that those side effects are executed in a predictable manner**"

Do not start work, mutate non-Compose objects or navigate directly in the composable body.

### STATE-10: Call suspend functions in a composable through `LaunchedEffect`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/side-effects, "To perform work over the life of a composable and have the ability to call suspend functions, use the `LaunchedEffect` composable."

### STATE-11: Launch coroutines from event handlers with a `rememberCoroutineScope()` scope.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/side-effects, "In order to launch a coroutine outside of a composable, but scoped so that it will be automatically canceled once it leaves the composition, use `rememberCoroutineScope`."

### STATE-12: Pass every value an effect reads as a key, or wrap it in `rememberUpdatedState`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/side-effects, "Variables used in an effect should be added as a parameter of the effect composable, or use `rememberUpdatedState`."

### STATE-13: Annotate a type `@Immutable` only if its properties never change.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "`@Immutable` indicates a type where the value of any properties will **never** change"

### STATE-14: Annotate a mutable type `@Stable` only if it notifies Compose of changes and uses `@Stable` or `@Immutable` property types.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md, "Such a type may only back its properties using other `@Stable` or `@Immutable` types."

API: "`@Stable` when applied to a type indicates a type that is **mutable**". Example: state holder classes such as `MyAppState`.

## Folders, source sets and resources

### STRUCT-01: Put code shared by all targets in `commonMain`, and target-only code in that target's source set.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/multiplatform-discover-project.html, "If the code is shared among all targets, it should be declared in `commonMain`."

KMP: "If the code is used for only one target, it should be defined in a platform-specific source set for that target (for example, `jvmMain` for the JVM)."

### STRUCT-02: Do not reference platform source set code from `commonMain`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (conventions.py)
- Source: https://kotlinlang.org/docs/multiplatform/multiplatform-discover-project.html, "`commonMain` can't use code from `jvmMain`."

No `android.*`, `java.*` or `platform.*` imports in `commonMain`.

### STRUCT-03: Declare `expect` in the common source set with no implementation.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/multiplatform-expect-actual.html, "These declarations can be used in the common code, but shouldn't include any implementation."

### STRUCT-04: Provide an `actual` in the same package as its `expect`, in every platform source set.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/multiplatform-expect-actual.html, "Every actual declaration shares the same package as the corresponding expected declaration"

EXPECT: "Every expected declaration in the common source set has a matching actual declaration in every platform-specific source set."

### STRUCT-05: Prefer an interface plus a small `expect` factory over an `expect class`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/multiplatform-expect-actual.html, "As a general rule, rely on standard language constructs wherever possible instead of using expected and actual declarations."

### STRUCT-06: Make each file's package match its directory path.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (conventions.py)
- Source: https://kotlinlang.org/docs/coding-conventions.html, "the recommended directory structure follows the package structure with the common root package omitted"

`org.example.kotlin.network.socket` lives in `network/socket` under the source root.

### STRUCT-07: Put resources in a `composeResources` directory inside the source set, usually `commonMain`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-setup.html, "Create a new directory `composeResources` in the source set directory you want to add the resources to"

Path: `commonMain/composeResources/`.

### STRUCT-08: Place images in `drawable`, fonts in `font`, strings in `values`, other files in `files`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-setup.html, "Images should be in the `drawable` directory."

RESSETUP: "Fonts should be in the `font` directory." and "Strings should be in the `values` directory." and "Other files should be in the `files` directory".

### STRUCT-09: Read user-facing strings through `stringResource(Res.string.…)`, not string literals.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-usage.html, "Store all string resources in XML files in `composeResources/values` directories. A static accessor is generated for each item in each file."

Usage: `Text(stringResource(Res.string.app_name))`. Do not pass a literal to `Text(...)` or `contentDescription`.

### STRUCT-10: Load images with `painterResource(Res.drawable.…)`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-usage.html, "To access drawable resources as `Painter` images, use the `painterResource()` function"

## Previews

### PREVIEW-01: Make a preview a `@Composable` function annotated with `@Preview` that calls the composable under test.

- Scope: `android`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/tooling/previews, "To enable a preview of this composable, create another composable, annotated with `@Composable` and `@Preview`."

### PREVIEW-02: Name a preview function after the composable it shows, with the suffix `Preview`.

- Scope: `android`; window: `any`
- Level: `should`
- Check: `script` (conventions.py)
- Source: https://developer.android.com/develop/ui/compose/tooling/previews, "fun SimpleComposablePreview() {"

PREV's own examples use `SimpleComposablePreview`, `UserProfilePreview`, `AuthorScreenPreview`.

### PREVIEW-03: Give a previewed composable state and events as inputs so it renders without a `ViewModel`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/tooling/previews, "make sure to define your screens in terms of the state it receives as input and the events that it outputs."

### PREVIEW-04: Do not rely on network or file access inside a previewed composable.

- Scope: `android`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/tooling/previews, "No network access"

PREV lists "No file access" as well. Use `LocalInspectionMode.current` to show sample data in a preview.

