package io.github.anasdahrog0.onecleanpro

/**
 * Who goes into a run. Pulled out of the activity so the rules can be tested:
 * an app has to be installed, chosen, and not excluded.
 */
object RunQueue {

    fun choose(selected: Set<String>, installed: Set<String>, excluded: Set<String>): Set<String> =
        selected.filter { installed.contains(it) && !excluded.contains(it) }.toSet()

    /** What to clean when nothing is chosen yet: the usual suspects, minus the excluded. */
}
