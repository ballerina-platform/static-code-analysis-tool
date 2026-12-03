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

import io.ballerina.scan.CompletedScan;
import io.ballerina.scan.Issue;
import io.ballerina.scan.ReportFormat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Represents the implementation of the {@link CompletedScan} interface.
 *
 * @param issues       the active issues of every scanned package
 * @param scanRoot     the absolute root of the workspace or the package
 * @param savedReports the saved results files, by format
 * @since 0.15.0
 */
record CompletedScanImpl(List<Issue> issues, Path scanRoot, Map<ReportFormat, Path> savedReports)
        implements CompletedScan {

    CompletedScanImpl {
        savedReports = Map.copyOf(savedReports);
    }

    @Override
    public Optional<Path> savedReport(ReportFormat format) {
        return Optional.ofNullable(savedReports.get(format));
    }
}
