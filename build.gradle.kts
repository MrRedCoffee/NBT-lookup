plugins {
    id("java")
    id("application")
}

group = "com.minecraft"
version = "1.0.0"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

repositories {
    mavenCentral()
    maven { url = uri("https://jitpack.io") }
}

dependencies {
    implementation("com.github.Querz:NBT:6.1")
}

application {
    mainClass.set("RemoveItems")
}

tasks.jar {
    manifest {
        attributes["Main-Class"] = "RemoveItems"
    }
    // Create fat JAR with all dependencies
    from(configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) })
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}
