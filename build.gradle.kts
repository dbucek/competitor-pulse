plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.vaadin)
}

group = "com.competitorpulse"
version = "0.1.0"

repositories {
    mavenCentral()
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

dependencies {
    implementation(platform(libs.spring.boot.bom))
    implementation(platform(libs.vaadin.bom))
    implementation("com.vaadin:vaadin-core")
    implementation("com.vaadin:vaadin-spring-boot-starter")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-jackson")
    implementation(libs.eclipsestore.storage.embedded)
    // Reads the links on websites; already on the classpath through Vaadin, which sets the version.
    implementation("org.jsoup:jsoup")
    developmentOnly(platform(libs.vaadin.bom))
    developmentOnly("com.vaadin:vaadin-dev")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("com.vaadin:vaadin-dev")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

tasks.withType<Test> {
    useJUnitPlatform()
    // The test classes share nothing, so they run side by side.
    maxParallelForks = 3
}

tasks.named<Jar>("jar") {
    enabled = false
}
