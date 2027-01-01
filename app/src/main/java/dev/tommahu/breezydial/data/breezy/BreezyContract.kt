package dev.tommahu.breezydial.data.breezy

import android.net.Uri

/**
 * Everything we know about Breezy Weather's content provider contract.
 * Source: breezy-weather-data-sharing-lib (LGPL-3.0), ProviderUri / ProviderVersion /
 * ProviderLocation and the sample app. Re-check there when Breezy updates.
 * Only release builds (org.breezyweather) are supported.
 */
internal object BreezyContract {
    const val PACKAGE = "org.breezyweather"
    const val PERMISSION = "$PACKAGE.READ_PROVIDER"
    const val AUTHORITY = "$PACKAGE.provider.weather"

    /** Broadcast Breezy sends after refreshing; extras: UpdatedLocationIds, AllLocationIds. */
    const val ACTION_UPDATE_NOTIFIER = "$PACKAGE.ACTION_UPDATE_NOTIFIER"
    const val EXTRA_UPDATED_IDS = "UpdatedLocationIds"
    const val EXTRA_ALL_IDS = "AllLocationIds"

    /** We accept any 0.x contract (minor versions only add or rename nullable fields). */
    const val SUPPORTED_MAJOR = 0

    private val base: Uri = Uri.parse("content://$AUTHORITY")
    val versionUri: Uri = base.buildUpon().appendPath("version").build()
    val locationsUri: Uri = base.buildUpon().appendPath("locations").build()
    val weatherUri: Uri = base.buildUpon().appendPath("weather").build()

    object Version {
        const val MAJOR = "major"
        const val MINOR = "minor"
    }

    object Location {
        const val ID = "id"
        const val LATITUDE = "latitude"
        const val LONGITUDE = "longitude"
        const val TIMEZONE = "timezone"
        const val CUSTOM_NAME = "custom_name"
        const val CITY = "city"
        const val DISTRICT = "district"
        const val IS_CURRENT_POSITION = "is_current_position"
        const val WEATHER = "weather" // gzip-compressed UTF-8 JSON, null in the locations list
    }
}
