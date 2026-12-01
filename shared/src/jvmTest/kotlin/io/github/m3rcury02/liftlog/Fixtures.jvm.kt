package io.github.m3rcury02.liftlog

import java.io.File

actual fun readRepoFile(relative: String): String {
    val root = System.getProperty("liftlog.repoRoot") ?: error("liftlog.repoRoot not set")
    return File(root, relative).readText()
}
