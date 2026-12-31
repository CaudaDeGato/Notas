plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.experimentoslcs.wikilocal"
    compileSdk { version = release(libs.versions.compileSdk.get().toInt()) { minorApiLevel = libs.versions.compileSdkMinor.get().toInt() } }

    defaultConfig {
        // Diferente do namespace, que é só o pacote do código. Também escrito em res/xml/atalhos.xml. Não mude: para o Android seria outro app.
        applicationId = "com.notas.offline"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 33
        versionName = "1.0.0"
    }
    // O APK entregue: só arm64, que é o do Galaxy S25 FE, sem o código das bibliotecas que o app não usa.
    // Aqui ele sai com a chave de depuração da máquina. O workflow o assina de novo com a chave do app, que fica nos segredos do GitHub.
    buildTypes.getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        signingConfig = signingConfigs.getByName("debug")
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        ndk { abiFilters += "arm64-v8a" }
    }
    buildFeatures { compose = true }
    testOptions.unitTests.isIncludeAndroidResources = true
}

/**
 * Escreve no manifesto um `activity-alias` para cada cor e nome, porque o Android não deixa um app mudar o próprio ícone nem
 * o próprio nome. Só um fica ligado, e IconeDoApp.kt troca. As listas são as mesmas de Destaque e NomeDoApp, e um teste confere.
 */
abstract class IconesNoManifesto : DefaultTask() {
    @get:Input abstract val cores: ListProperty<String>
    @get:Input abstract val nomes: MapProperty<String, String>
    @get:OutputFile abstract val saida: RegularFileProperty

    @TaskAction fun escrever() {
        fun icone(classe: String, imagem: String, nome: String) = """
        <activity-alias
            android:name="com.experimentoslcs.wikilocal.$classe"
            android:enabled="${classe == "MainActivity"}"
            android:exported="true"
            android:icon="@mipmap/$imagem"
            android:label="$nome"
            android:targetActivity="com.experimentoslcs.wikilocal.PrincipalActivity">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
            <meta-data android:name="android.app.shortcuts" android:resource="@xml/atalhos" />
        </activity-alias>"""
        val todos = cores.get().flatMap { cor ->
            nomes.get().map { (chave, nome) ->
                // Este nome não pode mudar: é o da tela até a 0.17.0, para o qual os ícones já postos na tela inicial apontam.
                val classe = if (cor == "Azul" && chave.isEmpty()) "MainActivity" else "Icone$cor$chave"
                icone(classe, if (cor == "Azul") "ic_launcher" else "ic_launcher_${cor.lowercase()}", nome)
            }
        } + icone("IconeAnotadoAmore", "ic_launcher_anotado_amore", "Anotado amore")
        saida.get().asFile.writeText(
            "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">\n    <application>${todos.joinToString("")}\n    </application>\n</manifest>\n",
        )
    }
}

androidComponents.onVariants { variante ->
    val tarefa = tasks.register<IconesNoManifesto>("icones${variante.name.replaceFirstChar { it.uppercase() }}NoManifesto") {
        cores = listOf("Azul", "Ciano", "Turquesa", "Verde", "Lima", "Amarelo", "Laranja", "Vermelho", "Rosa", "Violeta")
        nomes = mapOf(
            "" to "Notas", "AnotaAi" to "Anota Aí", "Caderno" to "Caderno", "Fichario" to "Fichário", "Enciclopedia" to "Enciclopédia",
            "Wiki" to "Wiki", "Acervo" to "Acervo", "Guardei" to "Guardei",
            "Acervy" to "Acervy", "AnoteiEEsqueci" to "Anotei e Esqueci", "Wikipobre" to "Wikipobre, a Enciclopédia Livre",
        )
        saida = layout.buildDirectory.file("generated/icones/${variante.name}/AndroidManifest.xml")
    }
    variante.sources.manifests.addGeneratedManifestFile(tarefa, IconesNoManifesto::saida)
}

dependencies {
    implementation(project(":core:saf"))
    implementation(project(":core:index-graph"))
    implementation(project(":core:sync-reconcile"))
    implementation(project(":feature:editor-reader"))
    implementation(project(":feature:capture-ocr"))
    implementation(project(":feature:backup"))
    implementation(libs.core.ktx)
    implementation(libs.mlkit.document.scanner)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.pdf.compose)
    implementation(libs.pdf.document.service)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

// A mensagem inteira de uma falha aparece no registro do GitHub Actions.
tasks.withType<Test>().configureEach { testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }
