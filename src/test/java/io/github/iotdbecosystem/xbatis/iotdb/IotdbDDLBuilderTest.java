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

import cn.xbatis.core.db.reflect.Tables;
import cn.xbatis.db.IdAutoType;
import cn.xbatis.db.annotations.ColumnDefinition;
import cn.xbatis.db.annotations.Table;
import cn.xbatis.db.annotations.TableField;
import cn.xbatis.db.annotations.TableId;
import cn.xbatis.ddl.auto.ColumnInfo;
import cn.xbatis.ddl.auto.DDLBuilder;
import db.sql.api.DbType;
import io.github.iotdbecosystem.xbatis.iotdb.annotation.Attribute;
import io.github.iotdbecosystem.xbatis.iotdb.annotation.Tag;
import io.github.iotdbecosystem.xbatis.iotdb.ddl.IotdbDDLBuilder;
import io.github.iotdbecosystem.xbatis.iotdb.model.DeviceReading;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class IotdbDDLBuilderTest {

    @BeforeAll
    static void initialize() {
        IotdbSupport.initialize();
    }

    @Test
    void buildsCreateTableSqlWithIotdbColumnCategories() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertEquals(
                "CREATE TABLE IF NOT EXISTS device_reading ("
                        + "\"time\" TIMESTAMP TIME, "
                        + "device_id STRING TAG, "
                        + "model STRING ATTRIBUTE, "
                        + "temperature DOUBLE FIELD, "
                        + "humidity INT32 FIELD, "
                        + "alarm BOOLEAN FIELD)",
                builder.createTableSql(IotdbDbType.IOTDB, DeviceReading.class)
        );
    }

    @Test
    void createTableEntryPointsShareTheSameDdl() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        String expected = builder.createTableSql(IotdbDbType.IOTDB, DeviceReading.class);
        assertEquals(expected, builder.buildCreateTableSql(IotdbDbType.IOTDB, DeviceReading.class));
        assertEquals(Collections.singletonList(expected),
                builder.buildCreateTableSqlList(IotdbDbType.IOTDB, DeviceReading.class));
        assertEquals(Collections.singletonList(expected),
                builder.buildCreateTableSqlList(IotdbDbType.IOTDB, Tables.get(DeviceReading.class)));
    }

    @Test
    void buildsCategoryAwareAddColumnSql() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertEquals(
                "ALTER TABLE device_reading ADD COLUMN IF NOT EXISTS device_id STRING TAG",
                builder.addColumnSql(IotdbDbType.IOTDB, DeviceReading.class, "device_id"));
        assertEquals(
                "ALTER TABLE device_reading ADD COLUMN IF NOT EXISTS model STRING ATTRIBUTE",
                builder.addColumnSql(IotdbDbType.IOTDB, DeviceReading.class, "model"));
        assertEquals(
                "ALTER TABLE device_reading ADD COLUMN IF NOT EXISTS temperature DOUBLE FIELD",
                builder.addColumnSql(IotdbDbType.IOTDB, DeviceReading.class, "temperature"));
    }

    @Test
    void rejectsAddingTimeColumn() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertThrows(IllegalArgumentException.class,
                () -> builder.addColumnSql(IotdbDbType.IOTDB, DeviceReading.class, "time"));
        assertThrows(IllegalArgumentException.class,
                () -> builder.addColumnSqlList(IotdbDbType.IOTDB, DeviceReading.class, "time"));
    }

    @Test
    void addsColumnsOneByOneAndKeepsPhysicalTableName() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        List<ColumnInfo> allColumns = builder.getColumns(IotdbDbType.IOTDB, DeviceReading.class);
        List<ColumnInfo> missing = new ArrayList<>();
        for (ColumnInfo column : allColumns) {
            if (!"time".equals(column.getName())) {
                missing.add(column);
            }
        }

        List<String> expected = new ArrayList<>();
        for (ColumnInfo column : missing) {
            expected.add(builder.addColumnSql(IotdbDbType.IOTDB, DeviceReading.class, column.getName())
                    .replace("device_reading", "migrated_device"));
        }

        DDLBuilder autoBuilder = builder;
        assertEquals(expected, autoBuilder.addColumnSqlList(
                IotdbDbType.IOTDB,
                Tables.get(DeviceReading.class),
                missing,
                "migrated_device",
                Collections.singleton("time")));
        assertEquals(expected, builder.buildAddColumnSqlList(
                IotdbDbType.IOTDB,
                Tables.get(DeviceReading.class),
                missing,
                "migrated_device",
                Collections.singleton("time")));
        assertEquals(Collections.emptyList(), autoBuilder.addColumnSqlList(
                IotdbDbType.IOTDB,
                Tables.get(DeviceReading.class),
                Collections.emptyList(),
                "migrated_device",
                Collections.singleton("time")));
    }

    @Test
    void mapsExplicitDefinitionsAndOtherSupportedJavaTypes() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertEquals(
                "CREATE TABLE IF NOT EXISTS typed_reading ("
                        + "\"time\" TIMESTAMP TIME, "
                        + "device_id STRING TAG, "
                        + "amount DOUBLE FIELD, "
                        + "sequence INT64 FIELD, "
                        + "reading_date DATE FIELD, "
                        + "payload BLOB FIELD)",
                builder.createTableSql(IotdbDbType.IOTDB, TypedReading.class)
        );
    }

    @Test
    void preservesEntityFieldDeclarationOrder() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertEquals(
                "CREATE TABLE IF NOT EXISTS declaration_order_entity ("
                        + "\"time\" TIMESTAMP TIME, "
                        + "temperature DOUBLE FIELD, "
                        + "device_id STRING TAG)",
                builder.createTableSql(IotdbDbType.IOTDB, DeclarationOrderEntity.class)
        );
    }

    @Test
    void ignoresColumnDefinitionIndexForIotdbColumnOrder() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertEquals(
                "CREATE TABLE IF NOT EXISTS index_order_entity ("
                        + "\"time\" TIMESTAMP TIME, "
                        + "device_id STRING TAG, "
                        + "temperature DOUBLE FIELD)",
                builder.createTableSql(IotdbDbType.IOTDB, IndexOrderEntity.class)
        );
    }

    @Test
    void rejectsUpdatesThatWouldInsertAFieldBeforeExistingColumns() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        List<ColumnInfo> columns = builder.getColumns(IotdbDbType.IOTDB, DeviceReading.class);
        ColumnInfo deviceId = null;
        List<String> existingNames = new ArrayList<>();
        for (ColumnInfo column : columns) {
            if ("device_id".equals(column.getName())) {
                deviceId = column;
            } else {
                existingNames.add(column.getName());
            }
        }
        ColumnInfo target = deviceId;
        assertThrows(IllegalArgumentException.class,
                () -> builder.addColumnSqlList(
                        IotdbDbType.IOTDB,
                        Tables.get(DeviceReading.class),
                        Collections.singletonList(target),
                        "device_reading",
                        existingNames));
    }

    @Test
    void rejectsUnsupportedDbType() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(DbType.MYSQL, DeviceReading.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.addColumnSql(DbType.MYSQL, DeviceReading.class, "temperature"));
    }

    @Test
    void rejectsMissingOrInvalidTimeColumn() {
        assertThrows(IllegalArgumentException.class,
                () -> new IotdbDDLBuilder().createTableSql(IotdbDbType.IOTDB, NoIdEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> new IotdbDDLBuilder().createTableSql(IotdbDbType.IOTDB, WrongTimeNameEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> new IotdbDDLBuilder().createTableSql(IotdbDbType.IOTDB, MultiIdEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> new IotdbDDLBuilder().createTableSql(IotdbDbType.IOTDB, StringTimeEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> new IotdbDDLBuilder().createTableSql(IotdbDbType.IOTDB, AutoTimeEntity.class));
    }

    @Test
    void rejectsConflictingOrUnsupportedColumnDefinitions() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, ConflictingCategoryEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, UnsupportedTypeEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, UnsupportedExplicitTypeEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, InvalidTimeDefinitionEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, TaggedTimeEntity.class));
    }

    @Test
    void rejectsNonStringTagTypes() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, LongTagEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, BlobTagEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, BooleanTagEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, DateTagEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, LongTagWithStringDefinitionEntity.class));
    }

    @Test
    void rejectsNonStringAttributeTypes() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, LongAttributeEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, BlobAttributeEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, BooleanAttributeEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, DateAttributeEntity.class));
    }

    @Test
    void rejectsTagOrAttributeWithNonStringResolvedType() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, TextTagEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.createTableSql(IotdbDbType.IOTDB, TextAttributeEntity.class));
    }

    @Test
    void destructiveDdlIsRejectedInsteadOfSilentlyIgnored() {
        IotdbDDLBuilder builder = new IotdbDDLBuilder();
        assertThrows(UnsupportedOperationException.class,
                () -> builder.dropColumnSqlList(IotdbDbType.IOTDB,
                        Tables.get(DeviceReading.class), Collections.singletonList("alarm")));
    }

    @Table("no_id_entity")
    static class NoIdEntity {
        private LocalDateTime time;
    }

    @Table("wrong_time_name_entity")
    static class WrongTimeNameEntity {
        @TableId(IdAutoType.NONE)
        @TableField("event_time")
        private LocalDateTime eventTime;
    }

    @Table("multi_id_entity")
    static class MultiIdEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @TableId(IdAutoType.NONE)
        private Long sequence;
    }

    @Table("string_time_entity")
    static class StringTimeEntity {
        @TableId(IdAutoType.NONE)
        private String time;
    }

    @Table("auto_time_entity")
    static class AutoTimeEntity {
        @TableId
        private LocalDateTime time;
    }

    @Table("conflicting_category_entity")
    static class ConflictingCategoryEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Tag
        @Attribute
        private String label;
    }

    @Table("unsupported_type_entity")
    static class UnsupportedTypeEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        private BigDecimal value;
    }

    @Table("unsupported_explicit_type_entity")
    static class UnsupportedExplicitTypeEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @ColumnDefinition(definition = "VARCHAR(64)")
        private String label;
    }

    @Table("invalid_time_definition_entity")
    static class InvalidTimeDefinitionEntity {
        @TableId(IdAutoType.NONE)
        @ColumnDefinition(definition = "INT64")
        private LocalDateTime time;
    }

    @Table("tagged_time_entity")
    static class TaggedTimeEntity {
        @TableId(IdAutoType.NONE)
        @Tag
        private LocalDateTime time;
    }

    @Table("typed_reading")
    static class TypedReading {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Tag
        @TableField("device_id")
        private String deviceId;

        @ColumnDefinition(definition = "DOUBLE")
        private BigDecimal amount;

        private Long sequence;

        @TableField("reading_date")
        private LocalDate readingDate;

        private byte[] payload;
    }

    @Table("declaration_order_entity")
    static class DeclarationOrderEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        private Double temperature;

        @Tag
        @TableField("device_id")
        private String deviceId;
    }

    @Table("index_order_entity")
    static class IndexOrderEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @ColumnDefinition(index = 20)
        @Tag
        @TableField("device_id")
        private String deviceId;

        @ColumnDefinition(index = 10)
        private Double temperature;
    }

    @Table("invalid_tag_long_entity")
    static class LongTagEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Tag
        @TableField("device_id")
        private Long deviceId;
    }

    @Table("invalid_tag_blob_entity")
    static class BlobTagEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Tag
        @TableField("device_id")
        private byte[] deviceId;
    }

    @Table("invalid_tag_boolean_entity")
    static class BooleanTagEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Tag
        @TableField("device_id")
        private Boolean deviceId;
    }

    @Table("invalid_tag_date_entity")
    static class DateTagEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Tag
        @TableField("device_id")
        private LocalDate deviceId;
    }

    @Table("invalid_tag_long_string_definition_entity")
    static class LongTagWithStringDefinitionEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Tag
        @TableField("device_id")
        @ColumnDefinition(definition = "STRING")
        private Long deviceId;
    }

    @Table("invalid_attribute_long_entity")
    static class LongAttributeEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Attribute
        private Long model;
    }

    @Table("invalid_attribute_blob_entity")
    static class BlobAttributeEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Attribute
        private byte[] model;
    }

    @Table("invalid_attribute_boolean_entity")
    static class BooleanAttributeEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Attribute
        private Boolean model;
    }

    @Table("invalid_attribute_date_entity")
    static class DateAttributeEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Attribute
        private LocalDate model;
    }

    @Table("text_tag_entity")
    static class TextTagEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Tag
        @TableField("device_id")
        @ColumnDefinition(definition = "TEXT")
        private String deviceId;
    }

    @Table("text_attribute_entity")
    static class TextAttributeEntity {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Attribute
        @ColumnDefinition(definition = "TEXT")
        private String model;
    }
}
