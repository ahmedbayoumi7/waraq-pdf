package app.waraq.pdf.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** User-selectable navigation layout mode. */
enum class LayoutMode {
    AUTO,
    MOBILE,
    TABLET,
}

/** Width threshold in dp at which AUTO switches to the tablet NavigationRail layout. */
const val TABLET_BREAKPOINT_DP: Int = 600

/** Parses a persisted string into [LayoutMode], falling back safely to [LayoutMode.AUTO]. */
fun parseLayoutMode(raw: String?): LayoutMode {
    return LayoutMode.entries.firstOrNull { it.name == raw } ?: LayoutMode.AUTO
}

/** Resolves whether the UI should render in tablet mode for the given [mode] and screen width. */
fun resolveIsTablet(mode: LayoutMode, widthDp: Int): Boolean {
    return when (mode) {
        LayoutMode.AUTO -> widthDp >= TABLET_BREAKPOINT_DP
        LayoutMode.MOBILE -> false
        LayoutMode.TABLET -> true
    }
}

private val Context.layoutDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "waraq_layout_preferences"
)

/** DataStore-backed persistence for the user's preferred [LayoutMode]. */
class LayoutPreferences(private val context: Context) {
    private val layoutModeKey = stringPreferencesKey("layout_mode")

    val layoutModeFlow: Flow<LayoutMode> = context.layoutDataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs -> parseLayoutMode(prefs[layoutModeKey]) }

    suspend fun setLayoutMode(mode: LayoutMode) {
        context.layoutDataStore.edit { prefs ->
            prefs[layoutModeKey] = mode.name
        }
    }
}
