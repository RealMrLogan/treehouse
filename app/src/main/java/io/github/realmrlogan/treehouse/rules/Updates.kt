package io.github.realmrlogan.treehouse.rules

/** An update has to be a newer version of an app that may be updated. */
fun mayUpdate(name: String?, version: Long?, installedVersion: Long?, allowed: Set<String>) =
    name != null && name in allowed && version != null && installedVersion != null && version > installedVersion
