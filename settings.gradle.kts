Dosya adı olarak şunu kopyala:
settings.gradle.kts
Ardından içerik olarak bunu kopyalayıp büyük kutuya yapıştır:
pluginManagement {
repositories {
google()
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
rootProject.name = "OmniStream"
include(":app")
