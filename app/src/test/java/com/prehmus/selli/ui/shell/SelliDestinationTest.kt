package com.prehmus.selli.ui.shell

import com.prehmus.selli.ui.household.HOUSEHOLD_ROUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SelliDestinationTest {

    @Test
    fun `routes are unique and stable`() {
        val routes = SelliDestination.entries.map { it.route }
        assertEquals(listOf("calendar", "ideen", "home", "expenses", "location"), routes)
        assertEquals(routes.size, routes.toSet().size)
    }

    @Test
    fun `fromRoute maps every known route back`() {
        SelliDestination.entries.forEach { destination ->
            assertEquals(destination, SelliDestination.fromRoute(destination.route))
        }
    }

    @Test
    fun `fromRoute returns null for the settings route and for unknown input`() {
        assertNull(SelliDestination.fromRoute(SETTINGS_ROUTE))
        assertNull(SelliDestination.fromRoute(null))
        assertNull(SelliDestination.fromRoute("nope"))
    }

    @Test
    fun `bottom navigation contains only calendar home and location in that order`() {
        assertEquals(
            listOf(SelliDestination.CALENDAR, SelliDestination.HOME, SelliDestination.LOCATION),
            SelliDestination.bottomNavigation,
        )
        assertEquals(SelliDestination.HOME, SelliStartDestination)
    }

    @Test
    fun `shared pages including linked folders highlight home in the bottom bar`() {
        val sharedRoutes = listOf(
            HOUSEHOLD_ROUTE,
            SelliDestination.IDEEN.route,
            IDEEN_FOLDER_ROUTE,
            SelliDestination.EXPENSES.route,
        )
        sharedRoutes.forEach { route ->
            assertEquals(SelliDestination.HOME, bottomBarDestinationFor(route))
        }
        SelliDestination.bottomNavigation.forEach { destination ->
            assertEquals(destination, bottomBarDestinationFor(destination.route))
        }
    }
}
