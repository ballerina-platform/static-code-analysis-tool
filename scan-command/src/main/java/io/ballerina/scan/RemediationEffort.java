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

/**
 * {@code RemediationEffort} is the class of effort a typical fix of an issue of a rule takes, for someone who knows the
 * code. Platforms convert it to their own measure, such as the minutes of a SonarQube remediation.
 *
 * @since 0.15.0
 */
public enum RemediationEffort {
    /**
     * Delete or change one token or value.
     */
    TRIVIAL("5min"),
    /**
     * Rewrite one expression or statement, or change one configuration field.
     */
    EASY("10min"),
    /**
     * Change a function or its signature and its callers, or add validation.
     */
    MEDIUM("20min"),
    /**
     * Restructure a class or a flow, or add state such as a stored initialization vector.
     */
    MAJOR("1h"),
    /**
     * Change code across modules, or migrate data or secrets.
     */
    HIGH("3h"),
    /**
     * Redesign.
     */
    COMPLEX("1d");

    private final String duration;

    RemediationEffort(String duration) {
        this.duration = duration;
    }

    /**
     * Returns the effort as a duration, such as {@code 5min} or {@code 1h}, in the form of a SonarQube remediation.
     *
     * @return the duration of the effort
     */
    public String duration() {
        return duration;
    }
}
