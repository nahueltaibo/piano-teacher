package com.nahueltaibo.pianoteacher.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import com.nahueltaibo.pianoteacher.update.NEW_APP

private val TABLES = setOf("profile", "play", "lesson", "day")

/** Lets the app with the new name, and no other, read the players and their progress. */
class Handover : ContentProvider() {
    private val store by lazy { Store(context!!) }

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? {
        // Android fills in callingPackage and checks it belongs to the caller.
        if (callingPackage != NEW_APP) throw SecurityException("Only $NEW_APP can read this")
        return when (val name = uri.lastPathSegment) {
            in TABLES -> store.readableDatabase.rawQuery("SELECT * FROM $name", null)
            "settings" -> settings()
            else -> null
        }
    }

    /** Each player's mode, speed and note letters. The song folder stays: Android gave that access to this app only. */
    private fun settings() = MatrixCursor(arrayOf("name", "value")).apply {
        for ((name, value) in context!!.getSharedPreferences("settings", 0).all) if (value is Boolean || value is Int) addRow(arrayOf(name, "$value"))
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
}
