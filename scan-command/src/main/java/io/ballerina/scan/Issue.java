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

package io.ballerina.scan;

import io.ballerina.tools.diagnostics.Location;

import java.util.Map;

/**
 * {@code Issue} represents a rule violation reported during static code analysis.
 *
 * @since 0.1.0
 */
public interface Issue {
    /**
     * Returns the {@link Location} of the reported issue.
     *
     * @return location of the reported issue
     */
    Location location();

    /**
     * Returns the {@link Rule} associated with the reported issue.
     *
     * @return rule associated with the reported issue
     */
    Rule rule();

    /**
     * Returns the {@link Source} of the reported issue.
     *
     * @return source of the reported issue
     */
    Source source();

    /**
     * Returns the partial fingerprints of the issue, keyed by a versioned name such as
     * {@code ballerinaScanHash/v1}, as written to the {@code partialFingerprints} of a SARIF result, so that a platform
     * can track the issue across scans. A {@code ballerinaScanHash/v1} value is a hash followed by an occurrence
     * number, such as {@code :1}. The hash stays the same when lines are added above the issue, the line is
     * re-indented or a comment is added to it. The number counts the identical issues before it in the file, so it
     * changes when such an issue is added or removed above it.
     *
     * @return an unmodifiable map of the partial fingerprints, which is empty when none was computed
     * @since 1.0.0
     */
    default Map<String, String> partialFingerprints() {
        return Map.of();
    }

    /**
     * Returns what is wrong at the spot of the issue: the message the analyzer gave this issue through
     * {@link IssueDetails}, or the {@link Rule#message()} of its rule, or the {@link Rule#description()} of its rule
     * when it has no message or a blank one.
     *
     * @return message of the issue
     * @since 1.0.0
     */
    default String message() {
        String message = rule().message();
        return message != null && !message.isBlank() ? message : rule().description();
    }

    /**
     * Returns a short instruction on how to fix the issue: the hint the analyzer gave this issue through
     * {@link IssueDetails}, or the {@link Rule#hint()} of its rule. The reports give the message and the hint of an
     * issue as one text.
     *
     * @return hint of the issue, or {@code null} when neither the issue nor its rule has one that is not blank
     * @since 1.0.0
     */
    default String hint() {
        String hint = rule().hint();
        return hint != null && !hint.isBlank() ? hint : null;
    }
}
