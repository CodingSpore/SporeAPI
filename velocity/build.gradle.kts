plugins {
    id("sporeapi.module")
}

dependencies {
    compileOnly(libs.velocity.api)

    api(project(":SporeAPI-Shared")) {
        exclude(group = "net.kyori")
        exclude(group = "com.google.code.gson")
    }

    api(platform(libs.cloud.bom))
    api(platform(libs.cloud.minecraft.bom))

    api(libs.cloud.core)
    api(libs.cloud.annotations)
    api(libs.cloud.minecraft.extras)
    api(libs.cloud.velocity)
    api(libs.cloud.kotlin.coroutines.annotations)
}