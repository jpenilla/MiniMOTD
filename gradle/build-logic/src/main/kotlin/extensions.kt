import net.kyori.indra.git.IndraGitExtension
import org.gradle.accessors.dm.LibrariesForLibs
import org.gradle.api.Project
import org.gradle.api.attributes.Attribute
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.getByType

fun Project.lastCommitHash(): String =
  extensions.getByType<IndraGitExtension>().commit().orNull?.name?.substring(0, 7) ?: "unknown"

fun Project.currentBranch(): String {
  System.getenv("GITHUB_HEAD_REF")?.takeIf { it.isNotEmpty() }
    ?.let { return it }
  System.getenv("GITHUB_REF")?.takeIf { it.isNotEmpty() }
    ?.let { return it.replaceFirst("refs/heads/", "") }

  val indraGit = extensions.getByType<IndraGitExtension>().takeIf { it.isPresent }

  return indraGit?.branchName()?.orNull ?: "detached-head"
}

val Project.libs: LibrariesForLibs
  get() = extensions.getByType()

val Project.releaseNotes: Provider<String>
  get() = providers.environmentVariable("RELEASE_NOTES")

val Project.minecraftVersion: String
  get() = libs.versions.minecraft.get()

val bukkitVersions = listOf(
  "1.8.8",
  "1.8.9",
  "1.9.4",
  "1.10.2",
  "1.11.2",
  "1.12.2",
  "1.13.2",
  "1.14.4",
  "1.15.2",
  "1.16.5",
  "1.17.1",
  "1.18.2",
  "1.19.4",
  "1.20.4",
  "1.20.5",
  "1.20.6",
  "1.21.1",
  "1.21.2",
  "1.21.3",
  "1.21.4",
  "1.21.5",
  "1.21.6",
  "1.21.7",
)

val paperVersions = listOf(
  "1.21.8",
  "1.21.9",
  "1.21.10",
  "1.21.11",
  "26.1",
  "26.1.1",
  "26.1.2",
  "26.2",
  "26.3",
  "26.4",
  "26.4.1",
)

val productionJarAttribute = Attribute.of("minimotd.productionJar", String::class.java)
