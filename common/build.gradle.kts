plugins {
    id("sporeapi.module")
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.reflections)
    api(libs.gson)

    api(libs.adventure.api)
    api(libs.adventure.minimessage)
    api(libs.adventure.legacy)

    compileOnly(platform(libs.cloud.bom))
    compileOnly(platform(libs.cloud.minecraft.bom))
    compileOnly(libs.cloud.core)
    compileOnly(libs.cloud.annotations)
    compileOnly(libs.cloud.minecraft.extras)

    implementation(libs.caffeine)
}
dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
