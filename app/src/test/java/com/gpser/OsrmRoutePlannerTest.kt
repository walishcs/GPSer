package com.gpser

import com.gpser.domain.routing.FallbackOsrmRemote
import com.gpser.domain.routing.OsrmHttpException
import com.gpser.domain.routing.OsrmRemote
import com.gpser.domain.routing.OsrmRouteData
import com.gpser.domain.routing.OsrmRoutePlanner
import com.gpser.domain.routing.OsrmRouteResponse
import com.gpser.model.RoutePoint
import com.gpser.model.RouteSource
import com.gpser.model.TargetLocation
import com.gpser.model.TravelMode
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OsrmRoutePlannerTest {

    @Test
    fun planner_parsesDistanceDurationAndCoordinates() = runBlocking {
        val remote = object : OsrmRemote {
            override suspend fun route(profile: String, points: List<RoutePoint>): OsrmRouteResponse {
                assertEquals("foot", profile)
                return OsrmRouteResponse(
                    code = "Ok",
                    routes = listOf(
                        OsrmRouteData(
                            distanceMeters = 1234.5,
                            durationSeconds = 678.9,
                            points = listOf(
                                RoutePoint(31.2304, 121.4737, 0L),
                                RoutePoint(31.2310, 121.4740, 0L),
                            ),
                        ),
                    ),
                )
            }
        }

        val planner = OsrmRoutePlanner(remote = remote, routeIdProvider = { "route_mock" })
        val route = planner.planPointToPoint(
            start = TargetLocation("A", 31.2304, 121.4737),
            end = TargetLocation("B", 31.2310, 121.4740),
            mode = TravelMode.WALK,
        )

        assertEquals("route_mock", route.id)
        assertEquals(1234.5, route.distanceMeters, 0.001)
        assertEquals(678.9, route.durationSeconds, 0.001)
        assertEquals(2, route.points.size)
        assertEquals(31.2304, route.points.first().lat, 0.000001)
    }

    @Test
    fun planner_returnsFriendlyMessage_onTimeout() = runBlocking {
        val remote = object : OsrmRemote {
            override suspend fun route(profile: String, points: List<RoutePoint>): OsrmRouteResponse {
                throw SocketTimeoutException("timeout")
            }
        }
        val planner = OsrmRoutePlanner(remote = remote, retryDelayMs = 0L)

        val error = runCatching {
            planner.planViaWaypoints(
                points = listOf(
                    RoutePoint(31.2304, 121.4737, 0L),
                    RoutePoint(31.2310, 121.4740, 0L),
                ),
                mode = TravelMode.CAR,
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertTrue(error?.message?.contains("逾時") == true)
    }

    @Test
    fun planner_retriesOnHttp429_andCachesResult() = runBlocking {
        var calls = 0
        val remote = object : OsrmRemote {
            override suspend fun route(profile: String, points: List<RoutePoint>): OsrmRouteResponse {
                calls += 1
                if (calls == 1) {
                    throw OsrmHttpException(statusCode = 429, message = "rate limited")
                }
                return OsrmRouteResponse(
                    code = "Ok",
                    routes = listOf(
                        OsrmRouteData(
                            distanceMeters = 500.0,
                            durationSeconds = 120.0,
                            points = listOf(
                                RoutePoint(25.0340, 121.5645, 0L),
                                RoutePoint(25.0380, 121.5645, 0L),
                            ),
                        ),
                    ),
                )
            }
        }

        val planner = OsrmRoutePlanner(remote = remote, retryDelayMs = 0L)
        val first = planner.planPointToPoint(
            start = TargetLocation("A", 25.0340, 121.5645),
            end = TargetLocation("B", 25.0380, 121.5645),
            mode = TravelMode.CAR,
        )
        val second = planner.planPointToPoint(
            start = TargetLocation("A", 25.0340, 121.5645),
            end = TargetLocation("B", 25.0380, 121.5645),
            mode = TravelMode.TURBO,
        )

        assertEquals(2, calls)
        assertEquals(RouteSource.OSRM, first.source)
        assertEquals(TravelMode.TURBO, second.mode)
        assertEquals(500.0, second.distanceMeters, 0.001)
    }

    @Test
    fun fallbackRemote_switchesToSecondary_whenPrimaryFails() = runBlocking {
        val primary = object : OsrmRemote {
            override suspend fun route(profile: String, points: List<RoutePoint>): OsrmRouteResponse {
                throw OsrmHttpException(statusCode = 503, message = "unavailable")
            }
        }
        val secondary = object : OsrmRemote {
            override suspend fun route(profile: String, points: List<RoutePoint>): OsrmRouteResponse {
                return OsrmRouteResponse(
                    code = "Ok",
                    routes = listOf(
                        OsrmRouteData(
                            distanceMeters = 900.0,
                            durationSeconds = 200.0,
                            points = listOf(
                                RoutePoint(25.0340, 121.5645, 0L),
                                RoutePoint(25.0420, 121.5645, 0L),
                            ),
                        ),
                    ),
                )
            }
        }

        val planner = OsrmRoutePlanner(
            remote = FallbackOsrmRemote(listOf(primary, secondary)),
            retryDelayMs = 0L,
        )
        val route = planner.planPointToPoint(
            start = TargetLocation("A", 25.0340, 121.5645),
            end = TargetLocation("B", 25.0420, 121.5645),
            mode = TravelMode.SCOOTER,
        )

        assertEquals(RouteSource.OSRM, route.source)
        assertEquals(900.0, route.distanceMeters, 0.001)
    }

    @Test
    fun planner_fallsBackToDirectRoute_whenEnabledAndAllRemotesFail() = runBlocking {
        val remote = object : OsrmRemote {
            override suspend fun route(profile: String, points: List<RoutePoint>): OsrmRouteResponse {
                throw OsrmHttpException(statusCode = 400, osrmCode = "NoRoute", message = "NoRoute")
            }
        }
        val planner = OsrmRoutePlanner(
            remote = remote,
            allowDirectFallback = true,
            retryDelayMs = 0L,
        )

        val route = planner.planPointToPoint(
            start = TargetLocation("Taipei", 25.0340, 121.5645),
            end = TargetLocation("Offshore", 25.0500, 121.5645),
            mode = TravelMode.HYPER_200,
        )

        assertEquals(RouteSource.DIRECT_FALLBACK, route.source)
        assertTrue(route.distanceMeters > 1500.0)
        assertTrue(route.points.size >= 3)
        assertEquals(TravelMode.HYPER_200, route.mode)
    }
}
