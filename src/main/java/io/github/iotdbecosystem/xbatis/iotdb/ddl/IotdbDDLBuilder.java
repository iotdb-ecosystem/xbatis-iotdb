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
package io.github.iotdbecosystem.xbatis.iotdb.ddl;

import cn.xbatis.core.db.reflect.TableFieldInfo;
import cn.xbatis.core.db.reflect.TableInfo;
import cn.xbatis.core.db.reflect.Tables;
import cn.xbatis.db.IdAutoType;
import cn.xbatis.db.annotations.ColumnDefinition;
import cn.xbatis.ddl.auto.ColumnInfo;
import cn.xbatis.ddl.auto.DDLTableNameResolverUtil;
import cn.xbatis.ddl.auto.DefaultDDLBuilder;
import cn.xbatis.ddl.auto.EntityDDLMetadata;
import cn.xbatis.ddl.auto.IndexInfo;
import db.sql.api.IDbType;
import io.github.iotdbecosystem.xbatis.iotdb.IotdbDbType;
import io.github.iotdbecosystem.xbatis.iotdb.annotation.Attribute;
import io.github.iotdbecosystem.xbatis.iotdb.annotation.Tag;

import java.lang.reflect.Field;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Generates Apache IoTDB table-model DDL from Xbatis entity metadata.
 *
 * <p>IoTDB table-model tables declare every non-time column with a category:
 * {@code TAG}, {@code ATTRIBUTE} or {@code FIELD}. Entity fields marked with
 * {@link Tag} or {@link Attribute} receive the corresponding category; all
 * remaining fields are {@code FIELD}s. The single {@code @TableId} field must
 * map to the physical column {@code time} and is emitted as
 * {@code "time TIMESTAMP TIME"}.</p>
 *
 * <p>IoTDB requires {@code TAG} and {@code ATTRIBUTE} columns to use the
 * {@code STRING} data type. The builder rejects such a column unless both its
 * resolved Java type and its resolved DDL type are {@code String}/{@code STRING};
 * it does not convert Java values.</p>
 *
 * <p>The builder supports creating tables and adding columns. Dropping columns,
 * changing column definitions, index DDL and sequence DDL are intentionally not
 * generated for the IoTDB table model.</p>
 *
 * <p><strong>Column order:</strong> columns are emitted in entity field
 * declaration order, not grouped by category. IoTDB JDBC table-model prepared
 * statements associate result columns with the physical table column order, so
 * Xbatis' entity-ordered SELECT list must match the physical table order. New
 * columns should therefore be appended at the end of the entity; rearranging
 * existing fields requires rebuilding the table.</p>
 */
public final class IotdbDDLBuilder extends DefaultDDLBuilder {

    private static final String TIME_COLUMN = "time";

    private static final Set<String> IOTDB_TYPES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "BOOLEAN", "INT32", "INT64", "FLOAT", "DOUBLE",
                    "TEXT", "STRING", "BLOB", "TIMESTAMP", "DATE")));

    // =========================================================================
    // CREATE TABLE
    // =========================================================================

    /**
     * Returns columns in entity declaration order.
     *
     * <p>Unlike the default Xbatis builder, column-definition index ordering is
     * not applied. Xbatis SELECT lists follow entity declaration order, and the
     * IoTDB JDBC table-model result mapping requires both orders to match.</p>
     */
    @Override
    public List<ColumnInfo> getColumns(IDbType dbType, Class<?> entityClass) {
        requireIotdb(dbType);
        return getColumns(dbType, Tables.get(Objects.requireNonNull(entityClass, "entityClass")));
    }

    @Override
    public List<ColumnInfo> getColumns(IDbType dbType, TableInfo tableInfo) {
        requireIotdb(dbType);
        Objects.requireNonNull(tableInfo, "tableInfo");
        List<ColumnInfo> columns = new ArrayList<>();
        for (TableFieldInfo fieldInfo : tableInfo.getTableFieldInfos()) {
            if (fieldInfo.isExists()) {
                columns.add(new ColumnInfo(fieldInfo, dbType));
            }
        }
        return columns;
    }

    @Override
    public String buildCreateTableSql(IDbType dbType, Class<?> entityClass) {
        return createTableSql(dbType, entityClass);
    }

    @Override
    public List<String> buildCreateTableSqlList(IDbType dbType, Class<?> entityClass) {
        return createTableSqlList(dbType, entityClass);
    }

    @Override
    public List<String> buildCreateTableSqlList(IDbType dbType, TableInfo tableInfo) {
        return createTableSqlList(dbType, tableInfo);
    }

    @Override
    public String createTableSql(IDbType dbType, Class<?> entityClass) {
        requireIotdb(dbType);
        TableInfo tableInfo = Tables.get(Objects.requireNonNull(entityClass, "entityClass"));
        if (!DDLTableNameResolverUtil.isTable(tableInfo)) {
            return "";
        }
        return createTableSql(dbType, tableInfo, getColumns(dbType, tableInfo), tableInfo.getTableName());
    }

    @Override
    public List<String> createTableSqlList(IDbType dbType, Class<?> entityClass) {
        requireIotdb(dbType);
        return createTableSqlList(dbType, Tables.get(Objects.requireNonNull(entityClass, "entityClass")));
    }

    @Override
    public List<String> createTableSqlList(IDbType dbType, TableInfo tableInfo) {
        requireIotdb(dbType);
        Objects.requireNonNull(tableInfo, "tableInfo");
        if (!DDLTableNameResolverUtil.isTable(tableInfo)) {
            return Collections.emptyList();
        }
        List<String> tableNames = DDLTableNameResolverUtil.resolve(tableInfo);
        if (tableNames.isEmpty()) {
            return Collections.emptyList();
        }
        List<ColumnInfo> columns = getColumns(dbType, tableInfo);
        List<String> result = new ArrayList<>(tableNames.size());
        for (String tableName : tableNames) {
            result.add(createTableSql(dbType, tableInfo, columns, tableName));
        }
        return result;
    }

    @Override
    public List<String> createTableSqlList(IDbType dbType, EntityDDLMetadata metadata) {
        requireIotdb(dbType);
        Objects.requireNonNull(metadata, "metadata");
        if (!DDLTableNameResolverUtil.isTable(metadata.getTableInfo())) {
            return Collections.emptyList();
        }
        List<String> tableNames = DDLTableNameResolverUtil.resolve(metadata.getTableInfo());
        if (tableNames.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>(tableNames.size());
        for (String tableName : tableNames) {
            result.add(createTableSql(dbType, metadata.getTableInfo(), metadata.getColumns(), tableName));
        }
        return result;
    }

    @Override
    public List<String> createTableSqlList(IDbType dbType, EntityDDLMetadata metadata, String tableName) {
        requireIotdb(dbType);
        Objects.requireNonNull(metadata, "metadata");
        Objects.requireNonNull(tableName, "tableName");
        if (!DDLTableNameResolverUtil.isTable(metadata.getTableInfo())) {
            return Collections.emptyList();
        }
        return Collections.singletonList(
                createTableSql(dbType, metadata.getTableInfo(), metadata.getColumns(), tableName));
    }

    // =========================================================================
    // ADD COLUMN
    // =========================================================================

    @Override
    public String buildAddColumnSql(IDbType dbType, Class<?> entityClass, String columnName) {
        return addColumnSql(dbType, entityClass, columnName);
    }

    @Override
    public List<String> buildAddColumnSqlList(IDbType dbType, Class<?> entityClass, String columnName) {
        return addColumnSqlList(dbType, entityClass, columnName);
    }

    @Override
    public List<String> buildAddColumnSqlList(IDbType dbType, Class<?> entityClass, List<ColumnInfo> columns) {
        return addColumnSqlList(dbType, entityClass, columns);
    }

    @Override
    public List<String> buildAddColumnSqlList(IDbType dbType, TableInfo tableInfo, List<ColumnInfo> columns) {
        return addColumnSqlList(dbType, tableInfo, columns);
    }

    @Override
    public List<String> buildAddColumnSqlList(
            IDbType dbType, TableInfo tableInfo, List<ColumnInfo> columns, String tableName) {
        return addColumnSqlList(dbType, tableInfo, columns, tableName);
    }

    @Override
    public List<String> buildAddColumnSqlList(
            IDbType dbType, TableInfo tableInfo, List<ColumnInfo> columns,
            String tableName, Collection<String> existsColumnNames) {
        return addColumnSqlList(dbType, tableInfo, columns, tableName, existsColumnNames);
    }

    @Override
    public String addColumnSql(IDbType dbType, Class<?> entityClass, String columnName) {
        requireIotdb(dbType);
        Objects.requireNonNull(columnName, "columnName");
        TableInfo tableInfo = Tables.get(Objects.requireNonNull(entityClass, "entityClass"));
        if (!DDLTableNameResolverUtil.isTable(tableInfo)) {
            return "";
        }
        List<IotdbColumn> columns = resolveColumns(tableInfo, getColumns(dbType, tableInfo));
        IotdbColumn column = findColumn(columns, columnName);
        if (column.category == ColumnCategory.TIME) {
            throw new IllegalArgumentException("IoTDB table-model time column must be defined in CREATE TABLE");
        }
        return buildAddColumnSql(dbType, tableInfo, tableInfo.getTableName(), column);
    }

    @Override
    public List<String> addColumnSqlList(IDbType dbType, Class<?> entityClass, String columnName) {
        requireIotdb(dbType);
        Objects.requireNonNull(columnName, "columnName");
        TableInfo tableInfo = Tables.get(Objects.requireNonNull(entityClass, "entityClass"));
        if (!DDLTableNameResolverUtil.isTable(tableInfo)) {
            return Collections.emptyList();
        }
        IotdbColumn column = findColumn(
                resolveColumns(tableInfo, getColumns(dbType, tableInfo)), columnName);
        if (column.category == ColumnCategory.TIME) {
            throw new IllegalArgumentException("IoTDB table-model time column must be defined in CREATE TABLE");
        }
        return Collections.singletonList(
                buildAddColumnSql(dbType, tableInfo, tableInfo.getTableName(), column));
    }

    @Override
    public List<String> addColumnSqlList(IDbType dbType, Class<?> entityClass, List<ColumnInfo> columns) {
        requireIotdb(dbType);
        TableInfo tableInfo = Tables.get(Objects.requireNonNull(entityClass, "entityClass"));
        return addColumnSqlList(dbType, tableInfo, columns, tableInfo.getTableName());
    }

    @Override
    public List<String> addColumnSqlList(IDbType dbType, TableInfo tableInfo, List<ColumnInfo> columns) {
        requireIotdb(dbType);
        Objects.requireNonNull(tableInfo, "tableInfo");
        return addColumnSqlList(dbType, tableInfo, columns, tableInfo.getTableName());
    }

    @Override
    public List<String> addColumnSqlList(
            IDbType dbType, TableInfo tableInfo, List<ColumnInfo> columns, String tableName) {
        return addColumnSqlList(dbType, tableInfo, columns, tableName, Collections.emptyList());
    }

    @Override
    public List<String> addColumnSqlList(
            IDbType dbType, TableInfo tableInfo, List<ColumnInfo> columns,
            String tableName, Collection<String> existsColumnNames) {
        requireIotdb(dbType);
        Objects.requireNonNull(tableInfo, "tableInfo");
        Objects.requireNonNull(columns, "columns");
        Objects.requireNonNull(tableName, "tableName");
        if (!DDLTableNameResolverUtil.isTable(tableInfo)) {
            return Collections.emptyList();
        }
        if (columns.isEmpty()) {
            return Collections.emptyList();
        }

        List<IotdbColumn> allColumns = resolveColumns(tableInfo, getColumns(dbType, tableInfo));
        validateAppendOnlyUpdate(allColumns, existsColumnNames);
        List<String> result = new ArrayList<>(columns.size());
        for (ColumnInfo requested : columns) {
            Objects.requireNonNull(requested, "column");
            IotdbColumn column = findColumn(allColumns, requested.getName());
            if (column.category == ColumnCategory.TIME) {
                throw new IllegalArgumentException(
                        "IoTDB table-model time column must be defined in CREATE TABLE");
            }
            result.add(buildAddColumnSql(dbType, tableInfo, tableName, column));
        }
        return result;
    }

    // =========================================================================
    // UNSUPPORTED / SAFETY
    // =========================================================================

    @Override
    public List<String> dropColumnSqlList(IDbType dbType, TableInfo tableInfo, Collection<String> columnNames) {
        requireIotdb(dbType);
        return rejectUnsupported("DROP COLUMN", columnNames);
    }

    @Override
    public List<String> dropColumnSqlList(
            IDbType dbType, TableInfo tableInfo, Collection<String> columnNames, String tableName) {
        requireIotdb(dbType);
        return rejectUnsupported("DROP COLUMN", columnNames);
    }

    @Override
    public List<String> modifyColumnSqlList(
            IDbType dbType, TableInfo tableInfo, Collection<ColumnInfo> columns) {
        requireIotdb(dbType);
        return rejectUnsupported("MODIFY COLUMN", columns);
    }

    @Override
    public List<String> modifyColumnSqlList(
            IDbType dbType, TableInfo tableInfo, Collection<ColumnInfo> columns, String tableName) {
        requireIotdb(dbType);
        return rejectUnsupported("MODIFY COLUMN", columns);
    }

    @Override
    public List<String> modifyColumnAutoIncrementSqlList(
            IDbType dbType, TableInfo tableInfo, Collection<ColumnInfo> columns, String tableName) {
        requireIotdb(dbType);
        return rejectUnsupported("MODIFY AUTO_INCREMENT", columns);
    }

    @Override
    public List<String> modifyColumnDefaultSqlList(
            IDbType dbType, TableInfo tableInfo, Collection<ColumnInfo> columns, String tableName) {
        requireIotdb(dbType);
        return rejectUnsupported("MODIFY DEFAULT", columns);
    }

    @Override
    public List<String> columnCommentSqlList(
            IDbType dbType, TableInfo tableInfo, Collection<ColumnInfo> columns) {
        requireIotdb(dbType);
        return rejectUnsupported("COLUMN COMMENT", columns);
    }

    @Override
    public List<String> columnCommentSqlList(
            IDbType dbType, TableInfo tableInfo, Collection<ColumnInfo> columns, String tableName) {
        requireIotdb(dbType);
        return rejectUnsupported("COLUMN COMMENT", columns);
    }

    @Override
    public List<IndexInfo> getIndexes(IDbType dbType, Class<?> entityClass) {
        requireIotdb(dbType);
        return getIndexes(dbType, Tables.get(Objects.requireNonNull(entityClass, "entityClass")));
    }

    @Override
    public List<IndexInfo> getIndexes(IDbType dbType, TableInfo tableInfo) {
        requireIotdb(dbType);
        List<IndexInfo> indexes = super.getIndexes(dbType, tableInfo);
        if (!indexes.isEmpty()) {
            throw new UnsupportedOperationException(
                    "IoTDB table-model tables do not support Xbatis @Index DDL");
        }
        return indexes;
    }

    @Override
    public List<String> createIndexSqlList(
            IDbType dbType, TableInfo tableInfo, List<IndexInfo> indexes) {
        requireIotdb(dbType);
        return rejectUnsupported("CREATE INDEX", indexes);
    }

    @Override
    public List<String> createIndexSqlList(
            IDbType dbType, TableInfo tableInfo, List<IndexInfo> indexes, String tableName) {
        requireIotdb(dbType);
        return rejectUnsupported("CREATE INDEX", indexes);
    }

    @Override
    public List<String> dropIndexSqlList(
            IDbType dbType, TableInfo tableInfo, Collection<String> indexNames) {
        requireIotdb(dbType);
        return rejectUnsupported("DROP INDEX", indexNames);
    }

    @Override
    public List<String> dropIndexSqlList(
            IDbType dbType, TableInfo tableInfo, Collection<String> indexNames, String tableName) {
        requireIotdb(dbType);
        return rejectUnsupported("DROP INDEX", indexNames);
    }

    // =========================================================================
    // SQL BUILDING
    // =========================================================================

    private String createTableSql(
            IDbType dbType, TableInfo tableInfo, List<ColumnInfo> columns, String tableName) {
        List<IotdbColumn> resolved = resolveColumns(tableInfo, columns);
        StringBuilder sql = new StringBuilder("CREATE TABLE IF NOT EXISTS ");
        appendTableName(sql, dbType, tableInfo, tableName);
        sql.append(" (");
        for (int i = 0; i < resolved.size(); i++) {
            if (i > 0) {
                sql.append(", ");
            }
            IotdbColumn column = resolved.get(i);
            sql.append(dbType.wrap(column.name))
                    .append(' ')
                    .append(column.dataType)
                    .append(' ')
                    .append(column.category.sql);
        }
        return sql.append(')').toString();
    }

    private String buildAddColumnSql(
            IDbType dbType, TableInfo tableInfo, String tableName, IotdbColumn column) {
        StringBuilder sql = new StringBuilder("ALTER TABLE ");
        appendTableName(sql, dbType, tableInfo, tableName);
        sql.append(" ADD COLUMN IF NOT EXISTS ")
                .append(dbType.wrap(column.name))
                .append(' ')
                .append(column.dataType)
                .append(' ')
                .append(column.category.sql);
        return sql.toString();
    }

    // =========================================================================
    // METADATA VALIDATION
    // =========================================================================

    private List<IotdbColumn> resolveColumns(TableInfo tableInfo, List<ColumnInfo> columns) {
        if (tableInfo.isHasMultiId()) {
            throw new IllegalArgumentException(
                    "IoTDB table model requires exactly one @TableId time column: "
                            + tableInfo.getType().getName());
        }
        TableFieldInfo idField = tableInfo.getIdFieldInfo();
        if (idField == null) {
            throw new IllegalArgumentException(
                    "IoTDB entity " + tableInfo.getType().getName()
                            + " must declare one @TableId field mapped to column time");
        }
        if (!TIME_COLUMN.equalsIgnoreCase(idField.getColumnName())) {
            throw new IllegalArgumentException(
                    "IoTDB time @TableId column must be named time, but was "
                            + idField.getColumnName() + " on " + tableInfo.getType().getName());
        }
        if (!idField.isExists()) {
            throw new IllegalArgumentException(
                    "IoTDB time @TableId column must exist in table definition: "
                            + tableInfo.getType().getName());
        }
        if (columns == null || columns.isEmpty()) {
            throw new IllegalArgumentException(
                    "IoTDB entity " + tableInfo.getType().getName() + " has no table columns");
        }

        List<IotdbColumn> resolved = new ArrayList<>(columns.size());
        Set<String> names = new HashSet<>();
        int timeColumnCount = 0;
        for (ColumnInfo column : columns) {
            Objects.requireNonNull(column, "column");
            if (!names.add(column.getName().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException(
                        "Duplicate IoTDB column name: " + column.getName());
            }
            IotdbColumn iotdbColumn = resolveColumn(column);
            if (iotdbColumn.category == ColumnCategory.TIME) {
                timeColumnCount++;
            }
            resolved.add(iotdbColumn);
        }
        if (timeColumnCount != 1) {
            throw new IllegalArgumentException(
                    "IoTDB table must contain exactly one TIME column named time");
        }
        return resolved;
    }

    /**
     * New columns are appended by IoTDB ALTER TABLE. For Xbatis result mapping
     * to stay aligned with the physical table order, missing columns must form
     * a suffix of the entity declaration order.
     */
    private static void validateAppendOnlyUpdate(
            List<IotdbColumn> columns, Collection<String> existsColumnNames) {
        if (existsColumnNames == null || existsColumnNames.isEmpty()) {
            return;
        }
        Set<String> existing = new HashSet<>();
        for (String name : existsColumnNames) {
            if (name != null) {
                existing.add(name.toLowerCase(Locale.ROOT));
            }
        }
        boolean missingSeen = false;
        for (IotdbColumn column : columns) {
            boolean exists = existing.contains(column.name.toLowerCase(Locale.ROOT));
            if (!exists) {
                missingSeen = true;
            } else if (missingSeen) {
                throw new IllegalArgumentException(
                        "Column " + column.name + " already exists after a missing column. "
                                + "IoTDB DDL updates must append new columns at the end of the "
                                + "entity; rebuild the table instead of inserting a column "
                                + "before existing columns.");
            }
        }
    }

    private IotdbColumn resolveColumn(ColumnInfo column) {
        Field field = column.getField();
        boolean tag = field != null && field.isAnnotationPresent(Tag.class);
        boolean attribute = field != null && field.isAnnotationPresent(Attribute.class);
        if (tag && attribute) {
            throw new IllegalArgumentException(
                    "IoTDB column " + column.getName() + " cannot be both TAG and ATTRIBUTE");
        }

        ColumnCategory category;
        if (column.isId()) {
            if (tag || attribute) {
                throw new IllegalArgumentException(
                        "IoTDB time column " + column.getName() + " must not be TAG or ATTRIBUTE");
            }
            if (!TIME_COLUMN.equalsIgnoreCase(column.getName())) {
                throw new IllegalArgumentException(
                        "IoTDB time @TableId column must be named time: " + column.getName());
            }
            IdAutoType idAutoType = column.getIdAutoType();
            if (idAutoType == IdAutoType.AUTO || idAutoType == IdAutoType.SQL) {
                throw new IllegalArgumentException(
                        "IoTDB time column " + column.getName()
                                + " must use @TableId(IdAutoType.NONE) or a GENERATOR, not "
                                + idAutoType);
            }
            category = ColumnCategory.TIME;
        } else if (tag) {
            category = ColumnCategory.TAG;
        } else if (attribute) {
            category = ColumnCategory.ATTRIBUTE;
        } else {
            category = ColumnCategory.FIELD;
        }

        ColumnDefinition definition = column.getDefinition();
        String dataType = resolveDataType(column.getJavaType(), definition, category, column.getName());
        if (category == ColumnCategory.TAG || category == ColumnCategory.ATTRIBUTE) {
            if (column.getJavaType() != String.class) {
                throw new IllegalArgumentException(
                        "IoTDB " + category.sql + " column " + column.getName()
                                + " must be a String field, but found "
                                + column.getJavaType().getName()
                                + "; this extension does not convert TAG or ATTRIBUTE values");
            }
            if (!"STRING".equals(dataType)) {
                throw new IllegalArgumentException(
                        "IoTDB " + category.sql + " column " + column.getName()
                                + " must use the STRING data type, but resolved to " + dataType);
            }
        }
        return new IotdbColumn(column.getName(), column.getField(), category, dataType);
    }

    private static String resolveDataType(
            Class<?> javaType, ColumnDefinition definition, ColumnCategory category, String columnName) {
        String explicit = definition == null ? "" : definition.definition().trim();
        if (category == ColumnCategory.TIME) {
            if (!explicit.isEmpty() && !"TIMESTAMP".equalsIgnoreCase(explicit)) {
                throw new IllegalArgumentException(
                        "IoTDB time column " + columnName + " must use TIMESTAMP");
            }
            if (!isTimeJavaType(javaType)) {
                throw new IllegalArgumentException(
                        "IoTDB time column " + columnName + " has unsupported Java type " + javaType.getName());
            }
            return "TIMESTAMP";
        }
        if (!explicit.isEmpty()) {
            String normalized = explicit.toUpperCase(Locale.ROOT);
            if (!IOTDB_TYPES.contains(normalized)) {
                throw new IllegalArgumentException(
                        "Unsupported IoTDB data type " + explicit + " for column " + columnName
                                + "; supported types: " + IOTDB_TYPES);
            }
            return normalized;
        }
        return inferType(javaType, columnName);
    }

    private static String inferType(Class<?> type, String columnName) {
        if (type == boolean.class || type == Boolean.class) {
            return "BOOLEAN";
        }
        if (type == byte.class || type == Byte.class
                || type == short.class || type == Short.class
                || type == int.class || type == Integer.class) {
            return "INT32";
        }
        if (type == long.class || type == Long.class) {
            return "INT64";
        }
        if (type == float.class || type == Float.class) {
            return "FLOAT";
        }
        if (type == double.class || type == Double.class) {
            return "DOUBLE";
        }
        if (type == String.class) {
            return "STRING";
        }
        if (type == byte[].class) {
            return "BLOB";
        }
        if (type == LocalDate.class) {
            return "DATE";
        }
        if (isTimestampJavaType(type)) {
            return "TIMESTAMP";
        }
        throw new IllegalArgumentException(
                "Unsupported Java type " + type.getName() + " for IoTDB column " + columnName
                        + "; use @ColumnDefinition(definition = ...) with one of " + IOTDB_TYPES);
    }

    private static IotdbColumn findColumn(List<IotdbColumn> columns, String nameOrProperty) {
        Objects.requireNonNull(nameOrProperty, "nameOrProperty");
        for (IotdbColumn column : columns) {
            if (column.name.equalsIgnoreCase(nameOrProperty)
                    || (column.field != null && column.field.getName().equals(nameOrProperty))) {
                return column;
            }
        }
        throw new IllegalArgumentException("Unknown IoTDB column: " + nameOrProperty);
    }

    private static boolean isTimeJavaType(Class<?> type) {
        return isTimestampJavaType(type) || type == long.class || type == Long.class;
    }

    private static boolean isTimestampJavaType(Class<?> type) {
        return type == LocalDateTime.class
                || type == Instant.class
                || type == OffsetDateTime.class
                || type == ZonedDateTime.class
                || Date.class.isAssignableFrom(type);
    }

    private static List<String> rejectUnsupported(String operation, Collection<?> items) {
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }
        throw new UnsupportedOperationException(
                "The IoTDB table-model extension does not generate " + operation + " DDL");
    }

    private static void requireIotdb(IDbType dbType) {
        if (dbType == null || !IotdbDbType.NAME.equalsIgnoreCase(dbType.getName())) {
            throw new IllegalArgumentException("dbType must be IOTDB");
        }
    }

    private enum ColumnCategory {
        TIME("TIME"),
        TAG("TAG"),
        ATTRIBUTE("ATTRIBUTE"),
        FIELD("FIELD");

        private final String sql;

        ColumnCategory(String sql) {
            this.sql = sql;
        }
    }

    private static final class IotdbColumn {
        private final String name;
        private final Field field;
        private final ColumnCategory category;
        private final String dataType;

        private IotdbColumn(String name, Field field, ColumnCategory category, String dataType) {
            this.name = name;
            this.field = field;
            this.category = category;
            this.dataType = dataType;
        }
    }
}
