pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "GLANCElauncher"

// :daydial is the shared Day Dial library. It depends on Compose only, never on :app,
// so dayGLANCE Android can take it as-is later.
include(":daydial")
// :lifedial is the Life Dial, lifeGLANCE's year as a ring (D88). It draws with :daydial's
// geometry, lanes and needle, and like it never depends on :app.
include(":lifedial")
include(":app")
