plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.spotless)
}

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("docs/**")
        ktlint(libs.versions.ktlint.get())
        licenseHeader("// Copyright (c) 2026 Mizan contributors")
    }
    kotlinGradle {
        target("**/*.gradle.kts")
        ktlint(libs.versions.ktlint.get())
    }
    format("misc") {
        target("**/*.md", "**/.gitignore", "gradle/libs.versions.toml")
        targetExclude("docs/**")
        trimTrailingWhitespace()
        endWithNewline()
    }
}
