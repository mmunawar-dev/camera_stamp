package com.gps.gpscamerastamps

import android.app.Application
import com.gps.gpscamerastamps.data.ParkingRepository
import com.gps.gpscamerastamps.location.LocationRepository

/**
 * Application class holding the app-wide singletons (simple service locator).
 * Repositories are shared by every ViewModel so location streams and the
 * persisted parking spot are consistent across screens.
 */
class GpsCameraApp : Application() {

    val locationRepository: LocationRepository by lazy { LocationRepository(this) }
    val parkingRepository: ParkingRepository by lazy { ParkingRepository(this) }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: GpsCameraApp
            private set
    }
}
