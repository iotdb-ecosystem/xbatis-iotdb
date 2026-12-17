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

import cn.xbatis.core.dbType.DbTypeUtil;
import cn.xbatis.core.dbType.DefaultDbTypeParser;
import db.sql.api.IDbType;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A {@link DefaultDbTypeParser} that only accepts Apache IoTDB table-model
 * JDBC URLs.
 *
 * <p>IoTDB tree-model and table-model connections use the same JDBC URL
 * prefix. Xbatis' DbType URL matcher only sees the {@code :iotdb:} scheme, so
 * it cannot distinguish the models. This parser checks for an explicit
 * {@code sql_dialect=table} query parameter and rejects tree-model URLs,
 * delegating all other URLs to the default Xbatis parser.</p>
 */
public class IotdbDbTypeParser extends DefaultDbTypeParser {

    private static final String JDBC_URL_PREFIX = "jdbc:iotdb:";

    private static final Pattern SQL_DIALECT = Pattern.compile(
            "(?i)(?:^|[?&])sql_dialect=([^&#]*)");

    @Override
    protected IDbType getDbType(String jdbcUrl) {
        if (isIotdbUrl(jdbcUrl)) {
            if (!isTableModelUrl(jdbcUrl)) {
                throw new DbTypeUtil.DbTypeParseException(
                        "Only the Apache IoTDB table model is supported by xbatis-iotdb. "
                                + "Use a JDBC URL containing sql_dialect=table.");
            }
            /*
             * Xbatis 1.10.9 does not fully apply its lower-case fallback. Normalize
             * the scheme here so all case variants accepted by isIotdbUrl resolve.
             */
            if (!jdbcUrl.startsWith(JDBC_URL_PREFIX)) {
                return super.getDbType(JDBC_URL_PREFIX + jdbcUrl.substring(JDBC_URL_PREFIX.length()));
            }
        }
        return super.getDbType(jdbcUrl);
    }

    /**
     * Returns whether a JDBC URL belongs to IoTDB, regardless of the model.
     */
    public static boolean isIotdbUrl(String jdbcUrl) {
        return jdbcUrl != null
                && jdbcUrl.regionMatches(true, 0, JDBC_URL_PREFIX, 0, JDBC_URL_PREFIX.length());
    }

    /**
     * Returns whether a JDBC URL explicitly selects the IoTDB table model.
     */
    public static boolean isTableModelUrl(String jdbcUrl) {
        if (!isIotdbUrl(jdbcUrl)) {
            return false;
        }
        Matcher matcher = SQL_DIALECT.matcher(jdbcUrl);
        boolean found = false;
        while (matcher.find()) {
            found = true;
            if (!"table".equalsIgnoreCase(matcher.group(1).trim())) {
                return false;
            }
        }
        return found;
    }
}
