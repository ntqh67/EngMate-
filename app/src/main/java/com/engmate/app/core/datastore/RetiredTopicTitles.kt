package com.engmate.app.core.datastore

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Titles of bundled vocabulary topics that an admin renamed or deleted. The vocabulary seeder matches topics by title
 * on every launch, so without this list it would bring such a topic back.
 */
@Singleton
class RetiredTopicTitles @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("retired_topic_titles", Context.MODE_PRIVATE)

    fun contains(title: String): Boolean = prefs.getBoolean(key(title), false)
    fun add(title: String) { prefs.edit().putBoolean(key(title), true).apply() }
    /** A topic given its old title again is no longer retired. */
    fun remove(title: String) { prefs.edit().remove(key(title)).apply() }

    private fun key(title: String) = title.trim().lowercase()
}
