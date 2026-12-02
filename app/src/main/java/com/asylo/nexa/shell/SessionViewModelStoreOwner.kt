// SessionViewModelStoreOwner - Scopes screen ViewModels to the signed-in user's session (F2).
package com.asylo.nexa.shell

import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras

/**
 * A [ViewModelStoreOwner] over a per-user store held by [AuthGateViewModel]. The store outlives
 * configuration changes (the gate is Activity-scoped) and is cleared on sign-out. Factories and
 * creation extras come from the hosting Activity, so `createSavedStateHandle()` keeps working.
 */
class SessionViewModelStoreOwner(
    override val viewModelStore: ViewModelStore,
    private val host: HasDefaultViewModelProviderFactory?,
) : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {

    override val defaultViewModelProviderFactory: ViewModelProvider.Factory
        get() = host?.defaultViewModelProviderFactory ?: ViewModelProvider.NewInstanceFactory()

    override val defaultViewModelCreationExtras: CreationExtras
        get() = host?.defaultViewModelCreationExtras ?: CreationExtras.Empty
}
