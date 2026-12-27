package com.contestpulse.core.data

import android.content.Context
import com.contestpulse.core.data.local.ContestDatabase
import com.contestpulse.core.data.preferences.UserPreferencesRepository
import com.contestpulse.core.network.DirectPlatformFetcher
import com.contestpulse.core.network.HybridContestRemoteSource
import com.contestpulse.core.network.SecureHttpClientFactory
import com.contestpulse.core.network.StaticFeedFetcher

/**
 * Lightweight, reflection-free service locator shared by :app and :feature:widget.
 * Keeps APK size small and makes every dependency explicit and auditable.
 */
object DataModuleContainer {
    @Volatile
    private var repository: ContestRepository? = null

    @Volatile
    private var preferencesRepository: UserPreferencesRepository? = null

    @Volatile
    private var configuredFeedUrl: String = ""

    @Volatile
    private var onSyncedListener: (suspend (Context) -> Unit)? = null

    fun init(
        context: Context,
        staticFeedUrl: String,
        onContestsSynced: (suspend (Context) -> Unit)? = null,
    ) {
        if (onContestsSynced != null) {
            onSyncedListener = onContestsSynced
        }
        if (repository != null) return
        synchronized(this) {
            if (repository != null) return
            configuredFeedUrl = staticFeedUrl
            val appContext = context.applicationContext
            val db = ContestDatabase.getInstance(appContext)
            val prefsRepo = UserPreferencesRepository(appContext)
            val okHttp = SecureHttpClientFactory.create()
            val remote = HybridContestRemoteSource(
                staticFeedFetcher = StaticFeedFetcher(staticFeedUrl, okHttp),
                directPlatformFetcher = DirectPlatformFetcher(okHttp),
            )
            preferencesRepository = prefsRepo
            repository = ContestRepository(
                contestDao = db.contestDao(),
                preferencesRepository = prefsRepo,
                networkSource = remote,
                onContestsSynced = { onSyncedListener?.invoke(appContext) },
            )
        }
    }

    fun repository(context: Context): ContestRepository {
        if (repository == null) {
            init(context, configuredFeedUrl)
        }
        return requireNotNull(repository)
    }

    fun preferencesRepository(context: Context): UserPreferencesRepository {
        if (preferencesRepository == null) {
            init(context, configuredFeedUrl)
        }
        return requireNotNull(preferencesRepository)
    }
}
