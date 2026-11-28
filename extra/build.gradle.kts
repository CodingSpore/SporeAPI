plugins {
    id("sporeapi.module")
}

dependencies {
    api(project(":SporeAPI-Shared")) {
        exclude(group = "net.kyori")
        exclude(group = "com.google.code.gson")
    }

    api(libs.mongodb.driver.sync)

    compileOnly(libs.gson)

    api(libs.jedis) {
        exclude(group = "com.google.code.gson")
    }
}