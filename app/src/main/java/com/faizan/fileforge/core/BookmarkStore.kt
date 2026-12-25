package com.faizan.fileforge.core

import android.content.Context
import android.os.Environment
import com.faizan.fileforge.model.Bookmark
import org.json.JSONArray
import org.json.JSONObject

class BookmarkStore(context: Context) {
    private val prefs = context.getSharedPreferences("fileforge_bookmarks", Context.MODE_PRIVATE)

    fun load(): List<Bookmark> {
        val raw = prefs.getString("items", null) ?: return defaultBookmarks()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                Bookmark(obj.getString("label"), obj.getString("path"))
            }
        }.getOrElse { defaultBookmarks() }
    }

    fun save(list: List<Bookmark>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("label", it.label)
                put("path", it.path)
            })
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    fun add(bookmark: Bookmark) {
        val cur = load().toMutableList()
        if (cur.none { it.path == bookmark.path }) {
            cur.add(bookmark)
            save(cur)
        }
    }

    fun remove(path: String) {
        save(load().filterNot { it.path == path })
    }

    fun isDarkTheme(): Boolean = prefs.getBoolean("dark_theme", true)
    fun setDarkTheme(dark: Boolean) = prefs.edit().putBoolean("dark_theme", dark).apply()

    fun showHidden(): Boolean = prefs.getBoolean("show_hidden", false)
    fun setShowHidden(show: Boolean) = prefs.edit().putBoolean("show_hidden", show).apply()

    fun launchHome(): String =
        prefs.getString("launch_home", null) ?: Environment.getExternalStorageDirectory().absolutePath

    fun setLaunchHome(path: String) = prefs.edit().putString("launch_home", path).apply()

    private fun defaultBookmarks(): List<Bookmark> {
        val ext = Environment.getExternalStorageDirectory().absolutePath
        return listOf(
            Bookmark("Download", "$ext/Download"),
            Bookmark("Documents", "$ext/Documents"),
            Bookmark("DCIM", "$ext/DCIM"),
            Bookmark("Android/data", "$ext/Android/data"),
            Bookmark("/data", "/data")
        )
    }
}
