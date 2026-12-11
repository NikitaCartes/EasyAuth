plugins {
    id("dev.kikugie.stonecutter")
    id("me.modmuss50.mod-publish-plugin") version "2.2.0"
}
stonecutter active "26.4"

// Loader constants for //? conditions, derived from the node id suffix (bare nodes default to fabric).
stonecutter parameters {
    constants.match(current.project.substringAfterLast('-', "fabric"), "fabric", "neoforge")
}

stonecutter.tasks {
    order("publishMods")
}

// One GitHub release for the whole version matrix: this root task creates it (empty),
// and every node's publishGithub uploads its jar into it via `parent`.
apply(from = file("gradle/mod-version.gradle.kts"))
val dynamicVersion = extra["dynamicVersion"] as String

publishMods {
    val githubToken = System.getenv("GITHUB_TOKEN") ?: ""

    dryRun = githubToken.isEmpty()
    version = dynamicVersion
    displayName = dynamicVersion
    changelog = rootProject.file("RELEASE_NOTE.md").readText()
    type = STABLE

    github {
        accessToken = githubToken
        repository = "NikitaCartes/EasyAuth"
        commitish = "stonecutter-backport"
        tagName = dynamicVersion
        allowEmptyFiles = true
    }
}
