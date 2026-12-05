package com.denser.june.presentation.navigation

import android.os.Handler
import android.os.Looper

sealed interface NavigationIntent {
    data class NavigateTo(
        val route: Route,
        val popUpToRoute: Route? = null,
        val inclusive: Boolean = false,
        val isSingleTop: Boolean = true
    ) : NavigationIntent

    data object NavigateBack : NavigationIntent
}

interface AppNavigator {
    fun navigateTo(
        route: Route,
        popUpToRoute: Route? = null,
        inclusive: Boolean = false,
        isSingleTop: Boolean = true
    )

    fun navigateBack()
}

class JuneNavigator : AppNavigator {
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val pendingActions = mutableListOf<NavigationIntent>()
    private var dispatcher: ((NavigationIntent) -> Unit)? = null

    fun attachDispatcher(onIntent: (NavigationIntent) -> Unit) {
        dispatcher = onIntent
        if (pendingActions.isNotEmpty()) {
            val queued = pendingActions.toList()
            pendingActions.clear()
            queued.forEach(onIntent)
        }
    }

    fun detachDispatcher(onIntent: (NavigationIntent) -> Unit) {
        if (dispatcher === onIntent) {
            dispatcher = null
        }
    }

    override fun navigateTo(
        route: Route,
        popUpToRoute: Route?,
        inclusive: Boolean,
        isSingleTop: Boolean
    ) {
        dispatch(NavigationIntent.NavigateTo(route, popUpToRoute, inclusive, isSingleTop))
    }

    override fun navigateBack() {
        dispatch(NavigationIntent.NavigateBack)
    }

    private fun dispatch(intent: NavigationIntent) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dispatchOnMain(intent) }
        } else {
            dispatchOnMain(intent)
        }
    }

    private fun dispatchOnMain(intent: NavigationIntent) {
        val currentDispatcher = dispatcher
        if (currentDispatcher != null) {
            currentDispatcher(intent)
        } else {
            pendingActions.add(intent)
        }
    }
}
