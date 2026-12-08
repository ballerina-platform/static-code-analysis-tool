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

/**
 * {@code RuleHelp} builds the help of a rule from its separate fields: why it is an issue, the exceptions, how to fix
 * it, and the code examples. The text fields of a rule are plain text in which inline code is in backticks, which is
 * also valid Markdown, so only the structure differs between the two forms.
 *
 * @since 0.15.0
 */
final class RuleHelp {
    static final String WHY_HEADING = "Why is this an issue?";
    static final String EXCEPTIONS_HEADING = "Exceptions";
    static final String HOW_TO_FIX_HEADING = "How to fix it";
    static final String NONCOMPLIANT_HEADING = "Noncompliant code example";
    static final String COMPLIANT_HEADING = "Compliant solution";
    private static final String CODE_FENCE = "```";
    private static final String LANGUAGE = "ballerina";

    private RuleHelp() {
    }

    /**
     * Returns the full description of a rule: its description, followed by its full description when it has one.
     *
     * @param rule the rule
     * @return the full description
     */
    static String fullDescription(Rule rule) {
        String details = rule.details();
        return details == null || details.equals(rule.description()) ? rule.description()
                : rule.description() + "\n\n" + details;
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

    private static String build(Rule rule, boolean markdown) {
        StringBuilder help = new StringBuilder();
        heading(help, markdown, 2, WHY_HEADING);
        paragraph(help, rule.details() != null ? rule.details() : rule.description());

        List<String> exceptions = rule.exceptions();
        if (exceptions != null && !exceptions.isEmpty()) {
            heading(help, markdown, 2, EXCEPTIONS_HEADING);
            for (String exception : exceptions) {
                help.append("- ").append(exception).append('\n');
            }
            help.append('\n');
        }

        RuleExamples examples = rule.examples();
        boolean hasExamples = examples != null && !examples.isEmpty();
        if (rule.hint() != null || hasExamples) {
            heading(help, markdown, 2, HOW_TO_FIX_HEADING);
            if (rule.hint() != null) {
                paragraph(help, rule.hint());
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
                paragraph(help, example.description());
            }
            String code = example.code().stripTrailing();
            if (markdown) {
                help.append(CODE_FENCE).append(LANGUAGE).append('\n').append(code).append('\n').append(CODE_FENCE);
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

    private static void paragraph(StringBuilder help, String text) {
        help.append(text).append("\n\n");
    }
}
