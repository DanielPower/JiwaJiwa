plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// The story tools (src/stories): they read the bundled stories with the built
// dictionary and write what's worked out from them. Not
// part of the app. See tools/stories/AGENTS.md.
val stories: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations[stories.implementationConfigurationName].extendsFrom(configurations.implementation.get())
// The tools share the reader's internals (its tokens and grammar patterns) with the app's code.
kotlin.target.compilations.getByName("stories").associateWith(kotlin.target.compilations.getByName("main"))
kotlin.target.compilations.getByName("test").associateWith(kotlin.target.compilations.getByName("stories"))

dependencies {
    // JSON for the bundled stories file.
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
    // The story tools read the stories with a Japanese tokenizer (IPADIC dictionary bundled in the jar)
    // and the built dictionary, and StoryPathTest checks the stories with them. The app ships what they read.
    "storiesImplementation"("com.atilika.kuromoji:kuromoji-ipadic:0.9.0")
    "storiesImplementation"("org.xerial:sqlite-jdbc:3.46.1.3")
    testImplementation(stories.output)
    testImplementation("com.atilika.kuromoji:kuromoji-ipadic:0.9.0")
    testImplementation("org.xerial:sqlite-jdbc:3.46.1.3")
}

tasks.register<JavaExec>("stories") {
    group = "stories"
    description = "Writes each story's summary and the coverage report to core/build/reports/stories, and says what's wrong with them (-Pchapter=story/slug for one chapter). Needs the dictionary built."
    classpath = stories.runtimeClasspath
    mainClass.set("ca.danielpower.jstudy.core.StoryToolsKt")
    // -Pchapter=story/slug (or the chapter's file) says all about that chapter.
    args(rootDir, findProperty("chapter")?.toString().orEmpty())
}

// Plans a long chapter's split at a scene break (#1747): each place it could break, each part's minutes at a
// beginner's pace, running and new words, lesson, and the story check's rules a part would fail. Needs the dictionary built.
tasks.register<JavaExec>("splitPlan") {
    group = "stories"
    description = "Lists where a chapter could split and what each part would be (-Pchapter=story/slug, and -Pat=5,12 for given breaks). Needs the dictionary built."
    classpath = stories.runtimeClasspath
    mainClass.set("ca.danielpower.jstudy.core.SplitPlanKt")
    args(rootDir, findProperty("chapter")?.toString().orEmpty(), findProperty("at")?.toString().orEmpty())
}

// The stories' vocabulary coverage, by JLPT level and where it's met, as one CSV row with its header
// (build/reports/coverage/coverage.csv), for the coverage chart CI publishes (#1046). Needs the dictionary built.
tasks.register<JavaExec>("coverage") {
    group = "stories"
    description = "Writes the stories' vocabulary and grammar coverage by JLPT level to core/build/reports/coverage/coverage.csv and prints it. Needs the dictionary built."
    classpath = stories.runtimeClasspath
    mainClass.set("ca.danielpower.jstudy.core.CoverageToolKt")
    args(rootDir, layout.buildDirectory.file("reports/coverage/coverage.csv").get().asFile)
}

// The stories the app bundles (its assets' stories/: path.json and text/, needs.bin,
// read/, lines.json, senses.json, glosses.json, readings.json, verbs.json and common.json), written for each app build (app/build.gradle.kts)
// rather than committed. Needs the dictionary built.
tasks.register<JavaExec>("storyAssets") {
    group = "stories"
    description = "Writes the stories as the app bundles them (path.json, text/, needs.bin, read/, lines.json, senses.json, glosses.json, readings.json, verbs.json, common.json). Needs the dictionary built."
    classpath = stories.runtimeClasspath
    mainClass.set("ca.danielpower.jstudy.core.StoryAssetsToolKt")
    val out = layout.buildDirectory.dir("generated/storyAssets")
    inputs.files(fileTree("../tools/stories") { exclude("**/*.md") }).withPropertyName("storySources")
    inputs.file("../app/src/main/assets/databases/dictionary.db").withPropertyName("dictionary")
    outputs.dir(out).withPropertyName("stories")
    args(rootDir, out.get().asFile)
}

// Records the stories' sentences with Fish Audio into build/audio, for CI to
// upload to the audio server: only those not listed in -Phave (a file of the
// keys already there, one a line). Says what it would record and cost unless
// -Precord; stops over -Plimit dollars (5 unless given). Needs the dictionary
// built, FISH_API_KEY and ffmpeg.
tasks.register<JavaExec>("storyAudio") {
    group = "stories"
    description = "Records the stories' new sentences with Fish Audio into build/audio (-Phave=listed keys, -Precord to spend, -Plimit=dollars). Needs the dictionary built and FISH_API_KEY."
    classpath = stories.runtimeClasspath
    mainClass.set("ca.danielpower.jstudy.core.StoryAudioToolKt")
    // project's, as a task has its own hasProperty.
    args(
        listOfNotNull(
            rootDir.path,
            project.findProperty("limit")?.toString() ?: "5",
            rootProject.layout.buildDirectory.dir("audio").get().asFile.path,
            project.findProperty("have")?.toString() ?: "",
            if (project.hasProperty("record")) "record" else null,
        ),
    )
}

tasks.test {
    useJUnitPlatform()
    // StoryPathTest reads the stories and, when it's been built, the dictionary.
    inputs.files(fileTree("../tools/stories")).withPropertyName("storySources")
    inputs.files(fileTree("../app/src/main/assets/databases") { include("dictionary.db") }).withPropertyName("dictionary")
    // FontSubsetTest reads the story fonts, their character list and the sources it lists.
    inputs.files(fileTree("../tools/fonts") { exclude(".cache/**") }, fileTree("../app/src/main/res/font")).withPropertyName("fonts")
    inputs.files(fileTree("../app/src/main/kotlin/ca/danielpower/jstudy/ui")).withPropertyName("fontSources")
    // EntryMovesTest reads the dictionary build's link overrides.
    inputs.file("../tools/dictionary/overrides.csv").withPropertyName("dictionaryOverrides")
}

// MODEL BRANCH (#1820): replays JWJ Returning Student's day-28 save on core's scheduler (ReplaySim.kt), -Pruns="new,old,...".
tasks.register<JavaExec>("replaySim") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("ca.danielpower.jstudy.core.ReplaySimKt")
    args(file("src/test/resources/replay1820"), layout.buildDirectory.dir("replay1820").get().asFile, findProperty("runs")?.toString() ?: "new")
    findProperty("storyRead")?.let { systemProperty("storyRead", it.toString()) }
}
