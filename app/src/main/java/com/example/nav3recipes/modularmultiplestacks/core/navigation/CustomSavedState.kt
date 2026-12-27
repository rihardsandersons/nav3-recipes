package com.example.nav3recipes.modularmultiplestacks.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry

/**
 * A plain state holder, created by dependency injection rather than in composition, whose state
 * has to come back after process death.
 *
 * Such a holder outlives configuration changes on its own, but a new, empty instance is created
 * when the process is. [CustomSavedStateEffect] saves and restores it the way `rememberSaveable`
 * does for state created in composition.
 */
interface CustomSavedState {

    /** Unique among all holders. */
    val saveKey: String

    /** Returns the state as a value `rememberSaveable` could store, such as an `ArrayList`. */
    fun save(): Any

    /**
     * Receives the last value [save] returned. Called once per activity instance, before any
     * entry is composed, so after a configuration change it gets the state it already holds.
     */
    fun restore(saved: Any)
}

/**
 * Saves every holder in [states] with the surrounding saved state (the activity's), next to the
 * back stacks. Call it before `NavDisplay`, so entries only ever see restored state.
 */
@Composable
fun CustomSavedStateEffect(states: Set<CustomSavedState>) {
    val registry = LocalSaveableStateRegistry.current ?: return
    states.forEach { state ->
        key(state.saveKey) {
            remember(registry, state) {
                registry.consumeRestored(state.saveKey)?.let(state::restore)
            }
            DisposableEffect(registry, state) {
                val entry = registry.registerProvider(state.saveKey) { state.save() }
                onDispose { entry.unregister() }
            }
        }
    }
}
