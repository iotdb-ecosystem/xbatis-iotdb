/*
 * Copyright (c) 2026 IoTDB Ecosystem contributors.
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
package io.github.iotdbecosystem.xbatis.iotdb.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an entity field as an IoTDB table-model {@code ATTRIBUTE} column.
 *
 * <p>Non-time fields without {@link Tag} or {@link Attribute} are generated as
 * {@code FIELD} columns. The time column is determined by the single
 * {@code @TableId} field named {@code time} and must not use this
 * annotation. IoTDB only accepts the {@code STRING} data type and string values
 * for ATTRIBUTE columns, so the builder rejects an ATTRIBUTE field whose
 * resolved Java or DDL type is not String/STRING.</p>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Attribute {
}
