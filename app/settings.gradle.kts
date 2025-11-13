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
        // (선택) 플러그인이 카카오 저장소에 있을 일은 거의 없지만, 혹시 몰라 추가 가능
        // maven("https://devrepo.kakao.com/nexus/content/groups/public/")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // ✅ 반드시 추가 (정확한 문법)
        maven("https://devrepo.kakao.com/nexus/content/groups/public/")
    }
}

rootProject.name = "phishing"
include(":app")
include(":wear")
