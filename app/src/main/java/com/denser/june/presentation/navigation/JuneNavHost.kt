package com.denser.june.presentation.navigation

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.*
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import com.denser.june.presentation.screens.editor.EditorVM
import com.denser.june.presentation.screens.home.tags.TagDetailVM
import com.denser.june.presentation.utils.LocalJuneLayoutClass
import org.koin.compose.getKoin
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf

@Composable
fun JuneNavHost(
    backStack: List<Route>,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {}
) {
    val navigator = koinInject<AppNavigator>()
    val koin = getKoin()
    val switchCoordinator = LocalEditorSwitchCoordinator.current

    val editorSessions = remember { mutableStateMapOf<Route.Editor, RouteSession<EditorVM>>() }
    val staleEditorKeys = remember { mutableSetOf<Route.Editor>() }
    val tagDetailSessions = remember { mutableStateMapOf<Route.TagDetail, RouteSession<TagDetailVM>>() }
    val staleTagDetailKeys = remember { mutableSetOf<Route.TagDetail>() }

    fun getOrCreateEditorSession(route: Route.Editor): RouteSession<EditorVM> {
        if (staleEditorKeys.remove(route)) {
            editorSessions.remove(route)?.viewModelStore?.clear()
        }
        return editorSessions.getOrPut(route) {
            createRouteSession { koin.get<EditorVM> { parametersOf(route) } }
        }
    }

    fun getOrCreateTagDetailSession(route: Route.TagDetail): RouteSession<TagDetailVM> {
        if (staleTagDetailKeys.remove(route)) {
            tagDetailSessions.remove(route)?.viewModelStore?.clear()
        }
        return tagDetailSessions.getOrPut(route) {
            createRouteSession { koin.get<TagDetailVM> { parametersOf(route.tagName) } }
        }
    }

    val editorRoutesInBackStack = backStack.filterIsInstance<Route.Editor>()
    val tagDetailRoutesInBackStack = backStack.filterIsInstance<Route.TagDetail>()
    val activeEditorRoute = editorRoutesInBackStack.lastOrNull()
    val activeSession = activeEditorRoute?.let { editorSessions[it] }

    LaunchedEffect(activeSession, switchCoordinator) {
        switchCoordinator?.setActiveEditor(activeSession?.viewModel)
        if (activeSession != null && switchCoordinator != null) {
            activeSession.viewModel.state.collect { editorState ->
                switchCoordinator.activeJournalId = editorState.journalId
            }
        }
    }

    LaunchedEffect(editorRoutesInBackStack) {
        val activeSet = editorRoutesInBackStack.toSet()
        staleEditorKeys.removeAll(activeSet)
        val newlyStale = editorSessions.keys.filter { it !in activeSet }
        if (newlyStale.isNotEmpty()) {
            staleEditorKeys.addAll(newlyStale)
            kotlinx.coroutines.delay(300)
            val currentActiveSet = backStack.filterIsInstance<Route.Editor>().toSet()
            editorSessions.keys.toList().forEach { key ->
                if (key !in currentActiveSet) {
                    staleEditorKeys.remove(key)
                    editorSessions.remove(key)?.viewModelStore?.clear()
                }
            }
        }
    }

    LaunchedEffect(tagDetailRoutesInBackStack) {
        val activeSet = tagDetailRoutesInBackStack.toSet()
        staleTagDetailKeys.removeAll(activeSet)
        val newlyStale = tagDetailSessions.keys.filter { it !in activeSet }
        if (newlyStale.isNotEmpty()) {
            staleTagDetailKeys.addAll(newlyStale)
            kotlinx.coroutines.delay(300)
            val currentActiveSet = backStack.filterIsInstance<Route.TagDetail>().toSet()
            tagDetailSessions.keys.toList().forEach { key ->
                if (key !in currentActiveSet) {
                    staleTagDetailKeys.remove(key)
                    tagDetailSessions.remove(key)?.viewModelStore?.clear()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (backStack.none { it is Route.Editor }) {
                editorSessions.values.forEach { it.viewModelStore.clear() }
                editorSessions.clear()
                staleEditorKeys.clear()
                switchCoordinator?.setActiveEditor(null)
            }
            if (backStack.none { it is Route.TagDetail }) {
                tagDetailSessions.values.forEach { it.viewModelStore.clear() }
                tagDetailSessions.clear()
                staleTagDetailKeys.clear()
            }
        }
    }

    val directionMultiplier = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val currentStack = backStack.toList()
    val navDirectionState = remember {
        object {
            var lastStack: List<Route> = currentStack
            var isPop: Boolean = false
        }
    }
    if (currentStack != navDirectionState.lastStack) {
        val old = navDirectionState.lastStack
        val new = currentStack
        navDirectionState.isPop = old.firstOrNull() == new.firstOrNull() &&
                new.size < old.size &&
                new.indices.all { i -> new[i] == old[i] }
        navDirectionState.lastStack = new
    }
    val layoutClass = LocalJuneLayoutClass.current
    val topRoute = backStack.lastOrNull()
    val settingsIndex = backStack.indexOfLast { it is Route.Settings }
    val activeSettingsRoute = if (layoutClass.isExpandedOrLarger && settingsIndex != -1) {
        backStack.getOrNull(settingsIndex + 1)
    } else {
        null
    }
    val isHomeSceneActive = topRoute is Route.Home || topRoute is HomeSplitEntry
    val activePrimaryHomeRoute = if (isHomeSceneActive) {
        if (layoutClass.isExpandedOrLarger) {
            backStack.lastOrNull { it is Route.Home || it is Route.TagDetail }
        } else {
            topRoute
        }
    } else {
        null
    }
    val sceneStrategies = remember(layoutClass) {
        listOf(SplitPaneSceneStrategy<Route>(layoutClass))
    }

    CompositionLocalProvider(
        LocalActiveSettingsRoute provides activeSettingsRoute,
        LocalActivePrimaryHomeRoute provides activePrimaryHomeRoute,
        LocalTopRoute provides topRoute
    ) {
        NavDisplay(
            backStack = backStack,
            modifier = modifier,
            onBack = onBack,
            sceneStrategies = sceneStrategies,
            transitionSpec = {
                val isForward = isForwardTransition(
                    initialState = initialState,
                    targetState = targetState,
                    backStack = backStack,
                    fallbackIsPop = navDirectionState.isPop,
                )
                if (isForward) {
                    slideInHorizontally(initialOffsetX = { directionMultiplier * it }) togetherWith
                            (slideOutHorizontally(targetOffsetX = { directionMultiplier * -it / 4 }) + fadeOut())
                } else {
                    (slideInHorizontally(initialOffsetX = { directionMultiplier * -it / 4 }) + fadeIn()) togetherWith
                            slideOutHorizontally(targetOffsetX = { directionMultiplier * it })
                }
            },
            popTransitionSpec = {
                (slideInHorizontally(initialOffsetX = { directionMultiplier * -it / 4 }) + fadeIn()) togetherWith
                        slideOutHorizontally(targetOffsetX = { directionMultiplier * it })
            },
            predictivePopTransitionSpec = { _ ->
                (slideInHorizontally(initialOffsetX = { directionMultiplier * -it / 4 }) + fadeIn()) togetherWith
                        slideOutHorizontally(targetOffsetX = { directionMultiplier * it })
            },
            entryProvider = entryProvider {
                homeAndEditorEntries(
                    navigator = navigator,
                    fadeTransitionMetadata = fadeTransitionMetadata,
                    editorVmForRoute = { route -> getOrCreateEditorSession(route).viewModel },
                    tagDetailVmForRoute = { route -> getOrCreateTagDetailSession(route).viewModel },
                    activeEditorVM = { activeEditorRoute?.let { getOrCreateEditorSession(it).viewModel } },
                )
                settingsEntries()
            }
        )
    }
}

private class RouteSession<VM : ViewModel>(
    val viewModelStore: ViewModelStore,
    val viewModel: VM
)

private inline fun <reified VM : ViewModel> createRouteSession(
    crossinline createVm: () -> VM
): RouteSession<VM> {
    val store = ViewModelStore()
    val storeOwner = object : ViewModelStoreOwner {
        override val viewModelStore = store
    }
    val vm = ViewModelProvider(
        storeOwner,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = createVm() as T
        }
    )[VM::class.java]
    return RouteSession(store, vm)
}

private val fadeTransitionMetadata = NavDisplay.transitionSpec {
    fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(220))
} + NavDisplay.popTransitionSpec {
    fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(220))
} + NavDisplay.predictivePopTransitionSpec {
    fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(220))
}

private fun isForwardTransition(
    initialState: Scene<*>,
    targetState: Scene<*>,
    backStack: List<Route>,
    fallbackIsPop: Boolean,
): Boolean {
    val initialIndex = backStack.indexOfLast { initialState.isForRoute(it) }
    val targetIndex = backStack.indexOfLast { targetState.isForRoute(it) }
    return when {
        initialIndex >= 0 && targetIndex >= 0 -> targetIndex > initialIndex
        initialIndex == -1 && targetIndex >= 0 -> !fallbackIsPop
        initialIndex >= 0 && targetIndex == -1 -> true
        else -> !fallbackIsPop
    }
}

private fun Scene<*>.isForRoute(route: Route): Boolean {
    val targetString = route.toString()
    fun matches(k: Any?): Boolean = when {
        k == route || k == targetString -> true
        k is Pair<*, *> -> k.first == route || k.first == targetString
        else -> false
    }
    return matches(key) || entries.any { matches(it.contentKey) }
}
