plugins {
    id("sporeapi.module")
}

dependencies {
    compileOnly(libs.paper.api)

    api(project(":SporeAPI-Shared")) {
        exclude(group = "net.kyori")
        exclude(group = "com.google.code.gson")
    }

    api(libs.invui.core)
    api(libs.invui.kotlin)

    api(platform(libs.cloud.bom))
    api(platform(libs.cloud.minecraft.bom))

    api(libs.cloud.core)
    api(libs.cloud.annotations)
    api(libs.cloud.minecraft.extras)
    api(libs.cloud.paper)
    api(libs.cloud.brigadier)
    api(libs.cloud.kotlin.coroutines.annotations)

    implementation(libs.kotlin.reflect)
}