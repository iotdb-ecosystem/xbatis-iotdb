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

import cn.xbatis.core.dbType.DefaultDbTypeParser;
import db.sql.api.DbTypes;
import db.sql.api.impl.cmd.basic.Table;
import db.sql.api.impl.cmd.executor.Query;
import db.sql.api.impl.tookit.SQLPrinter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class IotdbDbTypeTest {

    @BeforeAll
    static void initialize() {
        IotdbSupport.initialize();
    }

    @Test
    void registersDatabaseType() {
        assertSame(IotdbDbType.IOTDB, DbTypes.getByName("IOTDB"));
    }

    @Test
    void recognizesLowercaseAndUppercaseJdbcSchemes() {
        DefaultDbTypeParser parser = new DefaultDbTypeParser();
        assertSame(IotdbDbType.IOTDB,
                parser.getDbTypeByUrl("jdbc:iotdb://localhost:6667?sql_dialect=table"));
        assertSame(IotdbDbType.IOTDB,
                parser.getDbTypeByUrl("jdbc:IOTDB://localhost:6667?sql_dialect=table"));
    }

    @Test
    void wrapsIotdbKeywordsWithDoubleQuotes() {
        assertEquals("\"time\"", IotdbDbType.IOTDB.wrap("time"));
        assertEquals("\"timestamp\"", IotdbDbType.IOTDB.wrap("timestamp"));
        assertEquals("device_id", IotdbDbType.IOTDB.wrap("device_id"));
    }

    @Test
    void keepsLimitOffsetSqlForTableModel() {
        Table table = new Table("device_reading");
        Query query = new Query()
                .select(table.$("temperature"))
                .from(table)
                .limit(10, 20);

        assertEquals(
                "SELECT temperature FROM device_reading LIMIT 20 OFFSET 10",
                normalize(SQLPrinter.sql(IotdbDbType.IOTDB, query)));
        assertEquals(
                "SELECT temperature FROM device_reading LIMIT ? OFFSET ?",
                normalize(SQLPrinter.preparedSQL(IotdbDbType.IOTDB, query)));
    }

    private static String normalize(String sql) {
        return sql.trim().replaceAll("\\s+", " ");
    }
}
