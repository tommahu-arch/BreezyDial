package dev.tommahu.breezydial.data.breezy

import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import java.util.zip.GZIPInputStream

data class BreezyLocationInfo(
    val id: String,
    val name: String,
    val isCurrentPosition: Boolean,
    val timeZoneId: String,
    val latitude: Double,
    val longitude: Double,
)

/** Why Breezy data is unavailable. Each maps to a user-facing state in the UI/widget. */
sealed interface BreezyResult<out T> {
    data class Ok<T>(val value: T) : BreezyResult<T>
    data object NotInstalled : BreezyResult<Nothing>
    data object PermissionDenied : BreezyResult<Nothing>
    /** Provider returned nothing: sharing is disabled in Breezy (or Breezy is too old). */
    data object SharingDisabled : BreezyResult<Nothing>
    /** The location id is not known to Breezy (ids can change between queries). */
    data object UnknownLocation : BreezyResult<Nothing>
    data class IncompatibleVersion(val major: Int, val minor: Int) : BreezyResult<Nothing>
    data class Failed(val error: Throwable) : BreezyResult<Nothing>
}

class BreezyClient(private val context: Context) {

    fun isInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(BreezyContract.PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun hasPermission(): Boolean =
        context.checkSelfPermission(BreezyContract.PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Checks install, permission and contract version in one go. Ok = ready to query. */
    fun checkAvailable(): BreezyResult<Unit> {
        if (!isInstalled()) return BreezyResult.NotInstalled
        if (!hasPermission()) return BreezyResult.PermissionDenied
        return guarded {
            val cursor = context.contentResolver.query(BreezyContract.versionUri, null, null, null, null)
                ?: return@guarded BreezyResult.SharingDisabled
            cursor.use {
                if (!it.moveToFirst()) return@guarded BreezyResult.SharingDisabled
                val major = it.getInt(it.getColumnIndexOrThrow(BreezyContract.Version.MAJOR))
                val minor = it.getInt(it.getColumnIndexOrThrow(BreezyContract.Version.MINOR))
                if (major == BreezyContract.SUPPORTED_MAJOR) BreezyResult.Ok(Unit)
                else BreezyResult.IncompatibleVersion(major, minor)
            }
        }
    }

    fun getLocations(limit: Int = 50): BreezyResult<List<BreezyLocationInfo>> {
        val ready = checkAvailable()
        if (ready !is BreezyResult.Ok) return ready.asFailure()
        return guarded {
            val uri = BreezyContract.locationsUri.buildUpon()
                .appendQueryParameter("limit", limit.toString()).build()
            val cursor = context.contentResolver.query(uri, null, null, null, null)
                ?: return@guarded BreezyResult.SharingDisabled
            cursor.use { c ->
                val list = buildList { while (c.moveToNext()) add(c.toLocationInfo()) }
                BreezyResult.Ok(list)
            }
        }
    }

    /**
     * Breezy documents that location ids can change between queries. Finds a saved location again:
     * the current-position entry if it was one, else same coordinates, else same display name.
     */
    fun findMatching(isCurrentPosition: Boolean, latitude: Double?, longitude: Double?, name: String): BreezyLocationInfo? {
        val all = (getLocations(limit = 100) as? BreezyResult.Ok)?.value ?: return null
        if (isCurrentPosition) all.firstOrNull { it.isCurrentPosition }?.let { return it }
        if (latitude != null && longitude != null) {
            all.firstOrNull { Math.abs(it.latitude - latitude) < 0.0005 && Math.abs(it.longitude - longitude) < 0.0005 }?.let { return it }
        }
        return all.firstOrNull { it.name == name }
    }

    /**
     * Returns the decompressed weather JSON for one location. Only what the dial draws is
     * requested: no daily, minutely, alerts or normals. Hourly data carries isDaylight, so
     * night slots do not need daily sunrise/sunset. Units are fixed so the renderer never converts.
     */
    fun getWeatherJson(locationId: String): BreezyResult<String> {
        val ready = checkAvailable()
        if (ready !is BreezyResult.Ok) return ready.asFailure()
        return guarded {
            val uri = BreezyContract.weatherUri.buildUpon()
                .appendQueryParameter("withDaily", "false")
                .appendQueryParameter("withMinutely", "false")
                .appendQueryParameter("withAlerts", "false")
                .appendQueryParameter("withNormals", "false")
                .appendQueryParameter("temperatureUnit", "c")
                .appendQueryParameter("pressureUnit", "hpa")
                .appendQueryParameter("precipitationUnit", "mm")
                .build()
            val cursor = context.contentResolver.query(uri, null, "id=$locationId", null, null)
                ?: return@guarded BreezyResult.SharingDisabled
            cursor.use { c ->
                if (!c.moveToFirst()) return@guarded BreezyResult.UnknownLocation
                val idx = c.getColumnIndexOrThrow(BreezyContract.Location.WEATHER)
                if (c.isNull(idx)) return@guarded BreezyResult.Failed(IllegalStateException("No weather for location"))
                val json = GZIPInputStream(c.getBlob(idx).inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
                BreezyResult.Ok(json)
            }
        }
    }

    private fun Cursor.toLocationInfo(): BreezyLocationInfo {
        fun str(col: String) = getColumnIndexOrThrow(col).let { if (isNull(it)) null else getString(it) }
        val city = str(BreezyContract.Location.CITY).orEmpty()
        val district = str(BreezyContract.Location.DISTRICT)
        val name = str(BreezyContract.Location.CUSTOM_NAME)
            ?: if (district.isNullOrBlank()) city else "$city, $district"
        return BreezyLocationInfo(
            id = str(BreezyContract.Location.ID).orEmpty(),
            name = name,
            isCurrentPosition = getInt(getColumnIndexOrThrow(BreezyContract.Location.IS_CURRENT_POSITION)) > 0,
            timeZoneId = str(BreezyContract.Location.TIMEZONE).orEmpty(),
            latitude = getDouble(getColumnIndexOrThrow(BreezyContract.Location.LATITUDE)),
            longitude = getDouble(getColumnIndexOrThrow(BreezyContract.Location.LONGITUDE)),
        )
    }

    private inline fun <T> guarded(block: () -> BreezyResult<T>): BreezyResult<T> = try {
        block()
    } catch (e: SecurityException) {
        BreezyResult.PermissionDenied
    } catch (e: Exception) {
        BreezyResult.Failed(e)
    }

    @Suppress("UNCHECKED_CAST")
    private fun BreezyResult<Unit>.asFailure(): BreezyResult<Nothing> = this as BreezyResult<Nothing>
}
