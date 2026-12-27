package com.example.nav3recipes.modularmultiplestacks.feature.featureA.impl

import com.example.nav3recipes.modularmultiplestacks.core.navigation.CustomSavedState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * State shared by feature A's entries: the ids of the CustomFeatureADetail entries that have been
 * opened.
 *
 * A plain class with no ViewModel, Android or DI types. [CustomFeatureAModule] decides how many
 * instances exist and who gets one: a single instance per activity, passed only to feature A's
 * entry provider installer.
 */
internal class CustomFeatureAState : CustomSavedState {

    private val _visitedIds = MutableStateFlow<List<Int>>(emptyList())
    val visitedIds: StateFlow<List<Int>> = _visitedIds.asStateFlow()

    fun markVisited(id: Int) {
        _visitedIds.update { ids -> if (id in ids) ids else ids + id }
    }

    fun markNotVisited(id: Int) {
        _visitedIds.update { ids -> ids - id }
    }

    fun clearVisited() {
        _visitedIds.value = emptyList()
    }

    override val saveKey: String = "featureA"

    override fun save(): Any = ArrayList(_visitedIds.value)

    @Suppress("UNCHECKED_CAST")
    override fun restore(saved: Any) {
        _visitedIds.value = (saved as List<Int>).toList()
    }
}
