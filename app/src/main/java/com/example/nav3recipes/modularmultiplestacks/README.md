# Modular Hilt + Multiple Back Stacks + Shared State + Scenes Recipe

This recipe combines these other recipes:

- **[Hilt - Modularized navigation code](../modular/hilt)**: features contribute their entries through a Hilt multibinding set.
- **[Multiple back stacks](../multiplestacks)**: a navigation bar with one back stack per tab.
- **[Dialog](../dialog)** and **[Bottom Sheet](../bottomsheet)**: entries shown as overlay scenes.

On top of that, one feature shares state between its entries with a plain state holder instead of a `ViewModel`.

Each feature is split into an `api` and an `impl` package, which stand in for the Gradle modules of a real multi-module app. Navigation state is handled the same way as in [Now in Android](https://github.com/android/nowinandroid) (`core/navigation`): back stacks are created in composition with `rememberNavBackStack`, and a plain `CustomNavigator` is created next to them.

## Package structure

```
modularmultiplestacks              CustomModularMultipleStacksActivity: NavDisplay, navigation bar
  core.navigation                  rememberCustomNavigationState, CustomNavigator, CustomEntryProviderInstaller,
                                   CustomTopLevelDestination, CustomSavedState,
                                   CustomBottomSheetSceneStrategy, rememberCustomViewModelStoreNavEntryDecorator
  feature.featureA.api             CustomTabA (tab A), CustomFeatureADetail
  feature.featureA.impl            CustomFeatureADialog, CustomFeatureABottomSheet (internal keys),
                                   CustomFeatureAState
  feature.featureB.api             CustomTabB (tab B), CustomFeatureBDetail
  feature.featureB.impl
  feature.featureC.api             CustomTabC (tab C)
  feature.featureC.impl            CustomFeatureCDetail (internal key)
```

- An `api` package only contains `@Serializable` navigation keys.
- An `impl` package uses `core.navigation`, its own `api`, and the `api` of any feature it navigates to. It never uses another `impl`.
- Each feature owns one tab: `featureA` owns tab A, `featureB` tab B, `featureC` tab C. The top level keys are named after the tab (`CustomTabA`), every other key after the feature (`CustomFeatureADetail`).
- `featureA.impl` uses `featureB.api` so its bottom sheet can push `CustomFeatureBDetail`.
- `featureB.impl` uses `featureC.api` so it can switch to tab C.
- Only the activity sees every feature, through the Hilt sets the `impl` packages contribute to.

## How it works

### One NavDisplay, one entryProvider, many back stacks

Each `impl` package contributes two things into a Hilt set. The `CustomNavigator` is passed to the installer as a parameter, because it is created in composition rather than by Hilt:

```kotlin
typealias CustomEntryProviderInstaller = EntryProviderScope<NavKey>.(navigator: CustomNavigator) -> Unit

@IntoSet @Provides
fun provideTopLevelDestination(): CustomTopLevelDestination = CustomTopLevelDestination(CustomTabA, "Tab A", Icons.Default.Email, order = 0)

@IntoSet @Provides
fun provideEntryProviderInstaller(): CustomEntryProviderInstaller = { navigator -> entry<CustomTabA> { ... } }
```

`CustomModularMultipleStacksActivity` builds the navigation bar from the `CustomTopLevelDestination` set, creates the navigation state and `CustomNavigator`, and installs every `CustomEntryProviderInstaller` into a single `entryProvider`:

```kotlin
val navigationState = rememberCustomNavigationState(startKey = CustomTabA, topLevelKeys = topLevelKeys)
val navigator = remember(navigationState) { CustomNavigator(navigationState) }
val entryProvider = remember(navigator) {
    entryProvider<NavKey> { entryProviderInstallers.forEach { install -> install(navigator) } }
}
NavDisplay(entries = navigationState.toEntries(entryProvider), onBack = { navigator.goBack() })
```

The `NavDisplay` also replaces the default fade with horizontal slides: `transitionSpec` slides the new screen in from the right, `popTransitionSpec` and `predictivePopTransitionSpec` slide the previous one back in from the left. Switching tabs changes the entries the same way a push or pop does, so it slides too.

`toEntries()` resolves every tab's back stack with that same `entryProvider`. This is why any feature can push any other feature's key onto the current tab:

- `CustomFeatureBDetail` from `featureB.api` is not a top level key, so navigating to it pushes it onto whichever tab is current.
- Tab B → **Open tab C** navigates to `CustomTabC`, a top level key, so it **switches** to tab C.
- Tapping the tab you are already on pops that tab back to its root.

### Surviving configuration changes and process death

Three pieces together bring everything back after the process is killed:

- **Back stacks:** `rememberCustomNavigationState()` creates one `rememberNavBackStack()` for the tab history and one per tab. These are saved with the activity's saved state, which requires every key, in `api` and `impl` packages alike, to be `@Serializable`. Nav3 records each key's class name, so no feature has to register its keys anywhere central. With minification on, the key classes need keep rules, because they are looked up by name.
- **Per-entry UI state:** `rememberSaveableStateHolderNavEntryDecorator()` restores `rememberSaveable` state inside each entry (the feature C detail's switch).
- **Shared feature state:** `CustomFeatureAState` is created by Hilt, not in composition, so nothing saves it by default. It implements `CustomSavedState`, and the activity's `CustomSavedStateEffect` saves it next to the back stacks and restores it before any entry is composed, so the visited list comes back.

The decorators alone are not enough: they restore state for entries that are on the back stack, so the back stack itself has to be saved as well.

### Dialog and bottom sheet scenes

The activity gives its `NavDisplay` two overlay scene strategies. A feature turns one of its entries into a dialog or a bottom sheet through the entry's metadata, without knowing how the `NavDisplay` is set up:

```kotlin
// Activity
val sceneStrategies = remember {
    listOf(DialogSceneStrategy<NavKey>(), CustomBottomSheetSceneStrategy<NavKey>())
}
NavDisplay(entries = ..., sceneStrategies = sceneStrategies, onBack = { navigator.goBack() })

// featureA.impl
entry<CustomFeatureADialog>(metadata = DialogSceneStrategy.dialog()) { ... }
entry<CustomFeatureABottomSheet>(metadata = CustomBottomSheetSceneStrategy.bottomSheet()) { key -> ... }
```

- `DialogSceneStrategy` comes from Navigation 3. `CustomBottomSheetSceneStrategy` is the [Bottom Sheet](../bottomsheet) recipe's strategy, placed in `core.navigation` so every feature can use it.
- Both overlays read and change the same `CustomFeatureAState` as the tab A and detail screens.
- An overlay is an ordinary key on the current tab's back stack. **Tab A → Open dialog** pushes the dialog. The bottom sheet entry is registered the same way, but the feature A detail screen is a placeholder for now, so no button opens it. Back, a tap outside, or `navigator.goBack()` pops it.
- The sheet's **Open feature B detail** pops the sheet and then pushes `CustomFeatureBDetail` from `featureB.api`.
- Because the overlay keys are `@Serializable` keys on a saved back stack, an open dialog or sheet comes back after process death, with the shared state.

### Sharing state between one feature's entries

Feature A's entries share a `CustomFeatureAState`. It is a plain class: no `ViewModel`, no Android types, no DI annotations.

```kotlin
internal class CustomFeatureAState : CustomSavedState {
    val visitedIds: StateFlow<List<Int>>
    fun markVisited(id: Int)
    ...
}
```

`CustomFeatureAModule` decides how many instances exist and who gets one:

```kotlin
@Provides @ActivityRetainedScoped
fun provideState(): CustomFeatureAState = CustomFeatureAState()

@IntoSet @Provides
fun provideEntryProviderInstaller(state: CustomFeatureAState): CustomEntryProviderInstaller = { navigator ->
    entry<CustomTabA> {
        val visitedIds by state.visitedIds.collectAsStateWithLifecycle()
        ...
    }
    entry<CustomFeatureADetail> { key ->
        LaunchedEffect(key.id) { state.markVisited(key.id) }
        ...
    }
}
```

Open a few feature A details and tab A's list marks them as visited.

- **Scoped to one installer:** the state is a parameter of feature A's `provideEntryProviderInstaller`, and nothing else asks Hilt for it. The class is `internal` to `featureA.impl`, which in a multi-module app means other features can't even name it.
- **Scoped to specific entries:** inside the installer, an entry shares the state by using it. An entry that doesn't mention `state` has no other way to reach it, because there is no composition local or global to look it up from.
- **Lifetime:** `@ActivityRetainedScoped` gives one instance per activity. It survives configuration changes and is dropped when the activity finishes. It is not tied to entries being on a back stack: popping every feature A entry would not reset it.
- **Process death:** see `CustomSavedState` above. The holder returns its state from `save()` and takes it back in `restore()`; a second multibinding, `provideSavedState`, lets the activity save it without knowing its type.
- **Other DI frameworks:** only the module is Hilt-specific. With another framework, declare the holder once per navigation host and pass it to the same installer.

### ViewModels

Entries can still use their own `ViewModel`s, although no screen in this recipe has one at the moment. `rememberCustomViewModelStoreNavEntryDecorator()` gives every entry its own `ViewModelStore`, cleared when the entry is popped, and each tab's back stack gets its own decorators inside `key(topLevelKey)`.

It replaces `rememberViewModelStoreNavEntryDecorator()` for one reason. `rememberViewModelStoreProvider()` uses the owner's default factory and creation extras as `remember` keys, and a Hilt activity returns a new factory on every call. The decorators are created in the same scope that reads the back stacks, so every push would create a new provider, and disposing the old one clears the `ViewModelStore` of every entry that isn't on screen. The custom function remembers the factory and extras once per owner.
