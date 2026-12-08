import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult

buildscript {
    dependencies {
        // Pins the Kotlin version used by AGP's built-in Kotlin support.
        classpath(libs.kotlin.gradle.plugin)
        // Raises the plugins' own libraries to the safe floors in the version catalog.
        constraints {
            listOf(
                libs.floor.bcprov, libs.floor.bcpkix, libs.floor.bcutil, libs.floor.guava, libs.floor.jose4j,
                libs.floor.jdom2, libs.floor.commons.lang3, libs.floor.httpclient,
            ).forEach { classpath(it) }
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

/** The `floor-*` entries of the version catalog: module to lowest safe version. */
val safeFloors: Map<String, String> = extensions.getByType<VersionCatalogsExtension>().named("libs").let { catalog ->
    catalog.libraryAliases.filter { it.startsWith("floor.") }.associate { alias ->
        val library = catalog.findLibrary(alias).get().get()
        library.module.toString() to library.versionConstraint.requiredVersion
    }
}

object Versions {
    /** True if [version] is below [floor], comparing the numeric parts and ignoring suffixes such as `-jre`. */
    fun older(version: String, floor: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val (a, b) = parts(version) to parts(floor)
        for (i in 0 until maxOf(a.size, b.size)) {
            val (x, y) = a.getOrElse(i) { 0 } to b.getOrElse(i) { 0 }
            if (x != y) return x < y
        }
        return false
    }

    /** Every module and version in a resolved graph. */
    fun modules(root: ResolvedComponentResult): Set<String> {
        val seen = mutableSetOf<ResolvedComponentResult>()
        val queue = ArrayDeque(listOf(root))
        while (queue.isNotEmpty()) {
            val component = queue.removeFirst()
            if (!seen.add(component)) continue
            component.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { queue += it.selected }
        }
        return seen.mapNotNull { it.moduleVersion?.let { m -> "${m.group}:${m.name}:${m.version}" } }.toSet()
    }
}

/** Fails if any configuration of the build, the build classpath included, resolves a module below its floor. */
abstract class VerifyDependencyFloors : DefaultTask() {
    @get:Input abstract val floors: MapProperty<String, String>
    @get:Input abstract val resolved: MapProperty<String, Set<String>>

    @TaskAction
    fun verify() {
        val floors = floors.get()
        val below = resolved.get().flatMap { (configuration, modules) ->
            modules.mapNotNull { module ->
                val name = module.substringBeforeLast(':')
                val version = module.substringAfterLast(':')
                floors[name]?.takeIf { Versions.older(version, it) }?.let { "$configuration: $module (needs $it)" }
            }
        }
        if (below.isNotEmpty()) throw GradleException("Below the safe floor:\n" + below.sorted().joinToString("\n"))
    }
}

// Raises any older request in every configuration (lint, KSP and the rest) to its floor.
allprojects {
    val floors = safeFloors
    configurations.configureEach {
        resolutionStrategy.eachDependency {
            val floor = floors[requested.module.toString()] ?: return@eachDependency
            val version = requested.version
            if (version != null && Versions.older(version, floor)) {
                useVersion(floor)
                because("security floor in the version catalog")
            }
        }
    }
}

// One check per project: a project may only resolve its own configurations.
allprojects {
    tasks.register<VerifyDependencyFloors>("verifyDependencyFloors") {
        floors.set(safeFloors)
        val sources = buildscript.configurations.map { "${project.path} buildscript ${it.name}" to it } +
            configurations.filter { it.isCanBeResolved }.map { "${project.path} ${it.name}" to it }
        sources.forEach { (name, configuration) ->
            resolved.put(name, configuration.incoming.resolutionResult.rootComponent.map(Versions::modules))
        }
    }
}
