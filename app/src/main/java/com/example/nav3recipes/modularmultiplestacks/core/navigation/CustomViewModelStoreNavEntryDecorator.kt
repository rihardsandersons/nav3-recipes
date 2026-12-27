package com.example.nav3recipes.modularmultiplestacks.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.defaultViewModelCreationExtras
import androidx.lifecycle.defaultViewModelProviderFactory
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreProvider
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator

/**
 * Gives every [NavEntry] its own `ViewModelStore` via [LocalViewModelStoreOwner], cleared when the
 * entry is popped. It does the same job as `rememberViewModelStoreNavEntryDecorator()`, and
 * differs only in how the provider is remembered (see the comment below).
 *
 * @param viewModelStoreOwner the [ViewModelStoreOwner] that holds the entries' `ViewModelStore`s.
 */
@Composable
fun <T : Any> rememberCustomViewModelStoreNavEntryDecorator(
    viewModelStoreOwner: ViewModelStoreOwner =
        checkNotNull(LocalViewModelStoreOwner.current) {
            "No ViewModelStoreOwner was provided via LocalViewModelStoreOwner"
        },
): NavEntryDecorator<T> {
    // rememberViewModelStoreProvider() is keyed on the owner's default factory and extras, but a
    // Hilt activity returns a new factory (and ComponentActivity new extras) on every call. This
    // function recomposes whenever a back stack changes, and a new provider would clear the
    // ViewModelStores of every entry that is not on screen, so remember them once per owner.
    val defaultFactory = remember(viewModelStoreOwner) {
        viewModelStoreOwner.defaultViewModelProviderFactory
    }
    val defaultCreationExtras = remember(viewModelStoreOwner) {
        viewModelStoreOwner.defaultViewModelCreationExtras
    }
    val viewModelStoreProvider = rememberViewModelStoreProvider(
        parent = viewModelStoreOwner,
        defaultCreationExtras = defaultCreationExtras,
        defaultFactory = defaultFactory,
    )
    return remember(viewModelStoreProvider) {
        NavEntryDecorator(
            onPop = { contentKey -> viewModelStoreProvider.clearKey(contentKey) },
            decorate = { entry ->
                val owner = rememberViewModelStoreOwner(entry.contentKey, viewModelStoreProvider)
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    entry.Content()
                }
            },
        )
    }
}
