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

package io.ballerina.scan.utils;

import io.ballerina.scan.CodeExample;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleExamples;

import java.util.List;
import java.util.regex.Pattern;

/**
 * {@code RuleHelp} builds the help of a rule from its separate fields: why it is an issue, the exceptions, how to fix
 * it, and the code examples. The text fields of a rule are plain text in which inline code is in backticks. The
 * Markdown form keeps the code spans and escapes the other characters that Markdown or HTML would interpret, as the
 * rules of analyzers are written as plain text.
 *
 * @since 1.0.0
 */
final class RuleHelp {
    static final String WHY_HEADING = "Why is this an issue?";
    static final String EXCEPTIONS_HEADING = "Exceptions";
    static final String HOW_TO_FIX_HEADING = "How to fix it";
    static final String NONCOMPLIANT_HEADING = "Noncompliant code example";
    static final String COMPLIANT_HEADING = "Compliant solution";
    private static final int MIN_FENCE_LENGTH = 3;
    // Characters that start emphasis, links, HTML, strikethrough or table cells anywhere in a line
    private static final String MARKDOWN_SPECIAL = "\\*_[]<>~!|";
    // Characters that start a heading, a list item or a setext underline at the start of a line
    private static final String LINE_START_SPECIAL = "#-+=";
    private static final Pattern ENTITY =
            Pattern.compile("&(?:#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[A-Za-z][A-Za-z0-9]*);");
    private static final String LANGUAGE = "ballerina";

    private RuleHelp() {
    }

    /**
     * Returns the full description that a rule authors, without its description, which is the short description.
     *
     * @param rule the rule
     * @return the full description, or {@code null} when the rule has none of its own
     */
    static String fullDescription(Rule rule) {
        String details = rule.details();
        return details == null || details.equals(rule.description()) ? null : details;
    }

    /**
     * Returns the help of a rule in Markdown, with a heading for each section.
     *
     * @param rule the rule
     * @return the help in Markdown
     */
    static String markdown(Rule rule) {
        return build(rule, true);
    }

    /**
     * Returns the help of a rule in plain text, with each heading on a line of its own.
     *
     * @param rule the rule
     * @return the help in plain text
     */
    static String text(Rule rule) {
        return build(rule, false);
    }

    /**
     * Returns the full description that a rule authors in Markdown.
     *
     * @param rule the rule
     * @return the full description in Markdown, or {@code null} when the rule has none of its own
     */
    static String fullDescriptionMarkdown(Rule rule) {
        String fullDescription = fullDescription(rule);
        return fullDescription == null ? null : escape(fullDescription);
    }

    private static String build(Rule rule, boolean markdown) {
        StringBuilder help = new StringBuilder();
        heading(help, markdown, 2, WHY_HEADING);
        paragraph(help, markdown, rule.details() != null ? rule.details() : rule.description());

        List<String> exceptions = rule.exceptions();
        if (exceptions != null && !exceptions.isEmpty()) {
            heading(help, markdown, 2, EXCEPTIONS_HEADING);
            for (String exception : exceptions) {
                help.append("- ").append(markdown ? escape(exception) : exception).append('\n');
            }
            help.append('\n');
        }

        RuleExamples examples = rule.examples();
        boolean hasExamples = examples != null && !examples.isEmpty();
        if (rule.hint() != null || hasExamples) {
            heading(help, markdown, 2, HOW_TO_FIX_HEADING);
            if (rule.hint() != null) {
                paragraph(help, markdown, rule.hint());
            }
            if (hasExamples) {
                examples(help, markdown, NONCOMPLIANT_HEADING, examples.noncompliant());
                examples(help, markdown, COMPLIANT_HEADING, examples.compliant());
            }
        }
        return help.toString().stripTrailing();
    }

    private static void examples(StringBuilder help, boolean markdown, String heading, List<CodeExample> examples) {
        if (examples.isEmpty()) {
            return;
        }
        heading(help, markdown, 3, heading);
        for (CodeExample example : examples) {
            if (example.description() != null) {
                paragraph(help, markdown, example.description());
            }
            String code = example.code().stripTrailing();
            if (markdown) {
                // A fence ends at a run of at least as many backticks, so it must be longer than any run in the code
                String fence = "`".repeat(Math.max(MIN_FENCE_LENGTH, longestBacktickRun(code) + 1));
                help.append(fence).append(LANGUAGE).append('\n').append(code).append('\n').append(fence);
            } else {
                help.append(code);
            }
            help.append("\n\n");
        }
    }

    private static void heading(StringBuilder help, boolean markdown, int level, String heading) {
        if (markdown) {
            help.append("#".repeat(level)).append(' ');
        }
        help.append(heading).append("\n\n");
    }

    private static void paragraph(StringBuilder help, boolean markdown, String text) {
        help.append(markdown ? escape(text) : text).append("\n\n");
    }

    /**
     * Returns plain text as Markdown that reads the same: its code spans are kept, and the characters that start
     * emphasis, links, HTML, entities, strikethrough or tables are escaped, as are a backtick that opens no code span
     * and a heading, list or setext marker at the start of a line. Leading spaces are kept, so a line indented by four
     * spaces still reads as code.
     *
     * @param text the plain text, with inline code in backticks
     * @return the text in Markdown
     */
    static String escape(String text) {
        StringBuilder markdown = new StringBuilder();
        boolean lineStart = true;
        int index = 0;
        while (index < text.length()) {
            char character = text.charAt(index);
            if (character == '`') {
                int run = backtickRun(text, index);
                int close = closingRun(text, index + run, run);
                if (close >= 0) {
                    markdown.append(text, index, close + run);
                    index = close + run;
                } else {
                    markdown.append("\\`".repeat(run));
                    index += run;
                }
                lineStart = false;
                continue;
            }
            if (lineStart && Character.isDigit(character)) {
                // An ordered list item starts with digits followed by '.' or ')'
                int end = index;
                while (end < text.length() && Character.isDigit(text.charAt(end))) {
                    end++;
                }
                markdown.append(text, index, end);
                if (end < text.length() && (text.charAt(end) == '.' || text.charAt(end) == ')')) {
                    markdown.append('\\');
                }
                index = end;
                lineStart = false;
                continue;
            }
            // Escaping an '&' that starts no entity would cut an autolink such as one with a query
            boolean isEntity = character == '&' && ENTITY.matcher(text).region(index, text.length()).lookingAt();
            if (MARKDOWN_SPECIAL.indexOf(character) >= 0 || isEntity
                    || lineStart && LINE_START_SPECIAL.indexOf(character) >= 0) {
                markdown.append('\\');
            }
            markdown.append(character);
            lineStart = character == '\n' || lineStart && character == ' ';
            index++;
        }
        return markdown.toString();
    }

    private static int backtickRun(String text, int start) {
        int end = start;
        while (end < text.length() && text.charAt(end) == '`') {
            end++;
        }
        return end - start;
    }

    // Returns the start of the next run of exactly the given number of backticks in the same paragraph, or -1
    private static int closingRun(String text, int from, int run) {
        int paragraphEnd = text.indexOf("\n\n", from);
        int end = paragraphEnd < 0 ? text.length() : paragraphEnd;
        int index = from;
        while (index < end) {
            if (text.charAt(index) != '`') {
                index++;
                continue;
            }
            int length = backtickRun(text, index);
            if (length == run) {
                return index;
            }
            index += length;
        }
        return -1;
    }

    private static int longestBacktickRun(String code) {
        int longest = 0;
        int index = 0;
        while (index < code.length()) {
            if (code.charAt(index) == '`') {
                int run = backtickRun(code, index);
                longest = Math.max(longest, run);
                index += run;
            } else {
                index++;
            }
        }
        return longest;
    }
}
