package org.francestudent.melo.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import org.francestudent.melo.Tab
import org.francestudent.melo.model.Route

/** Opens an artist, album or playlist page. Null where pages cannot be opened. */
val LocalOpenPage = staticCompositionLocalOf<((Route) -> Unit)?> { null }

/** Selected tab, and the pages open above each tab. */
class Navigator(tab: Tab, pages: Map<Tab, List<Route>> = emptyMap()) {
    var tab by mutableStateOf(tab)
    private set
    private var pages by mutableStateOf(pages)

    /** Null when the tab itself is shown. */
    val page: Route? get() = pages[tab]?.lastOrNull()

    /** Identifies what is on screen, to find its scroll position again. */
    val key: String get() = "${tab.name}/${pages[tab].orEmpty().size}/${page ?: ""}"

    fun open(route: Route) {
        if (route != page) pages = pages + (tab to pages[tab].orEmpty() + route)
    }

    fun back() {
        pages = pages + (tab to pages[tab].orEmpty().dropLast(1))
    }

    /** Tapping the current tab closes its pages. */
    fun select(tab: Tab) {
        if (tab == this.tab) showRoot(tab) else this.tab = tab
    }

    fun showRoot(tab: Tab) {
        pages = pages - tab
        this.tab = tab
    }

    companion object {
        @Suppress("UNCHECKED_CAST")
        val Saver = listSaver<Navigator, Any>(
            save = { listOf(it.tab, HashMap(it.pages.mapValues { (_, routes) -> ArrayList(routes) })) },
            restore = { Navigator(it[0] as Tab, it[1] as Map<Tab, List<Route>>) },
        )
    }
}

@Composable
fun rememberNavigator(tab: Tab): Navigator = rememberSaveable(saver = Navigator.Saver) { Navigator(tab) }
