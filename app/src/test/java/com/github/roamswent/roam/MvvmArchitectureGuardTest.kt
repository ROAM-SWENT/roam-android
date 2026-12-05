/*
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam

import com.github.roamswent.roam.SourceScanTestUtils.assertMissingDirectoryProducesSkip
import com.github.roamswent.roam.SourceScanTestUtils.assertProductionUiSourcesPass
import com.github.roamswent.roam.SourceScanTestUtils.findLineMatches
import com.github.roamswent.roam.SourceScanTestUtils.scanKotlinSources
import com.github.roamswent.roam.SourceScanTestUtils.stripComments
import com.github.roamswent.roam.SourceScanTestUtils.withScratchKotlinFile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fails the build if any ViewModel imports Firebase or a concrete repository/store implementation,
 * or if a domain repository interface leaks Firebase Auth SDK types.
 */
class MvvmArchitectureGuardTest {

  @Test
  fun productionViewModelsContainNoFirebaseOrConcreteRepositoryImports() {
    assertProductionUiSourcesPass(
        "MVVM ViewModel architecture violations",
        MvvmScanner::scanViewModels,
    )
  }

  @Test
  fun productionModelRepositoryInterfacesContainNoFirebaseAuthTypes() {
    val result = MvvmScanner.scanModelRepositoryInterfaces(resolveModelSourceDirectory())
    assertNull(result.skipReason, result.skipReason)
    assertTrue(
        "MVVM repository interface violations:\n${result.violations.joinToString("\n")}",
        result.violations.isEmpty(),
    )
  }

  @Test
  fun viewModelImportingFirebaseUserIsFlagged() {
    withScratchKotlinFile(
        "sample/SampleViewModel.kt",
        "package com.github.roamswent.roam.ui.sample\n" +
            "import com.google.firebase.auth.FirebaseUser\n" +
            "class SampleViewModel\n",
    ) { rootDir ->
      val result = MvvmScanner.scanViewModels(rootDir)

      assertEquals(
          listOf("sample/SampleViewModel.kt:2: com.google.firebase.auth.FirebaseUser"),
          result.violations,
      )
    }
  }

  @Test
  fun viewModelImportingConcreteRepositoryIsFlagged() {
    withScratchKotlinFile(
        "sample/SampleViewModel.kt",
        "package com.github.roamswent.roam.ui.sample\n" +
            "import com.github.roamswent.roam.model.guide.FirestoreSavedGuideRepository\n" +
            "class SampleViewModel\n",
    ) { rootDir ->
      val result = MvvmScanner.scanViewModels(rootDir)

      assertEquals(
          listOf(
              "sample/SampleViewModel.kt:2: import com.github.roamswent.roam.model.guide.FirestoreSavedGuideRepository"
          ),
          result.violations,
      )
    }
  }

  @Test
  fun viewModelUsingRepositoryInterfaceAndCommentMentionsPasses() {
    withScratchKotlinFile(
        "sample/SampleViewModel.kt",
        "package com.github.roamswent.roam.ui.sample\n" +
            "import com.github.roamswent.roam.model.guide.SavedGuideRepository\n" +
            "// Firestore and com.google.firebase.auth.FirebaseUser mentioned only in comments\n" +
            "class SampleViewModel(private val repository: SavedGuideRepository)\n",
    ) { rootDir ->
      val result = MvvmScanner.scanViewModels(rootDir)

      assertTrue(result.violations.toString(), result.violations.isEmpty())
    }
  }

  @Test
  fun nonViewModelUiFilesAreIgnoredByViewModelScanner() {
    withScratchKotlinFile(
        "sample/SampleScreen.kt",
        "package com.github.roamswent.roam.ui.sample\n" +
            "import com.github.roamswent.roam.model.authentication.AuthRepositoryFirebase\n" +
            "fun SampleScreen() = Unit\n",
    ) { rootDir ->
      val result = MvvmScanner.scanViewModels(rootDir)

      assertTrue(result.violations.toString(), result.violations.isEmpty())
    }
  }

  @Test
  fun modelRepositoryInterfaceImportingFirebaseAuthTypesIsFlagged() {
    withScratchKotlinFile(
        "authentication/SampleRepository.kt",
        "package com.github.roamswent.roam.model.authentication\n" +
            "import com.google.firebase.auth.FirebaseUser\n" +
            "import com.google.firebase.auth.EmailAuthProvider\n" +
            "interface SampleRepository\n",
    ) { rootDir ->
      val result = MvvmScanner.scanModelRepositoryInterfaces(rootDir)

      assertEquals(
          listOf(
              "authentication/SampleRepository.kt:2: import com.google.firebase.auth.FirebaseUser",
              "authentication/SampleRepository.kt:3: import com.google.firebase.auth.EmailAuthProvider",
          ),
          result.violations,
      )
    }
  }

  @Test
  fun concreteModelRepositoriesAreIgnoredByInterfaceScanner() {
    withScratchKotlinFile(
        "authentication/FirestoreSampleRepository.kt",
        "package com.github.roamswent.roam.model.authentication\n" +
            "import com.google.firebase.auth.FirebaseUser\n" +
            "class FirestoreSampleRepository\n",
    ) { rootDir ->
      val result = MvvmScanner.scanModelRepositoryInterfaces(rootDir)

      assertTrue(result.violations.toString(), result.violations.isEmpty())
    }
  }

  @Test
  fun missingDirectoriesProduceSkipResults() {
    assertMissingDirectoryProducesSkip(MvvmScanner::scanViewModels)
    assertMissingDirectoryProducesSkip(MvvmScanner::scanModelRepositoryInterfaces)
  }

  private fun resolveModelSourceDirectory(): File {
    val userDir = File(System.getProperty("user.dir") ?: ".")
    val candidates =
        listOf(
            userDir.resolve("app/src/main/java/com/github/roamswent/roam/model"),
            userDir.resolve("src/main/java/com/github/roamswent/roam/model"),
        )
    return candidates.firstOrNull(File::isDirectory) ?: candidates.first()
  }

  internal object MvvmScanner {
    private val firebaseReferencePattern = Regex("""(com\.google\.firebase\.[A-Za-z0-9_.*]+)""")
    private val concreteRepositoryImportPattern =
        Regex(
            """^\s*(import\s+[\w.]+\.(?:Firestore\w*|AuthRepositoryFirebase|ProfileRepositoryFirebase|FirebaseGeminiClient|GuideRepositoryImpl|SharedPreferences\w*|DataStore\w*|AndroidLocation\w*|AssetOffline\w*|WikidataNearby\w*|CachingNearby\w*))\b""",
            RegexOption.MULTILINE,
        )
    private val modelInterfaceFirebaseAuthPattern =
        Regex(
            """^\s*(import\s+com\.google\.firebase\.auth\.(?:FirebaseUser|EmailAuthProvider))\b""",
            RegexOption.MULTILINE,
        )

    fun scanViewModels(sourceDirectory: File): ScanResult =
        scanKotlinSources(sourceDirectory) { relativePath, source ->
          val fileName = relativePath.substringAfterLast('/')
          if (!fileName.contains("ViewModel")) {
            emptyList()
          } else {
            findLineMatches(
                    stripComments(source),
                    firebaseReferencePattern,
                    concreteRepositoryImportPattern,
                )
                .map { "$relativePath:${it.line}: ${it.literal}" }
          }
        }

    fun scanModelRepositoryInterfaces(sourceDirectory: File): ScanResult =
        scanKotlinSources(sourceDirectory) { relativePath, source ->
          val fileName = relativePath.substringAfterLast('/')
          val isRepositoryInterface =
              fileName.endsWith("Repository.kt") &&
                  !fileName.startsWith("Firestore") &&
                  !fileName.endsWith("Firebase.kt") &&
                  !fileName.endsWith("Impl.kt")
          if (!isRepositoryInterface) {
            emptyList()
          } else {
            findLineMatches(stripComments(source), modelInterfaceFirebaseAuthPattern).map {
              "$relativePath:${it.line}: ${it.literal}"
            }
          }
        }
  }
}
