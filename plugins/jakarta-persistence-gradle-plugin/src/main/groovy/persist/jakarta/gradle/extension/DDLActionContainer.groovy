/*
 * Copyright 2024-2026 JPersist
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package persist.jakarta.gradle.extension

import org.gradle.api.Action
import persistence.tools.SchemaExporter

import javax.inject.Inject

/**
 * DSL container exposing {@code create}, {@code drop}, and {@code both} action
 * registration methods exclusively inside a {@code ddl { actions { ... } }} block.
 *
 * @since 1.12.0
 */
abstract class DDLActionContainer {

    private final DDLExtension ddlExtension

    @Inject
    DDLActionContainer(DDLExtension ddlExtension) {
        this.ddlExtension = ddlExtension
    }

    /**
     * Registers and configures the {@code create} DDL script generation action.
     *
     * @param action The configuration action applied to the {@code create} {@link DDLActionSpec}.
     */
    void create(Action<? super DDLActionSpec> action) {
        action.execute(ddlExtension.registerAction('create', SchemaExporter.Action.CREATE))
    }

    /**
     * Registers and configures the {@code drop} DDL script generation action.
     *
     * @param action The configuration action applied to the {@code drop} {@link DDLActionSpec}.
     */
    void drop(Action<? super DDLActionSpec> action) {
        action.execute(ddlExtension.registerAction('drop', SchemaExporter.Action.DROP))
    }

    /**
     * Registers and configures the combined {@code both} (drop-and-create) DDL script generation action.
     *
     * @param action The configuration action applied to the {@code both} {@link DDLActionSpec}.
     */
    void both(Action<? super DDLActionSpec> action) {
        action.execute(ddlExtension.registerAction('both', SchemaExporter.Action.BOTH))
    }

}
