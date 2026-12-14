import java.util.Base64
import javax.inject.Inject

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("androidx.baselineprofile")
}

// release.yml sets the version (APP_VERSION_CODE keeps rising past every upload to
// Play); other builds go by their run number.
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
val appVersionCode = System.getenv("APP_VERSION_CODE")?.takeIf { it.isNotBlank() }?.toInt() ?: buildNumber
val appVersionName = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "0.1.$buildNumber"

// Release signing comes from repository secrets (see "Release signing" in the
// README). Without them the release is signed with the debug key.
val signingKeystore = System.getenv("SIGNING_KEYSTORE_BASE64")?.takeIf { it.isNotBlank() }?.let {
    val file = layout.buildDirectory.file("signing/release.jks").get().asFile
    file.parentFile.mkdirs()
    file.writeBytes(Base64.getMimeDecoder().decode(it))
    file
}

android {
    namespace = "ca.danielpower.jstudy"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.crispyumbrella.jiwajiwa"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        // Where the stories' recordings are downloaded from (the Spaces bucket's CDN), set by CI.
        // Without it the app reads stories in the phone's voice.
        buildConfigField("String", "AUDIO_URL", "\"${System.getenv("AUDIO_URL").orEmpty()}\"")
        // The commit built, for "Report a problem" (#2098); CI sets GITHUB_SHA, a local build has none.
        buildConfigField("String", "COMMIT", "\"${System.getenv("GITHUB_SHA").orEmpty().take(7)}\"")
    }

    signingConfigs {
        if (signingKeystore != null) {
            create("release") {
                storeFile = signingKeystore
                storePassword = System.getenv("SIGNING_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS") ?: "jstudy"
                keyPassword = System.getenv("SIGNING_PASSWORD")
            }
        }
    }

    buildTypes {
        // Pull request builds install next to the release app, so trying one doesn't touch your progress.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // R8 shrinks and optimises the code and drops unused resources. The app loads
            // nothing by name (no reflection, no JSON models), so it needs few keep rules;
            // proguard-rules.pro lists them. The baseline profile is rewritten with R8's
            // mapping, and :baselineprofile runs on the unminified copy (nonMinifiedRelease).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        // The dictionary ships as xz parts (#468), stored as they are, since deflate gains nothing on
        // them, and without the raw database beside them, which tools/dictionary also writes for the
        // story tools and tests. aapt's default patterns are listed too, as setting any replaces them.
        noCompress += "xz"
        ignoreAssetsPatterns += listOf(
            "!.svn", "!.git", "!.ds_store", "!*.scc", ".*", "<dir>_*", "!CVS", "!thumbs.db", "!picasa.ini", "!*~",
            "!dictionary.db",
        )
    }

    packaging {
        resources {
            // Both Kuromoji jars carry the same license and contributor notes.
            pickFirsts += setOf("META-INF/CONTRIBUTORS.md", "META-INF/LICENSE.md")
        }
    }

}

// A dictionary built before #468 has no xz parts, and stale ones would ship an old
// dictionary under the new one's identity: either way, build it again first.
val dictionaryDir = file("src/main/assets/databases")
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
    val raw = File(dictionaryDir, "dictionary.db")
    val packed = File(dictionaryDir, "dictionary.db.0.xz")
    doFirst {
        check(!raw.exists() || (packed.exists() && packed.lastModified() >= raw.lastModified())) {
            "The dictionary's xz parts are missing or older than dictionary.db: run python3 tools/dictionary/build_dictionary.py"
        }
    }
}

// The baseline profile (src/main/generated/baselineProfiles/baseline-prof.txt)
// is committed: it's the profile's source, written by the :baselineprofile
// journey on a device, not by every build. See "Baseline profile" in AGENTS.md.
baselineProfile {
    mergeIntoMain = true
    automaticGenerationDuringBuild = false
}

// The stories (assets' stories/: path.json, an index without the chapters'
// text, which is in text/ a story a file, read as a chapter opens; needs.bin, read/, each
// chapter split into words, lines.json, where each grammar topic is
// used, senses.json, the sense the stories teach for some words, glosses.json, the gloss they pin
// for a few, readings.json, the reading they
// give some, and verbs.json, the nouns each chapter uses as a verb with する) are written from tools/stories by
// :core:storyAssets on each build, not committed. Like the app itself, that
// needs the dictionary built.
abstract class StoryAssets : DefaultTask() {
    @get:InputFiles
    abstract val stories: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun copy() {
        files.sync {
            from(stories)
            into(assets.dir("stories"))
        }
    }
}

val storyAssets = tasks.register<StoryAssets>("storyAssets") {
    stories.from(project(":core").layout.buildDirectory.dir("generated/storyAssets"))
    dependsOn(":core:storyAssets")
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(storyAssets, StoryAssets::assets)
    }
}

// Robolectric downloads its Android jars itself on each fresh machine, outside
// Gradle's cache, so every CI run fetched them and a 429 from Maven Central
// failed the tests (#358). Gradle fetches them instead and CI caches them like
// any other dependency; Robolectric runs offline from the copies. It needs the
// jar for the sdk in src/test/resources/robolectric.properties and, to read the
// app's resources, the newest one it knows. Both must match the Robolectric
// version (DefaultSdkProvider lists them), or every test fails with "Path is
// not a file". Each gets its own configuration, as Gradle would otherwise keep
// only the newer of two versions of one module.
val robolectricVersion = "4.14.1" // update robolectricAndroidAll with it
val robolectricAndroidAll = listOf(
    "14-robolectric-10818077-i7", // sdk=34
    "15-robolectric-12650502-i7", // the newest, for resources
).mapIndexed { i, version ->
    configurations.create("robolectricAndroidAll$i") {
        dependencies.add(project.dependencies.create("org.robolectric:android-all-instrumented:$version"))
    }
}

val robolectricJars = tasks.register<Sync>("robolectricJars") {
    from(robolectricAndroidAll)
    into(layout.buildDirectory.dir("robolectric"))
}

class RobolectricOffline(
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY) val dir: FileCollection,
) : CommandLineArgumentProvider {
    override fun asArguments() = listOf(
        "-Drobolectric.offline=true",
        "-Drobolectric.dependency.dir=${dir.singleFile.absolutePath}",
    )
}

tasks.withType<Test>().configureEach {
    jvmArgumentProviders.add(RobolectricOffline(files(robolectricJars)))
}

// The bundled-stories tests (*BundledTest, LessonLeadFitsTest) read the built dictionary and :core:storyAssets, and
// skip without them. -Pbundled=required (Check pull request, release) builds the stories first and makes a missing
// one fail them (BundledAssets), so they can't pass unrun. It needs the dictionary built.
if (findProperty("bundled") == "required") {
    tasks.withType<Test>().configureEach {
        dependsOn(":core:storyAssets")
        systemProperty("jstudy.bundled", "required")
    }
}

// IntroPathBundledTest's transcripts (app/src/test/intro-path, #1267): -PintroPath=check compares them (Check pull request
// only, so release can't fail on two content PRs' drift), -PintroPath=update rewrites them.
findProperty("introPath")?.let { mode ->
    tasks.withType<Test>().configureEach {
        systemProperty("jstudy.introPath", mode.toString())
        // A change to the transcripts alone reruns the comparison rather than coming from the build cache.
        inputs.dir("src/test/intro-path").withPropertyName("introPath")
    }
}

// -PendPages=all (nightly.yml) walks IntroPathBundledTest on to the foundation's end and draws every finish page up to
// there; without it, only those up to New Housemate (#1504).
findProperty("endPages")?.let { pages ->
    tasks.withType<Test>().configureEach { systemProperty("jstudy.endPages", pages.toString()) }
}

// -PfirstDays=check (nightly.yml) walks IntroPathBundledTest's first-days learners through their first week, from zero to
// each day's soft stop and past it (#1597), and from setup's other ways in to it; without it they're skipped.
findProperty("firstDays")?.let { mode ->
    tasks.withType<Test>().configureEach { systemProperty("jstudy.firstDays", mode.toString()) }
}

// -Pshots=text-messages draws text messages in Landed? and The konbini to app/build/text-messages, by hand, for a pull
// request's screenshots (#2117); without it TextMessageShotsBundledTest is skipped.
findProperty("shots")?.let { shots ->
    tasks.withType<Test>().configureEach { systemProperty("jstudy.shots", shots.toString()) }
}

// -PreviewLoad=write (nightly.yml) walks the first days' learner on to day 30 as a gauge of review load (#1412),
// writing each day's due cards, answers and minutes to app/build/review-load; without it it's skipped. It fails only on
// the walk's checks, never on the numbers.
findProperty("reviewLoad")?.let { mode ->
    tasks.withType<Test>().configureEach { systemProperty("jstudy.reviewLoad", mode.toString()) }
}
// -PloadDays=60 walks the gauge further, by hand, to see where the review load goes (#1412).
// -PkanaMiss=0.2:7 has the gauge's learner miss that share of kana questions, drawn from that seed (#2109), by hand.
findProperty("kanaMiss")?.let { miss ->
    tasks.withType<Test>().configureEach { systemProperty("jstudy.kanaMiss", miss.toString()) }
}
// -PslowKana=check (nightly.yml) walks a learner slow at kana on to day 70, checking kana after the course (#2109).
findProperty("slowKana")?.let { mode ->
    tasks.withType<Test>().configureEach { systemProperty("jstudy.slowKana", mode.toString()) }
}
findProperty("loadDays")?.let { days ->
    tasks.withType<Test>().configureEach { systemProperty("jstudy.loadDays", days.toString()) }
}

// -PtesterPace=write walks the testers' two learners at their own paces to the day's stop (#1694), writing where it
// came to app/build/tester-pace; run by hand.
findProperty("testerPace")?.let { mode ->
    tasks.withType<Test>().configureEach { systemProperty("jstudy.testerPace", mode.toString()) }
}

dependencies {
    implementation(project(":core"))

    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    // Installs the baseline profile on devices whose store doesn't (and on sideloads).
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    baselineProfile(project(":baselineprofile"))
    // Plays the stories' recordings (Ogg Opus, which MediaPlayer can't before Android 10).
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    // Unpacks the bundled dictionary (#468); R8 keeps only the decoder. 0BSD.
    implementation("org.tukaani:xz:1.10")

    // Unit tests run on the JVM; Robolectric stands in for Android (SQLite, Context).
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:$robolectricVersion")
    testImplementation("androidx.test:core-ktx:1.6.1")
    // Semantics tests: what a screen reader is given (#674).
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
