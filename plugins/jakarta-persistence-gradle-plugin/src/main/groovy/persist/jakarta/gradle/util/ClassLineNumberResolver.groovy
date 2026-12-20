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

import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

import java.util.regex.Pattern

/**
 * Resolves exact 1-based Java source line numbers for JPA entities, attributes
 * (fields and getter methods), and named query / stored procedure declarations
 * by combining ASM bytecode {@code LineNumberTable} inspection with source-file
 * symbol lookup when source files are available.
 *
 * @since 1.13.0
 */
final class ClassLineNumberResolver {

    private ClassLineNumberResolver() {
    }

    /**
     * Scans compiled {@code .class} files under {@code classesDir} to extract bytecode
     * line-number metadata keyed by fully qualified class name.
     *
     * @param classesDir The directory containing compiled {@code .class} files.
     * @return Map of fully qualified class name to {@link ClassLineInfo}.
     */
    static Map<String, ClassLineInfo> scanClassesDir(File classesDir) {
        Map<String, ClassLineInfo> result = new LinkedHashMap<>()
        if (classesDir == null || !classesDir.isDirectory()) {
            return result
        }

        classesDir.eachFileRecurse { File file ->
            if (file.isFile() && file.name.endsWith('.class') && file.name != 'module-info.class') {
                file.withInputStream { InputStream is ->
                    try {
                        ClassReader reader = new ClassReader(is)
                        LineNumberClassVisitor visitor = new LineNumberClassVisitor()
                        reader.accept(visitor, ClassReader.SKIP_FRAMES)
                        if (visitor.className != null) {
                            result.put(visitor.className, visitor.build())
                        }
                    } catch (Exception ignored) {
                        // Ignore unreadable class files and fall back gracefully
                    }
                }
            }
        }
        return result
    }

    /**
     * Resolves the best 1-based {@link SourceRegion} ({@code startLine}, {@code startColumn}, and optional {@code endColumn})
     * for a diagnostic location.
     *
     * @param className        The fully qualified class name.
     * @param subjectType      The diagnostic subject type ({@code ENTITY}, {@code ATTRIBUTE}, {@code NAMED_QUERY}, {@code STORED_PROCEDURE}, {@code PARAMETER}).
     * @param subjectName      The attribute, query, or stored procedure name (may be empty).
     * @param isMemberLocation Whether the location targets a member rather than the top-level type.
     * @param bytecodeLines    Map of bytecode line metadata extracted by {@link #scanClassesDir(File)}.
     * @param resolvedSource   Optional physical {@link File} on disk for exact source symbol refinement.
     * @return The resolved {@link SourceRegion}.
     */
    static SourceRegion resolveRegion(String className,
                                      String subjectType,
                                      String subjectName,
                                      boolean isMemberLocation,
                                      Map<String, ClassLineInfo> bytecodeLines,
                                      File resolvedSource) {
        ClassLineInfo info = className ? bytecodeLines?.get(className) : null

        if (resolvedSource != null && resolvedSource.isFile()) {
            SourceRegion sourceRegion = findRegionInSource(resolvedSource, className, subjectType, subjectName, isMemberLocation)
            if (sourceRegion != null) {
                return sourceRegion
            }
        }

        if (info != null) {
            if (isMemberLocation && subjectName) {
                Integer memberLine = info.findMemberLine(subjectName)
                if (memberLine != null && memberLine > 0) {
                    return new SourceRegion(memberLine, 1, null)
                }
            }
            if (info.classStartLine > 0) {
                return new SourceRegion(info.classStartLine, 1, null)
            }
        }

        return new SourceRegion(1, 1, null)
    }

    private static SourceRegion toLineRegion(int oneBasedLine, String rawLine) {
        int leadingSpaces = 0
        while (leadingSpaces < rawLine.length() && Character.isWhitespace(rawLine.charAt(leadingSpaces))) {
            leadingSpaces++
        }
        int startCol = leadingSpaces + 1
        int endCol = Math.max(startCol + 1, rawLine.length() + 1)
        return new SourceRegion(oneBasedLine, startCol, endCol)
    }

    private static SourceRegion findRegionInSource(File sourceFile,
                                                   String className,
                                                   String subjectType,
                                                   String subjectName,
                                                   boolean isMemberLocation) {
        try {
            List<String> lines = sourceFile.readLines('UTF-8')
            if (!isMemberLocation || !subjectName) {
                String simpleName = className?.contains('.')
                    ? className.substring(className.lastIndexOf('.') + 1)
                    : className
                if (simpleName) {
                    Pattern typePattern = Pattern.compile(/\b(class|interface|enum|record)\s+${Pattern.quote(simpleName)}\b/)
                    for (int i = 0; i < lines.size(); i++) {
                        if (typePattern.matcher(lines[i]).find()) {
                            return toLineRegion(i + 1, lines[i])
                        }
                    }
                }
                return null
            }

            if (subjectType in ['NAMED_QUERY', 'STORED_PROCEDURE', 'PARAMETER']) {
                Pattern namedPattern = Pattern.compile(/name\s*=\s*"${Pattern.quote(subjectName)}"/)
                for (int i = 0; i < lines.size(); i++) {
                    if (namedPattern.matcher(lines[i]).find()) {
                        return toLineRegion(i + 1, lines[i])
                    }
                }
            }

            String capitalized = subjectName.length() > 1
                ? subjectName.substring(0, 1).toUpperCase(Locale.ROOT) + subjectName.substring(1)
                : subjectName.toUpperCase(Locale.ROOT)
            Pattern memberPattern = Pattern.compile(
                /\b(${Pattern.quote(subjectName)}\s*[;=,)]|(get|is)${Pattern.quote(capitalized)}\s*\()/
            )
            for (int i = 0; i < lines.size(); i++) {
                String trimmed = lines[i].trim()
                if (!trimmed.startsWith('//') && !trimmed.startsWith('*') && memberPattern.matcher(lines[i]).find()) {
                    return toLineRegion(i + 1, lines[i])
                }
            }
        } catch (Exception ignored) {
            // Fall back to bytecode line numbers
        }
        return null
    }

    /**
     * Immutable bytecode line-number metadata extracted from a single compiled {@code .class} file.
     *
     * @since 1.13.0
     */
    static final class ClassLineInfo {
        /** The 1-based start line of the class or primary constructor declaration. */
        final int classStartLine

        /** Map of member names (field names and method names) to their 1-based start lines. */
        final Map<String, Integer> memberLines

        /**
         * Creates a new immutable {@code ClassLineInfo} instance.
         *
         * @param classStartLine The 1-based start line of the class declaration.
         * @param memberLines    Map of member names to 1-based source line numbers.
         */
        ClassLineInfo(int classStartLine, Map<String, Integer> memberLines) {
            this.classStartLine = classStartLine
            this.memberLines = Collections.unmodifiableMap(new LinkedHashMap<>(memberLines))
        }

        /**
         * Resolves the 1-based bytecode start line for a field or getter method matching {@code memberName}.
         *
         * @param memberName The persistent attribute, field, or method name.
         * @return The 1-based start line if found in bytecode debug metadata, or {@code null} otherwise.
         */
        Integer findMemberLine(String memberName) {
            if (!memberName) {
                return null
            }
            if (memberLines.containsKey(memberName)) {
                return memberLines.get(memberName)
            }
            String capitalized = memberName.length() > 1
                ? memberName.substring(0, 1).toUpperCase(Locale.ROOT) + memberName.substring(1)
                : memberName.toUpperCase(Locale.ROOT)
            return memberLines.get("get${capitalized}".toString()) ?: memberLines.get("is${capitalized}".toString())
        }
    }

    /**
     * Immutable 1-based source region coordinates ({@code startLine}, {@code startColumn}, {@code endColumn})
     * used to populate SARIF {@code physicalLocation.region}.
     *
     * @since 1.13.0
     */
    static final class SourceRegion {
        /** 1-based start line number. */
        final int startLine

        /** 1-based start column number (first non-whitespace character, or {@code 1}). */
        final int startColumn

        /** 1-based exclusive end column number (or {@code null} when resolved solely from bytecode). */
        final Integer endColumn

        /**
         * Creates a new immutable {@code SourceRegion}.
         *
         * @param startLine   1-based start line number.
         * @param startColumn 1-based start column number.
         * @param endColumn   Optional 1-based exclusive end column number.
         */
        SourceRegion(int startLine, int startColumn, Integer endColumn) {
            this.startLine = Math.max(1, startLine)
            this.startColumn = Math.max(1, startColumn)
            this.endColumn = endColumn
        }
    }

    private static class LineNumberClassVisitor extends ClassVisitor {
        String className
        int earliestLine = Integer.MAX_VALUE
        int initLine = -1
        final Map<String, Integer> memberLines = new LinkedHashMap<>()

        LineNumberClassVisitor() {
            super(Opcodes.ASM9)
        }

        @Override
        void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            this.className = name ? name.replace('/', '.') : null
            super.visit(version, access, name, signature, superName, interfaces)
        }

        @Override
        MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
            boolean isInit = (name == '<init>')
            return new MethodVisitor(Opcodes.ASM9) {
                int firstMethodLine = -1
                int currentLine = -1

                @Override
                void visitLineNumber(int line, Label start) {
                    if (line > 0) {
                        currentLine = line
                        if (firstMethodLine < 0) {
                            firstMethodLine = line
                            if (!isInit && !memberLines.containsKey(name)) {
                                memberLines.put(name, line)
                            }
                        }
                        if (isInit && initLine < 0) {
                            initLine = line
                        }
                        if (line < earliestLine) {
                            earliestLine = line
                        }
                    }
                }

                @Override
                void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDesc) {
                    if (isInit && opcode == Opcodes.PUTFIELD && currentLine > 0 && !memberLines.containsKey(fieldName)) {
                        memberLines.put(fieldName, currentLine)
                    }
                }
            }
        }

        ClassLineInfo build() {
            int resolvedClassLine = initLine > 0 ? initLine : (earliestLine < Integer.MAX_VALUE ? earliestLine : 1)
            return new ClassLineInfo(resolvedClassLine, memberLines)
        }
    }

}
