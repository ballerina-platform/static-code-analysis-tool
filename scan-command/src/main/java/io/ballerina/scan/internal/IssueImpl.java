/*
 *  Copyright (c) 2024, WSO2 LLC. (https://www.wso2.com).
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

import io.ballerina.scan.Issue;
import io.ballerina.scan.IssueDetails;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleText;
import io.ballerina.scan.Source;
import io.ballerina.tools.diagnostics.Location;
import io.ballerina.tools.text.LineRange;
import io.ballerina.tools.text.TextDocument;
import io.ballerina.tools.text.TextRange;
import org.wso2.ballerinalang.compiler.diagnostic.BLangDiagnosticLocation;

import java.util.Map;
import java.util.Optional;

import static io.ballerina.scan.utils.Constants.FINGERPRINT_KEY;

/**
 * Represents the implementation of the {@link Issue} interface.
 *
 * @since 0.1.0
 * */
public class IssueImpl implements Issue {
    private final BLangDiagnosticLocation location;
    private final RuleImpl rule;
    private final Source source;
    private final String fileName;
    private final String filePath;
    // Transient, so the JSON results do not serialize the whole source of the file
    private final transient TextDocument textDocument;
    private final String message;
    private final String hint;
    // Transient, so that the JSON report writes it in its own form instead of serializing it
    private transient Finding finding;

    IssueImpl(Location location,
              Rule rule,
              Source source,
              String fileName,
              String filePath) {
        this(location, rule, source, fileName, filePath, null, null);
    }

    IssueImpl(Location location,
              Rule rule,
              Source source,
              String fileName,
              String filePath,
              TextDocument textDocument,
              IssueDetails details) {
        LineRange lineRange = location.lineRange();
        TextRange textRange = location.textRange();
        this.location = new BLangDiagnosticLocation(lineRange.fileName(), lineRange.startLine().line(),
                lineRange.endLine().line(), lineRange.startLine().offset(), lineRange.endLine().offset(),
                textRange.startOffset(), textRange.length());
        this.rule = RuleImpl.of(rule);
        this.source = source;
        this.fileName = fileName;
        this.filePath = filePath;
        this.textDocument = textDocument;
        Map<String, String> arguments = details != null ? details.arguments() : Map.of();
        RuleText ruleMessage = this.rule.message();
        RuleText ruleHint = this.rule.hintText();
        this.message = details != null && details.message() != null ? details.message()
                : ruleMessage != null ? ruleMessage.format(arguments) : this.rule.description();
        this.hint = details != null && details.hint() != null ? details.hint()
                : ruleHint != null ? ruleHint.format(arguments) : null;
    }

    /**
     * Returns the text that the reports give for an issue: its message, then its hint, after a space. A period ends
     * the message when the hint follows it and it has no closing punctuation.
     *
     * @param issue the issue
     * @return the message and the hint of the issue, or the message alone when it has no hint
     */
    public static String text(Issue issue) {
        String message = issue.message().strip();
        String hint = issue.hint();
        if (hint == null || hint.isBlank()) {
            return message;
        }
        boolean isClosed = message.endsWith(".") || message.endsWith("!") || message.endsWith("?");
        return message + (isClosed ? " " : ". ") + hint.strip();
    }

    @Override
    public Location location() {
        return location;
    }

    @Override
    public Rule rule() {
        return rule;
    }

    @Override
    public Source source() {
        return source;
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public String hint() {
        return hint;
    }

    public String filePath() {
        return filePath;
    }

    public String fileName() {
        return fileName;
    }

    /**
     * Returns the source the issue was reported in, as the compiler analyzed it.
     *
     * @return the source of the reported document, or empty when the issue was not reported against a document
     * @since 0.11.1
     */
    public Optional<TextDocument> textDocument() {
        return Optional.ofNullable(textDocument);
    }

    @Override
    public Map<String, String> partialFingerprints() {
        return finding == null ? Map.of() : Map.of(FINGERPRINT_KEY, finding.fingerprint());
    }

    Finding finding() {
        return finding;
    }

    void setFinding(Finding finding) {
        this.finding = finding;
    }
}
