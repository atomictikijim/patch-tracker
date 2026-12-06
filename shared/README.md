# `shared/` — the patch catalogue both platforms test against

`default-patches.csv` (name, icon key, badge text) is the canonical list of real APA patches. Nothing in the app reads it at runtime: Android bundles it into the unit-test resources (`sourceSets["test"].resources.srcDir(rootProject.file("shared"))`) and XcodeGen bundles it into both iOS test targets, so each platform's unit tests compare every seed against this one file.

Because both platforms' tests depend on it, both Codemagic workflows (`android-instrumented-tests` and `ios-ci`) list `shared/` in their `changeset` includes, so a catalogue-only edit still runs CI. A seed added, renamed or dropped here has to be matched in the app code on both platforms.
