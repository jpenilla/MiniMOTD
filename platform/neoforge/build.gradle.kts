import me.modmuss50.mpp.platforms.modrinth.ModrinthEnvironment

plugins {
  id("net.neoforged.moddev")
  id("minimotd.platform-conventions")
  id("com.gradleup.shadow")
}

neoForge {
  enable {
    version = libs.versions.neoforge.get()
  }
}

val shade: Configuration by configurations.creating

dependencies {
  shade(implementation(projects.minimotdCommon) {
    exclude("net.kyori")
    exclude("com.google.errorprone")
  })

  implementation(libs.adventurePlatformNeoforge)
}

indra {
  javaVersions {
    target(25)
  }
}

tasks {
  shadowJar {
    archiveFileName.set("${project.name}-mc$minecraftVersion-${project.version}.jar")
    configurations = listOf(shade)
    commonConfiguration()
    commonRelocation("io.leangen.geantyref")
  }
  processResources {
    val replacements = mapOf(
      "version" to project.version.toString(),
      "description" to project.description.toString(),
      "github_url" to Constants.GITHUB_URL
    )
    inputs.properties(replacements)
    filesMatching("META-INF/neoforge.mods.toml") {
      expand(replacements)
    }
  }
}

miniMOTDPlatform {
  jarTask.set(tasks.shadowJar)
}

publishMods.modrinth {
  environment = ModrinthEnvironment.DEDICATED_SERVER_ONLY
  modLoaders.add("neoforge")
  minecraftVersions.addAll("26.4", "26.4.1")
  requires("adventure-platform-mod")
  optional("miniplaceholders")
}
