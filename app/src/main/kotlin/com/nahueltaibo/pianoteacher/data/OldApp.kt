package com.nahueltaibo.pianoteacher.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseUtils
import android.net.Uri
import android.util.Log

/** The app was com.nahueltaibo.pianoteacher before. Only its last version, "Piano teacher (old)", shares its players. */
private const val OLD_APP = "content://com.nahueltaibo.pianoteacher.handover"

/** Players first: the other tables point at them. */
private val TABLES = listOf("profile", "play", "lesson", "day")

/** Copies everyone from the app's old name, if it's on the device and nobody plays here yet. */
fun bringOldPlayers(context: Context, store: Store) {
    if (store.profiles().isNotEmpty()) return
    try {
        val tables = TABLES.associateWith { rows(context, it) { ContentValues().also { row -> DatabaseUtils.cursorRowToContentValues(this, row) } } ?: return }
        val settings = rows(context, "settings") { getString(0) to getString(1) }.orEmpty()
        store.fill(tables)
        context.getSharedPreferences("settings", 0).edit().apply {
            for ((name, value) in settings) value.toIntOrNull()?.let { putInt(name, it) } ?: putBoolean(name, value.toBoolean())
        }.apply()
    } catch (e: Exception) {
        // The old app keeps its copy, and this is tried again until someone plays here.
        Log.w("OldApp", "Couldn't copy the players", e)
    }
}

/** @return null when the old app isn't there, or is too old to share. */
private fun <T> rows(context: Context, name: String, row: Cursor.() -> T): List<T>? =
    context.contentResolver.query(Uri.parse("$OLD_APP/$name"), null, null, null, null)?.use { c -> buildList { while (c.moveToNext()) add(c.row()) } }
