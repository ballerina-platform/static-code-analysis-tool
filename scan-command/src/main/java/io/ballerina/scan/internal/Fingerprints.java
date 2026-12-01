/*
 *  Copyright (c) 2026, WSO2 LLC. (https://www.wso2.com).
 *
 *  WSO2 LLC. licenses this file to you under the Apache License,
 *  Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing,
 *  software distributed under the License is distributed on an
 *  "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *  KIND, either express or implied. See the License for the
 *  specific language governing permissions and limitations
 *  under the License.
 */

package io.ballerina.scan.internal;

import io.ballerina.compiler.syntax.tree.Node;
import io.ballerina.compiler.syntax.tree.NonTerminalNode;
import io.ballerina.compiler.syntax.tree.SyntaxTree;
import io.ballerina.compiler.syntax.tree.Token;
import io.ballerina.projects.Document;
import io.ballerina.projects.Module;
import io.ballerina.projects.ModuleId;
import io.ballerina.projects.Package;
import io.ballerina.projects.Project;
import io.ballerina.scan.Issue;
import io.ballerina.scan.utils.ScanUtils;
import io.ballerina.tools.text.TextDocument;
import io.ballerina.tools.text.TextDocuments;
import io.ballerina.tools.text.TextLine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Computes the {@code ballerinaScanHash/v1} fingerprint of every issue of a package.
 *
 * <p>The fingerprint hashes the rule ID, the package, the path of the file relative to the package root and the text
 * of the tokens on the first flagged line, so that it stays the same when lines are added above the issue, the line is
 * re-indented or a comment is added to it. Issues with the same hash are numbered in the order of their position in
 * the file, and the number is written after the hash, so that every fingerprint of a scan is unique.
 *
 * @since 0.15.0
 */
final class Fingerprints {
    private static final String VERSION = "1";
    private static final String SEPARATOR = "\u001F";
    private static final int HASH_BYTES = 16;
    private static final char BYTE_ORDER_MARK = '﻿';

    private Fingerprints() {
    }

    /**
     * Computes the fingerprint of each issue of a package and records it on the issue. Every issue is numbered among
     * the issues with the same hash, suppressed or not, so this runs before rule selection and suppressions.
     *
     * @param project the package or single file the issues were reported in
     * @param issues  every issue the analyzers reported
     */
    static void assign(Project project, List<Issue> issues) {
        String packageName = packageName(project);
        Path root = project.sourceRoot().toAbsolutePath().normalize();
        Map<String, Document> documents = documentsByPath(project.currentPackage());
        Map<String, SourceFile> sourceFiles = new HashMap<>();

        Map<String, List<IssueImpl>> issuesByHash = new LinkedHashMap<>();
        for (Issue issue : issues) {
            if (!(issue instanceof IssueImpl issueImpl)) {
                continue;
            }
            SourceFile sourceFile = sourceFiles.computeIfAbsent(issueImpl.filePath(),
                    path -> SourceFile.of(documents.get(path), path));
            int line = issueImpl.location().lineRange().startLine().line();
            String filePath = packagePath(root, issueImpl.filePath(), issueImpl.location().lineRange().fileName());
            String hash = hash(issueImpl.rule().id(), packageName, filePath, sourceFile.lineTokens(line));
            issuesByHash.computeIfAbsent(hash, key -> new ArrayList<>()).add(issueImpl);
        }

        // Ordered by line and column, as a location built without offsets has a zero offset and length. The sort is
        // stable, so issues at the same position keep the order the analyzers reported them in
        Comparator<IssueImpl> byPosition = Comparator
                .comparingInt((IssueImpl issue) -> issue.location().lineRange().startLine().line())
                .thenComparingInt(issue -> issue.location().lineRange().startLine().offset())
                .thenComparingInt(issue -> issue.location().lineRange().endLine().line())
                .thenComparingInt(issue -> issue.location().lineRange().endLine().offset());
        issuesByHash.forEach((hash, sameHash) -> {
            sameHash.sort(byPosition);
            for (int i = 0; i < sameHash.size(); i++) {
                sameHash.get(i).setFinding(new Finding(hash, i + 1));
            }
        });
    }

    /**
     * Returns the hash of the inputs of a fingerprint: the first 32 hexadecimal digits of their SHA-256 hash.
     *
     * @param ruleId      the ID of the rule
     * @param packageName the organization and name of the package
     * @param filePath    the path of the file relative to the package root, with {@code /} separators
     * @param lineTokens  the text of the tokens on the first flagged line, joined with a space
     * @return the hash, in lowercase
     */
    static String hash(String ruleId, String packageName, String filePath, String lineTokens) {
        String input = String.join(SEPARATOR, VERSION, ruleId, packageName, filePath, lineTokens);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, HASH_BYTES);
        } catch (NoSuchAlgorithmException ex) {
            // Every Java platform is required to support SHA-256
            throw new IllegalStateException(ex);
        }
    }

    /**
     * Returns the organization and name of a package, such as {@code myorg/orders}, as a fingerprint names it.
     */
    static String packageName(Project project) {
        Package currentPackage = project.currentPackage();
        return currentPackage.packageOrg().value() + "/" + currentPackage.packageName().value();
    }

    private static Map<String, Document> documentsByPath(Package currentPackage) {
        Map<String, Document> documents = new HashMap<>();
        Set<String> ambiguousPaths = new HashSet<>();
        for (ModuleId moduleId : currentPackage.moduleIds()) {
            Module module = currentPackage.module(moduleId);
            module.documentIds().forEach(id -> addDocument(documents, ambiguousPaths, module.document(id)));
            module.testDocumentIds().forEach(id -> addDocument(documents, ambiguousPaths, module.document(id)));
        }
        return documents;
    }

    /**
     * Adds a document by the path its issues report. A document with no path on disk reports only its name, which
     * documents of other modules can share, so a name held by several documents is left out instead of picking one.
     */
    private static void addDocument(Map<String, Document> documents, Set<String> ambiguousPaths, Document document) {
        String path = ScanUtils.getReportFilePath(document);
        if (!ambiguousPaths.contains(path) && documents.putIfAbsent(path, document) != null) {
            documents.remove(path);
            ambiguousPaths.add(path);
        }
    }

    /**
     * Returns the path of a file relative to the package root, with {@code /} separators, so that a package scanned
     * alone and in a workspace gets the same fingerprints.
     *
     * @param root     the absolute, normalized package root
     * @param filePath the path of the file, as issues report it
     * @param fallback the name to use for a file outside the root, such as a single file, whose root is the file itself
     * @return the relative path, or the fallback
     */
    static String packagePath(Path root, String filePath, String fallback) {
        try {
            Path path = Paths.get(filePath);
            String relativePath = path.isAbsolute() ? ScanUtils.toRelativePath(root, path) : null;
            return relativePath == null || relativePath.isEmpty() ? fallback : relativePath;
        } catch (InvalidPathException ex) {
            // A document with no path on disk is identified by its name
            return fallback;
        }
    }

    /**
     * The tokens and lines of a source file.
     */
    private static final class SourceFile {
        private final TextDocument textDocument;
        private final int lineCount;
        // Sorted by position; tokens never overlap, so their end offsets are sorted too
        private final List<Token> tokens;

        private SourceFile(SyntaxTree syntaxTree) {
            this.textDocument = syntaxTree.textDocument();
            this.lineCount = textDocument.textLines().size();
            this.tokens = tokens(syntaxTree.rootNode());
        }

        /**
         * Returns the source of a document, parsing the file when the issue is in a file on disk that the package does
         * not hold. Any other file is empty, as a bare name would be read from the working directory.
         */
        static SourceFile of(Document document, String filePath) {
            if (document != null) {
                return new SourceFile(document.syntaxTree());
            }
            String content = "";
            try {
                Path path = Path.of(filePath);
                if (path.isAbsolute()) {
                    content = Files.readString(path, StandardCharsets.UTF_8);
                }
            } catch (IOException | InvalidPathException ex) {
                content = "";
            }
            return new SourceFile(SyntaxTree.from(TextDocuments.from(content)));
        }

        private static List<Token> tokens(Node root) {
            List<Token> tokens = new ArrayList<>();
            // Walked without recursion, so that a deeply nested expression cannot overflow the stack
            Deque<Node> pending = new ArrayDeque<>();
            pending.push(root);
            while (!pending.isEmpty()) {
                Node node = pending.pop();
                if (node instanceof Token token) {
                    if (!token.isMissing() && !token.text().isEmpty()) {
                        tokens.add(token);
                    }
                } else if (node instanceof NonTerminalNode nonTerminal) {
                    nonTerminal.children().forEach(pending::push);
                }
            }
            tokens.sort(Comparator.comparingInt(token -> token.textRange().startOffset()));
            return tokens;
        }

        /**
         * Returns the text of the tokens on a line, without their minutiae, joined with one space. A token that spans
         * several lines is included in full when any of its lines is the given line.
         */
        String lineTokens(int lineNumber) {
            TextLine line = line(lineNumber);
            if (line == null) {
                return "";
            }
            StringJoiner text = new StringJoiner(" ");
            tokensOn(line).forEach(token -> text.add(token.text().replace("\r\n", "\n")));
            return stripByteOrderMark(text.toString());
        }

        private TextLine line(int lineNumber) {
            return lineNumber >= 0 && lineNumber < lineCount ? textDocument.line(lineNumber) : null;
        }

        private List<Token> tokensOn(TextLine line) {
            int lineStart = line.startOffset();
            int lineEnd = line.endOffsetWithNewLines();
            List<Token> lineTokens = new ArrayList<>();
            for (int i = firstTokenEndingAfter(lineStart); i < tokens.size(); i++) {
                Token token = tokens.get(i);
                if (token.textRange().startOffset() >= lineEnd) {
                    break;
                }
                lineTokens.add(token);
            }
            return lineTokens;
        }

        private int firstTokenEndingAfter(int offset) {
            int low = 0;
            int high = tokens.size();
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (tokens.get(middle).textRange().endOffset() > offset) {
                    high = middle;
                } else {
                    low = middle + 1;
                }
            }
            return low;
        }

        private static String stripByteOrderMark(String text) {
            return !text.isEmpty() && text.charAt(0) == BYTE_ORDER_MARK ? text.substring(1) : text;
        }
    }
}
