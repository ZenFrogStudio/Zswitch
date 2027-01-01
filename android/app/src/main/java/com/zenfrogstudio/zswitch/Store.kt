package com.zenfrogstudio.zswitch

import android.content.Context
import androidx.core.content.edit
import com.zenfrogstudio.zswitch.core.Project
import com.zenfrogstudio.zswitch.core.Spot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** The projects, and the way to Claude's voice button if it was taught. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("zswitch", Context.MODE_PRIVATE)

    private val _projects = MutableStateFlow(list("projects") { Project(it.getString("id"), it.getString("name"), it.getJSONArray("spoken").let { all -> List(all.length()) { n -> all.getString(n) } }).let { one -> it.optString("link").ifEmpty { null }?.let { link -> one.copy(link = link) } ?: one } })
    val projects: StateFlow<List<Project>> = _projects

    /** Those that can be gone to. A project without its name can't be recognized, neither by ear nor on the screen. */
    val named get() = _projects.value.filter { it.name.isNotBlank() }

    private val _steps = MutableStateFlow(list("steps") { Spot(it.getString("id"), it.getString("label"), it.getString("kind"), it.getDouble("x").toFloat(), it.getDouble("y").toFloat()) })
    /** What to press, one after the other, from a project's page until voice starts. Empty: find the button by its label. */
    val steps: StateFlow<List<Spot>> = _steps

    /** Adds projects; one that is there already takes the new name and keeps what it was taught. */
    fun add(new: List<Project>) = keep(new.fold(_projects.value) { all, one ->
        if (all.any { it.id == one.id }) all.map { if (it.id == one.id) it.copy(name = one.name.ifBlank { it.name }, link = one.link) else it } else all + one
    })
    fun change(project: Project) = keep(_projects.value.map { if (it.id == project.id) project else it })
    fun remove(project: Project) = keep(_projects.value.filter { it.id != project.id })

    private fun keep(all: List<Project>) {
        _projects.value = all
        write("projects", all.map { JSONObject().put("id", it.id).put("name", it.name).put("spoken", JSONArray(it.spoken)).put("link", it.link) })
    }

    fun teach(steps: List<Spot>) {
        _steps.value = steps
        write("steps", steps.map { JSONObject().put("id", it.id).put("label", it.label).put("kind", it.kind).put("x", it.x.toDouble()).put("y", it.y.toDouble()) })
    }

    private fun write(key: String, all: List<JSONObject>) = prefs.edit { putString(key, JSONArray(all).toString()) }
    private fun <T> list(key: String, read: (JSONObject) -> T): List<T> = JSONArray(prefs.getString(key, "[]")).let { all -> List(all.length()) { read(all.getJSONObject(it)) } }
}
