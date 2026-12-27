package app.brokoli5191.selkie.database

import app.brokoli5191.selkie.database.objects.CookieProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeCookieProfileDao(vararg urls: String) : CookieProfileDao {
    private val profiles =
        MutableStateFlow(
            urls.mapIndexed { index, url ->
                CookieProfile(id = index + 1, url = url, content = "")
            },
        )

    /** The addresses on the list. */
    val urls: List<String>
        get() = profiles.value.map { it.url }

    override fun all(): Flow<List<CookieProfile>> = profiles.map { all -> all.sortedBy { it.url } }

    override suspend fun save(profile: CookieProfile) = profiles.update { all ->
        // The database chooses a number for what is new.
        val id = if (profile.id == 0) (all.maxOfOrNull { it.id } ?: 0) + 1 else profile.id
        all.filter { it.id != id } + profile.copy(id = id)
    }

    override suspend fun delete(profile: CookieProfile) = profiles.update { all ->
        all.filter { it.id != profile.id }
    }

    override suspend fun clear() = profiles.update { emptyList() }
}
