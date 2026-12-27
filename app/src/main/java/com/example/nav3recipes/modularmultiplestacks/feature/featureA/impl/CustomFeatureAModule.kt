package com.example.nav3recipes.modularmultiplestacks.feature.featureA.impl

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.DialogSceneStrategy
import com.example.nav3recipes.modularmultiplestacks.core.navigation.CustomBottomSheetSceneStrategy
import com.example.nav3recipes.modularmultiplestacks.core.navigation.CustomEntryProviderInstaller
import com.example.nav3recipes.modularmultiplestacks.core.navigation.CustomSavedState
import com.example.nav3recipes.modularmultiplestacks.core.navigation.CustomTopLevelDestination
import com.example.nav3recipes.modularmultiplestacks.feature.featureA.api.CustomFeatureADetail
import com.example.nav3recipes.modularmultiplestacks.feature.featureA.api.CustomTabA
import com.example.nav3recipes.modularmultiplestacks.feature.featureB.api.CustomFeatureBDetail
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ActivityRetainedComponent
import dagger.hilt.android.scopes.ActivityRetainedScoped
import dagger.multibindings.IntoSet
import kotlinx.serialization.Serializable

/** Shown as a dialog. Only this feature navigates here, so the key lives in `impl`. */
@Serializable
internal data object CustomFeatureADialog : NavKey

/** Shown as a bottom sheet. Only this feature navigates here, so the key lives in `impl`. */
@Serializable
internal data class CustomFeatureABottomSheet(val id: Int) : NavKey

@Module
@InstallIn(ActivityRetainedComponent::class)
internal object CustomFeatureAModule {

    /**
     * One [CustomFeatureAState] per activity, kept across configuration changes. Nothing outside
     * this module asks for it, so only feature A's installer below can reach it.
     */
    @Provides
    @ActivityRetainedScoped
    fun provideState(): CustomFeatureAState = CustomFeatureAState()

    /** Lets the activity save the state for process death without knowing its type. */
    @IntoSet
    @Provides
    fun provideSavedState(state: CustomFeatureAState): CustomSavedState = state

    @IntoSet
    @Provides
    fun provideTopLevelDestination(): CustomTopLevelDestination = CustomTopLevelDestination(
        key = CustomTabA,
        label = "Tab A",
        icon = Icons.Default.Email,
        order = 0,
    )

    // CustomBottomSheetSceneStrategy.bottomSheet() takes Material 3's experimental sheet properties.
    @OptIn(ExperimentalMaterial3Api::class)
    @IntoSet
    @Provides
    fun provideEntryProviderInstaller(
        state: CustomFeatureAState,
    ): CustomEntryProviderInstaller = { navigator ->
        // Every entry below captures the same `state`. An entry shares it by using it; an entry
        // that doesn't mention it has no way to get it.
        entry<CustomTabA> {
            val visitedIds by state.visitedIds.collectAsStateWithLifecycle()

            CustomTabAScreen(
                visitedIds = visitedIds,
                onDetailClick = { id -> navigator.navigate(CustomFeatureADetail(id)) },
                onOpenDialog = { navigator.navigate(CustomFeatureADialog) },
            )
        }
        entry<CustomFeatureADetail> { key ->
            LaunchedEffect(key.id) { state.markVisited(key.id) }

            CustomFeatureADetailScreen(id = key.id)
        }
        entry<CustomFeatureADialog>(metadata = DialogSceneStrategy.dialog()) {
            val visitedIds by state.visitedIds.collectAsStateWithLifecycle()

            CustomFeatureADialogContent(
                visitedCount = visitedIds.size,
                onConfirm = {
                    state.clearVisited()
                    navigator.goBack()
                },
                onCancel = { navigator.goBack() },
            )
        }
        entry<CustomFeatureABottomSheet>(
            metadata = CustomBottomSheetSceneStrategy.bottomSheet(),
        ) { key ->
            val visitedIds by state.visitedIds.collectAsStateWithLifecycle()

            CustomFeatureABottomSheetContent(
                id = key.id,
                isVisited = key.id in visitedIds,
                onToggleVisited = {
                    if (key.id in visitedIds) {
                        state.markNotVisited(key.id)
                    } else {
                        state.markVisited(key.id)
                    }
                    navigator.goBack()
                },
                // Close the sheet, then push another feature's screen onto tab A.
                onOpenFeatureBDetail = {
                    navigator.goBack()
                    navigator.navigate(CustomFeatureBDetail(id = key.id))
                },
            )
        }
    }
}
