plugins { `java-library` }

// The RAR decoders of unrar5j, see README.md. Plain Java, so tests of the app use the same code.
java {
  sourceCompatibility = JavaVersion.VERSION_11
  targetCompatibility = JavaVersion.VERSION_11
}

tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
