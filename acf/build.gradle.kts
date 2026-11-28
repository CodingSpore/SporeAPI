plugins {
    id("sporeapi.module")
}

dependencies {
    compileOnly(libs.paper.api)

    api(project(":SporeAPI-Paper"))

    api(libs.acf.paper)
}