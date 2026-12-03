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

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * The results of a whole {@code bal scan} run, passed to
 * {@link StaticCodeAnalysisPlatformPlugin#onScanComplete(CompletedScan)} once every package is scanned.
 *
 * @since 0.15.0
 */
public interface CompletedScan {

    /**
     * Returns the active issues of every scanned package. Suppressed issues are left out.
     *
     * @return the active issues
     */
    List<Issue> issues();

    /**
     * Returns the absolute root of the scan: the workspace root when a workspace is scanned, otherwise the package
     * root. The paths in the saved reports are relative to it.
     *
     * @return the root of the scan
     */
    Path scanRoot();

    /**
     * Returns the results file that {@code bal scan} saved in the given format. It covers the same packages as
     * {@link #issues()}, and also lists the suppressed issues, marked as suppressed.
     *
     * @param format the format of the results file
     * @return the results file, or empty when it was not saved in that format
     */
    Optional<Path> savedReport(ReportFormat format);
}
