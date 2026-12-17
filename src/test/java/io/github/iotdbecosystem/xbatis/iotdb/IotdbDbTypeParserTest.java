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
import db.sql.api.DbType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IotdbDbTypeParserTest {

    private final IotdbDbTypeParser parser = new IotdbDbTypeParser();

    @BeforeAll
    static void initialize() {
        IotdbSupport.initialize();
    }

    @Test
    void acceptsTableModelUrls() {
        assertSame(IotdbDbType.IOTDB,
                parser.getDbTypeByUrl("jdbc:iotdb://localhost:6667?sql_dialect=table"));
        assertSame(IotdbDbType.IOTDB,
                parser.getDbTypeByUrl("jdbc:iotdb://localhost:6667/smart?SQL_DIALECT=TABLE"));
        assertSame(IotdbDbType.IOTDB,
                parser.getDbTypeByUrl(
                        "jdbc:iotdb://[::1]:6667/smart?time_zone=UTC&sql_dialect=table"));
        assertSame(IotdbDbType.IOTDB,
                parser.getDbTypeByUrl("jdbc:IoTdb://localhost:6667/smart?sql_dialect=table"));
    }

    @Test
    void rejectsTreeModelUrls() {
        assertThrows(DbTypeUtil.DbTypeParseException.class,
                () -> parser.getDbTypeByUrl("jdbc:iotdb://localhost:6667/smart"));
        assertThrows(DbTypeUtil.DbTypeParseException.class,
                () -> parser.getDbTypeByUrl("jdbc:iotdb://localhost:6667?sql_dialect=tree"));
        assertThrows(DbTypeUtil.DbTypeParseException.class,
                () -> parser.getDbTypeByUrl("jdbc:iotdb://localhost:6667?sql_dialect=tablet"));
        assertThrows(DbTypeUtil.DbTypeParseException.class,
                () -> parser.getDbTypeByUrl(
                        "jdbc:iotdb://localhost:6667?sql_dialect=table&sql_dialect=tree"));
    }

    @Test
    void delegatesOtherJdbcUrlsToDefaultParser() {
        assertSame(DbType.MYSQL, parser.getDbTypeByUrl("jdbc:mysql://localhost:3306/test"));
        assertSame(DbType.H2, parser.getDbTypeByUrl("jdbc:h2:mem:test"));
    }

    @Test
    void recognizesJdbcUrlModels() {
        assertTrue(IotdbDbTypeParser.isIotdbUrl("jdbc:iotdb://localhost:6667/smart"));
        assertTrue(IotdbDbTypeParser.isTableModelUrl("jdbc:iotdb://localhost:6667?sql_dialect=table"));
        assertFalse(IotdbDbTypeParser.isIotdbUrl("jdbc:mysql://localhost:3306/test"));
        assertFalse(IotdbDbTypeParser.isTableModelUrl("jdbc:iotdb://localhost:6667?sql_dialect=tree"));
        assertFalse(IotdbDbTypeParser.isTableModelUrl("jdbc:iotdb://localhost:6667"));
        assertFalse(IotdbDbTypeParser.isTableModelUrl(null));
    }
}
