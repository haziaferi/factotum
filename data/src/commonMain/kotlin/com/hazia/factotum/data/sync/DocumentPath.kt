package com.hazia.factotum.data.sync

/**
 * SPEC:R219: the path, `/`-separated under the tree's root, of the file whose document id is [id], found by walking
 * the tree at most [depth] folders down; null when the tree holds no such file. A provider whose ids are not paths
 * says where a picked file lies only this way, and a file found here lies in the tree by construction.
 */
fun Documents.pathOf(id: String, depth: Int = 3): String? {
    fun walk(dir: String?, prefix: String, left: Int): String? {
        val children = children(dir)
        children.firstOrNull { !it.directory && it.id == id }?.let { return prefix + it.name }
        if (left == 0) return null
        for (folder in children.filter { it.directory }) walk(folder.id, "$prefix${folder.name}/", left - 1)?.let { return it }
        return null
    }
    return walk(null, "", depth)
}
