plugins {
	java
	checkstyle
	id("org.springframework.boot") version "4.2.0"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "in.routiq"
version = "0.0.1-SNAPSHOT"
description = "Routiq shared-ride platform backend modular monolith"

// Avoid Windows OneDrive sync locks on rapidly rewritten build/class directories.
if (projectDir.absolutePath.contains("OneDrive", ignoreCase = true)) {
	val localCacheRoot = System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir")
	layout.buildDirectory.set(file("$localCacheRoot/routiq-gradle-build/api"))
}

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

repositories {
	mavenCentral()
}

val firebaseAdminVersion = "9.12.0"
val awsSdkVersion = "2.30.38"

dependencies {
	implementation(platform("software.amazon.awssdk:bom:$awsSdkVersion"))
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springframework.boot:spring-boot-starter-websocket")
	implementation("org.flywaydb:flyway-database-postgresql")
	implementation("com.google.firebase:firebase-admin:$firebaseAdminVersion")
	implementation("software.amazon.awssdk:sns")
	implementation("software.amazon.awssdk:lambda")
	implementation("software.amazon.awssdk:s3")
	implementation("software.amazon.awssdk:dynamodb")

	runtimeOnly("org.postgresql:postgresql")

	testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
	testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
	testImplementation("org.springframework.boot:spring-boot-starter-flyway-test")
	testImplementation("org.springframework.boot:spring-boot-starter-security-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.boot:spring-boot-starter-websocket-test")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

checkstyle {
	toolVersion = "10.21.4"
	configFile = file("config/checkstyle/checkstyle.xml")
	isIgnoreFailures = false
}

tasks.withType<Test> {
	useJUnitPlatform()
}

tasks.named<Test>("test") {
	useJUnitPlatform {
		excludeTags("integration")
	}
}

tasks.register<Test>("integrationTest") {
	description = "Runs PostgreSQL/PostGIS and external integration tests."
	group = "verification"
	testClassesDirs = sourceSets["test"].output.classesDirs
	classpath = sourceSets["test"].runtimeClasspath
	useJUnitPlatform {
		includeTags("integration")
	}
	shouldRunAfter(tasks.named("test"))
}
