/*
 * Copyright 2024-2026 JPersist
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package persist.jakarta.gradle.util

import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes
import spock.lang.Specification
import spock.lang.TempDir

import java.nio.file.Path

class ClassLineNumberResolverSpec extends Specification {

    @TempDir
    Path tempDir

    def "should resolve class, field, getter, and named query regions from Java source files"() {
        given: "a Java source file with type, field, getter, and @NamedQuery declarations"
        File srcFile = tempDir.resolve("SampleEntity.java").toFile()
        srcFile.text = [
            "package com.example;",
            "",
            "@NamedQuery(",
            "    name = \"SampleEntity.findActive\",",
            "    query = \"SELECT s FROM SampleEntity s\"",
            ")",
            "public class SampleEntity {",
            "    private String status;",
            "",
            "    public boolean isActive() {",
            "        return true;",
            "    }",
            "}"
        ].join("\n")

        when: "resolving regions for entity, field, boolean getter, and named query"
        def entityRegion = ClassLineNumberResolver.resolveRegion("com.example.SampleEntity", "ENTITY", "", false, [:], srcFile)
        def fieldRegion = ClassLineNumberResolver.resolveRegion("com.example.SampleEntity", "ATTRIBUTE", "status", true, [:], srcFile)
        def getterRegion = ClassLineNumberResolver.resolveRegion("com.example.SampleEntity", "ATTRIBUTE", "active", true, [:], srcFile)
        def queryRegion = ClassLineNumberResolver.resolveRegion("com.example.SampleEntity", "NAMED_QUERY", "SampleEntity.findActive", true, [:], srcFile)

        then: "exact 1-based line and column ranges are returned"
        entityRegion.startLine == 7
        entityRegion.startColumn == 1
        entityRegion.endColumn == 28

        fieldRegion.startLine == 8
        fieldRegion.startColumn == 5
        fieldRegion.endColumn == 27

        getterRegion.startLine == 10
        getterRegion.startColumn == 5
        getterRegion.endColumn == 32

        queryRegion.startLine == 4
        queryRegion.startColumn == 5
        queryRegion.endColumn == 38
    }

    def "should extract bytecode line numbers via ASM and fall back cleanly when source files are absent"() {
        given: "a compiled class with LineNumberTable entries for <init>, PUTFIELD, and getter"
        File classesDir = tempDir.resolve("classes").toFile()
        File pkgDir = new File(classesDir, "com/example")
        pkgDir.mkdirs()

        ClassWriter cw = new ClassWriter(0)
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/BytecodeEntity", null, "java/lang/Object", null)
        cw.visitField(Opcodes.ACC_PRIVATE, "tags", "Ljava/util/List;", null, null)?.visitEnd()

        def initMv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null)
        initMv.visitCode()
        Label lInit = new Label()
        initMv.visitLabel(lInit)
        initMv.visitLineNumber(12, lInit)
        initMv.visitVarInsn(Opcodes.ALOAD, 0)
        initMv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false)
        Label lField = new Label()
        initMv.visitLabel(lField)
        initMv.visitLineNumber(15, lField)
        initMv.visitVarInsn(Opcodes.ALOAD, 0)
        initMv.visitInsn(Opcodes.ACONST_NULL)
        initMv.visitFieldInsn(Opcodes.PUTFIELD, "com/example/BytecodeEntity", "tags", "Ljava/util/List;")
        initMv.visitInsn(Opcodes.RETURN)
        initMv.visitMaxs(2, 1)
        initMv.visitEnd()

        def getterMv = cw.visitMethod(Opcodes.ACC_PUBLIC, "getCode", "()Ljava/lang/String;", null, null)
        getterMv.visitCode()
        Label lGetter = new Label()
        getterMv.visitLabel(lGetter)
        getterMv.visitLineNumber(22, lGetter)
        getterMv.visitInsn(Opcodes.ACONST_NULL)
        getterMv.visitInsn(Opcodes.ARETURN)
        getterMv.visitMaxs(1, 1)
        getterMv.visitEnd()
        cw.visitEnd()

        new File(pkgDir, "BytecodeEntity.class").bytes = cw.toByteArray()
        new File(classesDir, "module-info.class").bytes = [0, 1, 2, 3] as byte[]

        when: "scanning classesDir and resolving lines without source files"
        def scanned = ClassLineNumberResolver.scanClassesDir(classesDir)

        then: "bytecode line info is captured and module-info.class is ignored"
        scanned.containsKey("com.example.BytecodeEntity")
        !scanned.containsKey("module-info")
        ClassLineNumberResolver.resolveRegion("com.example.BytecodeEntity", "ENTITY", "", false, scanned, null).startLine == 12
        ClassLineNumberResolver.resolveRegion("com.example.BytecodeEntity", "ATTRIBUTE", "tags", true, scanned, null).startLine == 15
        ClassLineNumberResolver.resolveRegion("com.example.BytecodeEntity", "ATTRIBUTE", "code", true, scanned, null).startLine == 22
        ClassLineNumberResolver.resolveRegion("com.example.BytecodeEntity", "ATTRIBUTE", "missing", true, scanned, null).startLine == 12
        ClassLineNumberResolver.resolveRegion("com.example.Unknown", "ENTITY", "", false, scanned, null).startLine == 1
        ClassLineNumberResolver.scanClassesDir(null).isEmpty()
    }

}
