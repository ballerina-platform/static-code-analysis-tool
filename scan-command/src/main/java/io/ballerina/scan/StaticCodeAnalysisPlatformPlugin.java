/*
 * Copyright (c) 2024, WSO2 LLC. (http://www.wso2.org) All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package io.ballerina.scan;

import java.util.List;

/**
 * {@code StaticCodeAnalysisPlatformPlugin} Represents the interface to extend to report issues for a specific platform.
 *
 * @since 0.1.0
 */
public interface StaticCodeAnalysisPlatformPlugin {

    /**
     * Returns the platform name.
     *
     * @return platform name
     */
    String platform();

    /**
     * Initializes the platform plugin with a {@link PlatformPluginContext}.
     *
     * @param platformPluginContext context passed from the scan tool to the platform plugins.
     */
    void init(PlatformPluginContext platformPluginContext);

    /**
     * The method that gets invoked when the scan is complete, through the default
     * {@link #onScanComplete(CompletedScan)}. A workspace scan invokes it once, with the issues of every package.
     *
     * @param issues list of issues passed from the scan tool.
     */
    void onScan(List<Issue> issues);

    /**
     * The method that gets invoked once, when the scan is complete. A workspace scan reports to the platforms of the
     * workspace Scan.toml only, and invokes it once with the issues of every package; a package scan invokes it with
     * the issues of the package. By default, it passes the issues to {@link #onScan(List)}.
     *
     * <p>Scan tools before 0.15.0 do not invoke this method, and invoke {@link #onScan(List)} for each package.
     *
     * @param completedScan the results of the whole scan
     * @since 0.15.0
     */
    default void onScanComplete(CompletedScan completedScan) {
        onScan(completedScan.issues());
    }
}
