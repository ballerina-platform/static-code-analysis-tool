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

import java.util.Objects;

/**
 * {@code CodeExample} is a block of Ballerina code that shows an issue of a rule, or a solution to it, with an optional
 * plain-text description shown before the code.
 *
 * @since 0.15.0
 */
public final class CodeExample {
    private final String description;
    private final String code;

    /**
     * Creates a code example.
     *
     * @param description the description shown before the code, or {@code null}
     * @param code        the Ballerina code
     */
    public CodeExample(String description, String code) {
        this.description = description;
        this.code = Objects.requireNonNull(code, "code");
    }

    /**
     * Returns the description shown before the code.
     *
     * @return the description, or {@code null} when the example has none
     */
    public String description() {
        return description;
    }

    /**
     * Returns the Ballerina code of the example.
     *
     * @return the code
     */
    public String code() {
        return code;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CodeExample example && Objects.equals(description, example.description)
                && code.equals(example.code);
    }

    @Override
    public int hashCode() {
        return Objects.hash(description, code);
    }
}
