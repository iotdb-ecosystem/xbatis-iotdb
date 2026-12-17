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
package io.github.iotdbecosystem.xbatis.iotdb;

import cn.xbatis.core.XbatisGlobalConfig;
import cn.xbatis.ddl.auto.DDLBuilder;
import db.sql.api.DbTypes;
import io.github.iotdbecosystem.xbatis.iotdb.ddl.IotdbDDLBuilder;

/**
 * Entry point for registering the Apache IoTDB table model with Xbatis.
 *
 * <p>Call {@link #initialize()} before Xbatis builds its MyBatis
 * configuration. Call {@link #installTableOnlyParser()} as well if tree-model
 * JDBC URLs must be rejected while Xbatis resolves the database type.</p>
 *
 * <p>When executing Xbatis queries against IoTDB, also register
 * {@link IotdbQueryInterceptor} on the MyBatis configuration and keep entity
 * field declaration order aligned with the physical table column order, as
 * documented by {@link IotdbQueryInterceptor} and
 * {@link io.github.iotdbecosystem.xbatis.iotdb.ddl.IotdbDDLBuilder}.</p>
 */
public final class IotdbSupport {

    private IotdbSupport() {
    }

    /**
     * Registers the {@code IOTDB} database type. Calling this method more than
     * once is safe.
     *
     * @return the registered database type
     */
    public static IotdbDbType initialize() {
        DbTypes.register(IotdbDbType.class);
        return IotdbDbType.IOTDB;
    }

    /**
     * Installs {@link IotdbDbTypeParser} as the global Xbatis database type
     * parser.
     *
     * <p>This method must be called before Xbatis initializes its database type
     * parser. Xbatis allows its global parser to be set only once, so this
     * method fails if another parser is already active.</p>
     *
     * @throws IllegalStateException when Xbatis already uses another parser
     */
    public static void installTableOnlyParser() {
        XbatisGlobalConfig.setDbTypeParser(new IotdbDbTypeParser());
        if (!(XbatisGlobalConfig.getDbTypeParser() instanceof IotdbDbTypeParser)) {
            throw new IllegalStateException(
                    "Xbatis already uses another DbTypeParser. Install IotdbDbTypeParser "
                            + "before Xbatis initializes its database type parser.");
        }
    }

    /**
     * Returns a DDL builder for the IoTDB table model.
     */
    public static DDLBuilder getDDLBuilder() {
        return new IotdbDDLBuilder();
    }

}
