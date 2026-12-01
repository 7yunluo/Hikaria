// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Modifier
import java.util.jar.JarFile
import kotlin.jvm.internal.FunctionReferenceImpl

/**
 * Ensures compiled Android UI code never uses Kotlin local function references (`::localFn`)
 * that capture outer variables into generated [FunctionReferenceImpl] subclasses.
 *
 * `kotlin.jvm.internal.FunctionReference.equals` compares only `name`, `signature`,
 * `boundReceiver`, and `owner`, ignoring captured fields such as `$roomId`, which can
 * cause Compose slots to retain stale closures across recompositions.
 */
class ComposeLocalFunctionRefSafetyTest {

    @Test
    fun androidAppHasNoCapturingFunctionReferenceImplSubclasses() {
        val anchorClass = Class.forName(
            "im.yunluo7.hikaria.ui.screens.EmojiStickerPanelKt",
            false,
            javaClass.classLoader,
        )
        val classLoader = anchorClass.classLoader
        val codeSourceLocation = anchorClass.protectionDomain.codeSource.location.toURI()
        val root = File(codeSourceLocation)

        val classNames = collectHikariaClassNames(root)
        assertTrue("Expected compiled androidApp classes under ${root.absolutePath}", classNames.size > 50)

        var checkedCount = 0
        val offending = mutableListOf<String>()
        for (className in classNames) {
            val cls = try {
                Class.forName(className, false, classLoader)
            } catch (_: NoClassDefFoundError) {
                // Skip classes whose direct superclass/interface is an Android framework stub unavailable here.
                // Generated FunctionReferenceImpl subclasses only extend Kotlin stdlib classes and always load.
                continue
            }
            checkedCount += 1
            if (!FunctionReferenceImpl::class.java.isAssignableFrom(cls)) continue
            val capturedFields = cls.declaredFields
                .filter { !Modifier.isStatic(it.modifiers) }
                .map { it.name }
            if (capturedFields.isNotEmpty()) {
                offending += "$className captures ${capturedFields.joinToString(", ")}"
            }
        }

        assertTrue("Expected > 50 inspectable androidApp classes, got $checkedCount", checkedCount > 50)
        assertTrue(
            "Found capturing FunctionReferenceImpl classes (use explicit lambdas `{ fn(...) }` instead of `::fn`):\n" +
                offending.joinToString("\n"),
            offending.isEmpty(),
        )
    }

    private fun collectHikariaClassNames(root: File): List<String> {
        val prefix = "im/yunluo7/hikaria/"
        if (root.isDirectory) {
            return root.walkTopDown()
                .filter { it.isFile && it.name.endsWith(".class") }
                .mapNotNull { file ->
                    val rel = file.relativeTo(root).invariantSeparatorsPath
                    if (!rel.startsWith(prefix)) null else rel.removeSuffix(".class").replace('/', '.')
                }
                .sorted()
                .toList()
        }
        JarFile(root).use { jar ->
            return jar.entries().asSequence()
                .map { it.name }
                .filter { it.startsWith(prefix) && it.endsWith(".class") }
                .map { it.removeSuffix(".class").replace('/', '.') }
                .sorted()
                .toList()
        }
    }
}
