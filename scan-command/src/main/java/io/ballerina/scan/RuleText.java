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

package io.ballerina.scan;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * {@code RuleText} is the {@link Rule#message()} or the {@link Rule#hintText()} of a rule, which each issue of the rule
 * fills in.
 * <ul>
 *     <li>A fixed text is used as it is for every issue. Braces in it are never placeholders.</li>
 *     <li>A template has a placeholder <code>{0}</code> to <code>{n-1}</code> for each of its {@code n} parameters,
 *     filled in with the values that the analyzer gives an issue by name through
 *     {@link IssueDetails.Builder#argument(String, String)}. <code>{{</code> and <code>}}</code> stand for literal
 *     braces. Its default is the text of an issue whose values cannot fill the template.</li>
 * </ul>
 * A value fills a template only when it can be quoted: when it is not blank, has at most 60 characters, is on one line
 * and holds no backtick. Unlike {@link java.text.MessageFormat}, a single quote is an ordinary character.
 *
 * @since 0.15.0
 */
public final class RuleText {
    /**
     * The longest value that fills a template.
     */
    public static final int MAX_VALUE_LENGTH = 60;
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\d+}");

    private final String text;
    private final String template;
    private final List<String> parameters;
    // The template split at its placeholders: literal text, then the index of a parameter, and so on
    private final transient List<Object> parts;

    private RuleText(String text, String template, List<String> parameters, List<Object> parts) {
        this.text = text;
        this.template = template;
        this.parameters = parameters;
        this.parts = parts;
    }

    /**
     * Returns a fixed text, which every issue of the rule uses as it is.
     *
     * @param text the text
     * @return the fixed text
     * @throws IllegalArgumentException if the text is blank
     */
    public static RuleText fixed(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("the text is empty");
        }
        return new RuleText(text, null, List.of(), List.of());
    }

    /**
     * Returns a template.
     *
     * @param template    the template, with a placeholder such as <code>{0}</code> for the parameter at each index
     * @param parameters  the names of the parameters, which say what value the analyzer gives for each placeholder
     * @param defaultText the text of an issue whose values cannot fill the template, without placeholders
     * @return the template
     * @throws IllegalArgumentException if the template or the default is blank, the default has a placeholder, a
     *                                  parameter name is blank or repeated, a brace is not part of a placeholder or
     *                                  an escape, a placeholder has no parameter, or a parameter has no placeholder
     */
    public static RuleText template(String template, List<String> parameters, String defaultText) {
        if (template == null || template.isBlank()) {
            throw new IllegalArgumentException("the template is empty");
        }
        if (defaultText == null || defaultText.isBlank()) {
            throw new IllegalArgumentException("the template has no default");
        }
        if (PLACEHOLDER.matcher(defaultText).find()) {
            throw new IllegalArgumentException("the default has a placeholder, but it is used when the values "
                    + "cannot fill the template");
        }
        List<String> names = List.copyOf(Objects.requireNonNull(parameters, "parameters"));
        Set<String> seen = new HashSet<>();
        for (String name : names) {
            if (name.isBlank() || !seen.add(name)) {
                throw new IllegalArgumentException("the parameter name '" + name + "' is "
                        + (name.isBlank() ? "empty" : "repeated"));
            }
        }
        return new RuleText(defaultText, template, names, parse(template, names.size()));
    }

    private static List<Object> parse(String template, int parameterCount) {
        List<Object> parts = new ArrayList<>();
        BitSet used = new BitSet(parameterCount);
        StringBuilder literal = new StringBuilder();
        int index = 0;
        while (index < template.length()) {
            char character = template.charAt(index);
            if ((character == '{' || character == '}') && index + 1 < template.length()
                    && template.charAt(index + 1) == character) {
                literal.append(character);
                index += 2;
                continue;
            }
            if (character == '}') {
                throw new IllegalArgumentException("the '}' at index " + index + " does not close a placeholder; "
                        + "write '}}' for a literal brace");
            }
            if (character != '{') {
                literal.append(character);
                index++;
                continue;
            }
            int end = template.indexOf('}', index);
            String placeholder = end < 0 ? "" : template.substring(index + 1, end);
            if (placeholder.isEmpty() || !placeholder.chars().allMatch(digit -> digit >= '0' && digit <= '9')) {
                throw new IllegalArgumentException("the '{' at index " + index + " does not start a placeholder "
                        + "such as {0}; write '{{' for a literal brace");
            }
            int parameter = placeholder.length() > 9 ? Integer.MAX_VALUE : Integer.parseInt(placeholder);
            if (parameter >= parameterCount) {
                throw new IllegalArgumentException("the placeholder {" + placeholder + "} has no parameter, as "
                        + (parameterCount == 1 ? "1 parameter is" : parameterCount + " parameters are") + " declared");
            }
            used.set(parameter);
            if (!literal.isEmpty()) {
                parts.add(literal.toString());
                literal.setLength(0);
            }
            parts.add(parameter);
            index = end + 1;
        }
        if (!literal.isEmpty()) {
            parts.add(literal.toString());
        }
        int unused = used.nextClearBit(0);
        if (unused < parameterCount) {
            throw new IllegalArgumentException("the parameter at index " + unused + " has no placeholder {"
                    + unused + "}");
        }
        return List.copyOf(parts);
    }

    /**
     * Returns whether the text is a template.
     *
     * @return {@code true} for a template, and {@code false} for a fixed text
     */
    public boolean isTemplate() {
        return template != null;
    }

    /**
     * Returns the text that an issue uses when it gives no values: the fixed text, or the default of a template.
     *
     * @return the fixed text or the default
     */
    public String text() {
        return text;
    }

    /**
     * Returns the template as written, with its placeholders.
     *
     * @return the template, or {@code null} for a fixed text
     */
    public String template() {
        return template;
    }

    /**
     * Returns the names of the parameters of a template.
     *
     * @return the parameter names, or an empty list for a fixed text
     */
    public List<String> parameters() {
        return List.copyOf(parameters);
    }

    /**
     * Returns the text of an issue. A fixed text is returned as it is. A template is filled in with the values of
     * its parameters, when each has a value that can be quoted, and is its default otherwise. Values of other names
     * are ignored.
     *
     * @param values the values of the issue, by parameter name
     * @return the text of the issue
     */
    public String format(Map<String, String> values) {
        if (!isTemplate() || values == null) {
            return text;
        }
        StringBuilder filled = new StringBuilder();
        for (Object part : parts) {
            if (part instanceof Integer parameter) {
                String value = values.get(parameters.get(parameter));
                if (!canQuote(value)) {
                    return text;
                }
                filled.append(value);
            } else {
                filled.append(part);
            }
        }
        return filled.toString();
    }

    /**
     * Returns whether a value can fill a template: it is not blank, has at most {@value #MAX_VALUE_LENGTH}
     * characters, is on one line and holds no backtick.
     *
     * @param value the value
     * @return {@code true} if the value can fill a template
     */
    public static boolean canQuote(String value) {
        return value != null && !value.isBlank() && value.length() <= MAX_VALUE_LENGTH
                && value.chars().noneMatch(character -> character == '`' || character == '\n' || character == '\r');
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RuleText ruleText && text.equals(ruleText.text)
                && Objects.equals(template, ruleText.template) && parameters.equals(ruleText.parameters);
    }

    @Override
    public int hashCode() {
        return Objects.hash(text, template, parameters);
    }

    @Override
    public String toString() {
        return isTemplate() ? "RuleText[template=" + template + ", parameters=" + parameters + ", default=" + text
                + "]" : "RuleText[" + text + "]";
    }
}
