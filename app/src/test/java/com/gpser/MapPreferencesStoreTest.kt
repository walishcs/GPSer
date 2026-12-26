package com.gpser

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.gpser.data.MapPreferencesStore
import com.gpser.model.MapCameraSnapshot
import com.gpser.model.MovementMode
import com.gpser.model.TargetLocation
import com.gpser.model.TravelMode
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class MapPreferencesStoreTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun preferences_persistTargetCameraAndMovementDefaults() = runTest {
        val store = newStore("map-prefs.preferences_pb")
        val target = TargetLocation("台北 101", 25.033964, 121.564472)
        val camera = MapCameraSnapshot(lat = 25.033964, lng = 121.564472, zoom = 16f)

        store.saveTarget(target)
        store.saveCamera(camera)
        store.setMovementMode(MovementMode.RANDOM_WALK)
        store.setDefaultTravelMode(TravelMode.BIKE)

        assertEquals(target, store.getTargetOrNull())
        assertEquals(camera, store.getCameraOrNull())
        assertEquals(MovementMode.RANDOM_WALK, store.getMovementMode())
        assertEquals(TravelMode.BIKE, store.getDefaultTravelMode())
    }

    private fun newStore(fileName: String): MapPreferencesStore {
        val scope = TestScope(UnconfinedTestDispatcher())
        val file = File(temporaryFolder.root, fileName)
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope.backgroundScope,
            produceFile = { file },
        )
        return MapPreferencesStore(dataStore)
    }
}
