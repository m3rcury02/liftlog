package io.github.m3rcury02.liftlog

/** Reads a file from the repository, e.g. "examples/current-plan.liftplan.json". */
expect fun readRepoFile(relative: String): String
