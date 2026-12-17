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

import db.sql.api.DbModel;
import db.sql.api.IDbType;
import db.sql.api.KeywordWrap;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Apache IoTDB table-model database type for Xbatis.
 *
 * <p>The type uses the IoTDB table-model JDBC URL convention
 * ({@code jdbc:iotdb://host:port?sql_dialect=table}) and double-quoted
 * identifiers. The tree model uses different SQL semantics and is not covered
 * by this type; install {@link IotdbDbTypeParser} to reject tree-model URLs at
 * URL parsing time.</p>
 */
public enum IotdbDbType implements IDbType {

    IOTDB;

    public static final String NAME = "IOTDB";

    private static final KeywordWrap KEYWORD_WRAP = new KeywordWrap("\"", "\"");

    /**
     * Xbatis 1.10.9's default parser looks up the lower-cased key with the
     * original key by mistake, so register both common spellings. Newer
     * Xbatis versions also try the lower-cased key themselves.
     */
    private static final String[] JDBC_URL_MATCHERS = {
            ":iotdb:",
            ":IOTDB:"
    };

    private final Set<String> keywords = new HashSet<>();

    IotdbDbType() {
        /*
         * The official table-model reserved words plus keywords used by the
         * table-model grammar. Quoting additional keywords is harmless.
         */
        Collections.addAll(keywords,
                "ALTER", "AND", "AS", "ASC", "ATTRIBUTE", "BETWEEN", "BLOB",
                "BOOLEAN", "BY", "CALCULATION", "CASE", "CAST", "CONSTRAINT",
                "CREATE", "CROSS", "CUBE", "CURRENT_CATALOG", "CURRENT_DATE",
                "CURRENT_PATH", "CURRENT_ROLE", "CURRENT_SCHEMA", "CURRENT_TIME",
                "CURRENT_TIMESTAMP", "CURRENT_USER", "DATABASE", "DATE",
                "DEALLOCATE", "DELETE", "DESC", "DESCRIBE", "DISTINCT", "DOUBLE",
                "DROP", "ELSE", "END", "ESCAPE", "EXCEPT", "EXISTS", "EXTRACT",
                "FALSE", "FIELD", "FILL", "FIRST", "FLOAT", "FOR", "FROM", "FULL",
                "GROUP", "GROUPING", "HAVING", "IN", "INNER", "INSERT", "INT32",
                "INT64", "INTERSECT", "INTO", "IS", "JOIN", "JSON_ARRAY",
                "JSON_EXISTS", "JSON_OBJECT", "JSON_QUERY", "JSON_TABLE",
                "JSON_VALUE", "KEY", "LAST", "LEFT", "LIKE", "LIMIT", "LISTAGG",
                "LOCALTIME", "LOCALTIMESTAMP", "NATURAL", "NORMALIZE", "NOT",
                "NULL", "NULLS", "OFFSET", "ON", "OR", "ORDER", "OUTER", "POINT",
                "POINTS", "PREPARE", "PRIMARY", "RECURSIVE", "RIGHT", "ROLLUP",
                "SELECT", "SET", "SKIP", "SLIMIT", "SOFFSET", "STRING", "TABLE",
                "TAG", "TEXT", "THEN", "TIME", "TIMESTAMP", "TRIM", "TRUE",
                "UESCAPE", "UNION", "UNNEST", "UPDATE", "USING", "VALUES", "WHEN",
                "WHERE", "WITH");
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public KeywordWrap getKeywordWrap() {
        return KEYWORD_WRAP;
    }

    @Override
    public Set<String> getKeywords() {
        return keywords;
    }

    @Override
    public DbModel getDbModel() {
        return DbModel.DEFAULT;
    }

    @Override
    public String[] getJdbcUrlMatchers() {
        return JDBC_URL_MATCHERS.clone();
    }
}
