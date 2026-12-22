package com.biplov.kaihatch.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.biplov.kaihatch.model.ZipEntryInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What Explorer shows for a folder or a search. */
internal class ExplorerListing(
    val entries: List<ZipEntryInfo>,
    /** Files at any depth inside each folder in [entries], by the folder's path. */
    val filesInside: Map<String, Int>
)

/** Archives up to this size are listed at once. Larger ones would hold up the screen. */
private const val LIST_AT_ONCE_LIMIT = 2_000

/** Null only while the first listing of a large archive is being made. */
@Composable
internal fun rememberExplorerListing(
    allEntries: List<ZipEntryInfo>,
    folderPath: String,
    query: String
): ExplorerListing? {
    if (allEntries.size <= LIST_AT_ONCE_LIMIT) {
        return remember(allEntries, folderPath, query) { listExplorerEntries(allEntries, folderPath, query) }
    }
    var listing by remember(allEntries) { mutableStateOf<ExplorerListing?>(null) }
    LaunchedEffect(allEntries, folderPath, query) {
        listing = withContext(Dispatchers.Default) { listExplorerEntries(allEntries, folderPath, query) }
    }
    return listing
}

internal fun listExplorerEntries(
    allEntries: List<ZipEntryInfo>,
    folderPath: String,
    query: String
): ExplorerListing = if (query.isNotEmpty()) searchEntries(allEntries, query) else listFolder(allEntries, folderPath)

private fun listFolder(allEntries: List<ZipEntryInfo>, folderPath: String): ExplorerListing {
    val folder = folderPath.trimStart('/')
    val children = LinkedHashMap<String, ZipEntryInfo>()
    val fileCounts = HashMap<String, Int>()

    for (entry in allEntries) {
        val path = entry.path.trimStart('/')
        if (!path.startsWith(folder) || (folder.isNotEmpty() && path == folder)) continue
        val relative = if (folder.isEmpty()) path else path.substring(folder.length).trimStart('/')
        val slash = relative.indexOf('/')
        val name = if (slash >= 0) relative.substring(0, slash) else relative
        val isFolder = slash >= 0 || entry.isDirectory
        if (name !in children) {
            children[name] = entry.copy(
                name = name,
                path = if (isFolder) "$folder$name/" else entry.path,
                isDirectory = isFolder
            )
        }
        if (slash >= 0 && !entry.isDirectory) fileCounts[name] = (fileCounts[name] ?: 0) + 1
    }
    return ExplorerListing(
        entries = children.values.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })),
        filesInside = children.values.filter { it.isDirectory }.associate { it.path to (fileCounts[it.name] ?: 0) }
    )
}

private fun searchEntries(allEntries: List<ZipEntryInfo>, query: String): ExplorerListing {
    val matches = allEntries.filter {
        it.name.contains(query, ignoreCase = true) || it.path.contains(query, ignoreCase = true)
    }
    val folders = matches.filter { it.isDirectory }
    if (folders.isEmpty()) return ExplorerListing(matches, emptyMap())

    val counts = HashMap<String, Int>()
    folders.forEach { counts[it.path.trim('/')] = 0 }
    for (entry in allEntries) {
        if (entry.isDirectory) continue
        val path = entry.path.trimStart('/')
        var slash = path.indexOf('/')
        while (slash >= 0) {
            val parent = path.substring(0, slash)
            counts[parent]?.let { counts[parent] = it + 1 }
            slash = path.indexOf('/', slash + 1)
        }
    }
    return ExplorerListing(matches, folders.associate { it.path to (counts[it.path.trim('/')] ?: 0) })
}
