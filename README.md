# Xbatis IoTDB Extension

English | [中文](README_ZH.md)

`xbatis-iotdb` is a small Xbatis extension for the Apache IoTDB 2.0 table
model. It registers an `IOTDB` Xbatis database type, generates IoTDB table DDL
from Xbatis entities, and supplies the MyBatis prepared-query workaround
required by the IoTDB JDBC driver.

It is delivered from the `iotdb-ecosystem/xbatis-iotdb` repository as the
`xbatis-iotdb` artifact. It is a standalone extension built against Xbatis'
public extension points.

> **Not an official project.** This is an independent community project. It is
> not an official project of Timecho or the Apache Software Foundation, and it
> is not affiliated with, endorsed by, or sponsored by either organization.
> Apache, Apache IoTDB and the IoTDB logo are trademarks of the Apache Software
> Foundation.

## Features

- Registers an `IOTDB` `IDbType` through Xbatis' public
  `DbTypes.register(...)` extension point.
- Recognizes `jdbc:iotdb:` URLs and supplies a table-model-only URL parser that
  rejects tree-model URLs.
- Builds table-model DDL with explicit `TIME`, `TAG`, `ATTRIBUTE` and `FIELD`
  categories from `@Tag` and `@Attribute` entity annotations.
- Enforces IoTDB's `STRING`-only rule for `TAG` and `ATTRIBUTE` columns before
  returning DDL.
- Provides `IotdbQueryInterceptor`, which makes MyBatis prepared queries use
  `executeQuery()` on IoTDB JDBC.
- Keeps the implementation outside Xbatis core and does not bundle the IoTDB
  JDBC driver.

## Compatibility and scope

- **Data model and protocol:** Apache IoTDB 2.0 **Table model** through JDBC.
  A connection URL must contain `sql_dialect=table`.
- **Xbatis:** 1.10.9 baseline, also verified with 1.10.16. The extension builds
  against `xbatis-ddl-auto` 1.10.2.
- **JDK and driver:** the extension main artifact targets Java 8. It was
  integration-tested with IoTDB JDBC 2.0.10 on JDK 8 and JDBC 2.0.12 on JDK 17.
- **Not included in this release:** Tree model support, Xbatis' built-in
  `DDLAuto` execution against IoTDB, transactions, generic ORM `UPDATE`/`DELETE`
  support, index/sequence DDL, a dedicated batch writer, a time-series ID
  generator, and a Solon adapter factory. The IoTDB JDBC driver is not bundled.

## Required IoTDB JDBC behavior

These are properties of the tested IoTDB JDBC table-model driver, not features
that Xbatis can detect or correct by itself.

**Prepared queries.** The tested drivers can return `true` from
`PreparedStatement.execute()` without exposing the result set through
`getResultSet()`. MyBatis uses those calls for prepared SELECT statements, which
can make a query return no rows. Register `IotdbQueryInterceptor` on every
MyBatis configuration used for IoTDB:

```java
configuration.addInterceptor(new IotdbQueryInterceptor());
```

The interceptor routes prepared queries through `executeQuery()` and preserves
statement/result ownership. It is adapted from Apache IoTDB Extras'
`IoTDBQueryInterceptor`. Register it only on the IoTDB SqlSessionFactory or
MyBatis configuration, not for unrelated databases.

**Column order.** IoTDB JDBC associates prepared-query result columns with the
physical table column order, while Xbatis generates SELECT lists in entity field
declaration order. Those two orders must match. The DDL builder therefore emits
columns in entity declaration order and ignores `@ColumnDefinition(index)` for
column ordering. A conventional order is time, `TAG`s, `ATTRIBUTE`s, then
`FIELD`s, but the actual rule is that the physical table order must match the
entity declaration order. New columns must be appended at the end of the
entity; rearranging existing columns requires rebuilding the table.

**Time values and precision.** The examples use `Long` values containing ticks
in the server's configured time precision. With the tested drivers, MyBatis'
default `LocalDateTimeTypeHandler` passes a `LocalDateTime` through
`setObject(...)`, which the table-model driver rejects. Use `Long` ticks or
register a type handler that calls a driver-supported timestamp method. The
extension does not convert timestamp units.

**Write result counts.** The IoTDB JDBC driver can report `-1` as an affected-row
count even after a successful write. Do not use a positive return value as the
success criterion; treat thrown exceptions as failures.

## Dependency

Until the project is published to a Maven repository, build and install it from
this checkout:

```bash
mvn clean install
```

Then add it to your application:

```xml
<dependency>
    <groupId>io.github.iotdb-ecosystem</groupId>
    <artifactId>xbatis-iotdb</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

Add the Xbatis host dependencies for your application (for example
`xbatis-solon-plugin` for Solon) and the IoTDB JDBC driver explicitly. Keep all
`cn.xbatis` artifacts on the same Xbatis version. The driver is not included in
this extension.

## Quick start

### Register before Xbatis resolves the data source

Call both methods before Xbatis builds its MyBatis configuration:

```java
IotdbSupport.initialize();
IotdbSupport.installTableOnlyParser();
```

`initialize()` is idempotent and registers the `IOTDB` type.
`installTableOnlyParser()` installs `IotdbDbTypeParser`, which rejects
tree-model `jdbc:iotdb:` URLs. Xbatis permits its global parser to be set only
once, so this method fails if another parser is already active. If you do not
install it, the default Xbatis parser treats both IoTDB models as `IOTDB`.

Register `IotdbQueryInterceptor` in the same MyBatis configuration. For a
Solon application using `mybatis-solon-plugin`, for example:

```java
public static void main(String[] args) {
    IotdbSupport.initialize();
    IotdbSupport.installTableOnlyParser();
    Solon.start(App.class, args);
}
```

```yaml
solon:
  dataSources:
    iotdb!:
      type: com.zaxxer.hikari.HikariDataSource
      driverClassName: org.apache.iotdb.jdbc.IoTDBDriver
      jdbcUrl: "jdbc:iotdb://127.0.0.1:6667/iotdb?sql_dialect=table"
      username: root
      password: root

mybatis:
  iotdb:
    mappers:
      - "com.example.mapper"
    plugins:
      - class: io.github.iotdbecosystem.xbatis.iotdb.IotdbQueryInterceptor
```

The data source name (`iotdb`) must match the `mybatis` section name. Do not
configure `mybatis.*.ddlAuto` for this extension; automatic DDL execution is
not supported (see below).

For a Spring Boot or plain MyBatis/Xbatis setup, run the two support calls
before creating the `SqlSessionFactory` and register the interceptor as a
MyBatis plugin (for example with an `Interceptor` bean or a `<plugin>` element).

### Define an entity

```java
import cn.xbatis.db.IdAutoType;
import cn.xbatis.db.annotations.Table;
import cn.xbatis.db.annotations.TableField;
import cn.xbatis.db.annotations.TableId;
import io.github.iotdbecosystem.xbatis.iotdb.annotation.Attribute;
import io.github.iotdbecosystem.xbatis.iotdb.annotation.Tag;

@Table("device_reading")
public class DeviceReading {

    @TableId(IdAutoType.NONE)
    private Long time;

    @Tag
    @TableField("device_id")
    private String deviceId;

    @Attribute
    private String model;

    private Double temperature;
    private Integer humidity;
    private Boolean alarm;

    // getters and setters
}
```

There must be exactly one `@TableId` field, its physical column must be named
`time`, and the time field must be a timestamp-like Java type or `Long`.
`IdAutoType.AUTO` and `IdAutoType.SQL` are rejected for that field; use
`IdAutoType.NONE` and provide the tick value, or a custom `GENERATOR`. Other
fields are ordinary `TAG`, `ATTRIBUTE` or `FIELD` columns. Annotate at most one
category per field; unmarked non-time fields become `FIELD`.

`TAG` and `ATTRIBUTE` fields must be `String` fields and resolve to the
`STRING` data type. The builder rejects other Java or DDL types before returning
DDL; it does not convert TAG or ATTRIBUTE values.

Keep the field declaration order aligned with the physical table order. The
sample above uses the recommended conventional order.

### Mapper, inserts and queries

```java
@Mapper
public interface DeviceReadingMapper extends MybatisMapper<DeviceReading> {
}
```

```java
DeviceReading reading = new DeviceReading();
reading.setTime(1767225600000L);
reading.setDeviceId("device-1");
reading.setModel("model-a");
reading.setTemperature(21.5);
reading.setHumidity(50);
reading.setAlarm(false);
mapper.save(reading);

long fromTick = 1767225600000L;
long toTick = fromTick + 60_000L;
List<DeviceReading> rows = QueryChain.of(mapper)
        .gte(DeviceReading::getTime, fromTick)
        .lt(DeviceReading::getTime, toTick)
        .eq(DeviceReading::getDeviceId, "device-1")
        .orderByAsc(DeviceReading::getTime, DeviceReading::getDeviceId)
        .limit(0, 100)
        .list();
```

`limit(offset, size)` maps to IoTDB's `LIMIT size OFFSET offset`. Tick values
above assume millisecond server precision.

## DDL generation

```java
DDLBuilder ddlBuilder = IotdbSupport.getDDLBuilder();
List<String> createSql = ddlBuilder.createTableSqlList(
        IotdbDbType.IOTDB, DeviceReading.class);
```

For the entity above this produces:

```sql
CREATE TABLE IF NOT EXISTS device_reading ("time" TIMESTAMP TIME, device_id STRING TAG, model STRING ATTRIBUTE, temperature DOUBLE FIELD, humidity INT32 FIELD, alarm BOOLEAN FIELD)
```

Add a new entity field at the end of the class, then generate its append-only
ALTER statement:

```java
@Table("device_reading")
public class DeviceReading {
    // existing fields, in the existing order ...
    private Double pressure;
}

List<String> alterSql = ddlBuilder.addColumnSqlList(
        IotdbDbType.IOTDB, DeviceReading.class, "pressure");
// ALTER TABLE device_reading ADD COLUMN IF NOT EXISTS pressure DOUBLE FIELD
```

Execute the generated statements with JDBC or your migration tool. The
extension deliberately does not install a Solon auto-DDL adapter and does not
support Xbatis' built-in `DDLAuto` execution: with the tested drivers, some
`DatabaseMetaData` calls used by `xbatis-ddl-auto` can return `null` result
sets. Use the builder's SQL generation instead, or supply your own migration
runner.

**Types.** Inferred IoTDB types are:

| Java type | IoTDB type |
|---|---|
| `boolean` / `Boolean` | `BOOLEAN` |
| `byte`, `short`, `int` and wrappers | `INT32` |
| `long` / `Long` (non-time) | `INT64` |
| `float` / `Float` | `FLOAT` |
| `double` / `Double` | `DOUBLE` |
| `String` | `STRING` |
| `byte[]` | `BLOB` |
| `LocalDate` | `DATE` |
| timestamp-like types | `TIMESTAMP` |

Use `@ColumnDefinition(definition = "...")` to override a type. Allowed explicit
types are `BOOLEAN`, `INT32`, `INT64`, `FLOAT`, `DOUBLE`, `TEXT`, `STRING`,
`BLOB`, `TIMESTAMP` and `DATE`. Other `@ColumnDefinition` attributes (nullable,
default, unique, comment, length/precision/scale, and `index` ordering) are not
emitted for IoTDB. `DATE` and `BLOB` values may require type handlers supported
by the JDBC driver; this release does not supply them.

The type table above describes `FIELD` and time columns. `TAG` and `ATTRIBUTE`
columns are restricted to `STRING`; other types are rejected even if supplied
through an explicit definition.

## Limitations

- **Table model only.** The tree model uses different SQL semantics and is not
  supported. Install `IotdbDbTypeParser` if tree-model URLs must be rejected.
- **Automatic DDL execution is not supported.** Use `IotdbDDLBuilder` output with
  a migration runner. This extension does not provide a Solon adapter factory.
- **No transactions or generic row-level ORM writes.** IoTDB has no relational
  transaction or surrogate primary key semantics here. The table key involves
  the time column and TAG columns; an Xbatis update/delete keyed only on the
  `@TableId` time can affect multiple devices. Use explicit SQL/XML for updates
  and deletes.
- **Append-only schema evolution.** New columns are appended by IoTDB. Add new
  entity fields at the end; rebuild the table if columns must be reordered.
- **Write helpers are not included.** Standard Xbatis mapper inserts work, but
  this release does not provide a specialized batch writer or ID generator.
  Affected-row counts may be `-1`; rely on exceptions.
- **Column order dependency.** A physical table not created with the expected
  column order can return misaligned values through the tested IoTDB JDBC
  prepared-query path. Recreate such a table or align its column order.

## Build and test

Requirements: Maven 3.8.6+ and JDK 8+. The extension compiles for Java 8.

```bash
mvn clean verify
```

The default build runs 25 unit tests and builds the jar and sources jar. CI runs
unit tests on JDK 8 and 17 with Xbatis 1.10.9 and 1.10.16.

The opt-in integration tests require a running IoTDB table-model server and an
existing database. The URL must contain that database and
`sql_dialect=table`:

```bash
export IOTDB_JDBC_URL='jdbc:iotdb://127.0.0.1:6667/iotdb_it?sql_dialect=table'
export IOTDB_USERNAME='root'
export IOTDB_PASSWORD='root'

# IoTDB JDBC 2.0.10 on JDK 8
mvn -Pintegration-tests verify

# IoTDB JDBC 2.0.12 on JDK 17
mvn -Pintegration-tests verify -Diotdb.jdbc.version=2.0.12
```

The tests create and drop the tables `device_reading` and `iotdb_it_evolution`
in the selected database. Do not run them against a shared or production
database. When an IoTDB container is reached through a mapped port, its
`dn_rpc_address` must be reachable from the host (for example `0.0.0.0`).

The opt-in tests cover generated DDL execution, Xbatis inserts, time-range and
TAG-filtered queries, multi-column ordering, same-timestamp pagination, append
DDL, and the query interceptor. They are skipped when `IOTDB_JDBC_URL` is not
set or does not select the table dialect.

## Project layout

```text
src/main/java/io/github/iotdbecosystem/xbatis/iotdb/
├── IotdbDbType.java              # IOTDB IDbType
├── IotdbDbTypeParser.java        # Table-model-only JDBC URL parser
├── IotdbSupport.java             # Registration and DDL builder access
├── IotdbQueryInterceptor.java    # Prepared-query workaround
├── annotation/Tag.java           # TAG column category
├── annotation/Attribute.java     # ATTRIBUTE column category
└── ddl/IotdbDDLBuilder.java      # Table-model DDL generation
```

## License and attribution

Apache-2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE). NOTICE records the
retained prior-work copyright attribution for the extension scaffolding and
Xbatis integration approach. `IotdbQueryInterceptor` is adapted from Apache
IoTDB Extras. The Apache-2.0 license text for the adapted work is in
[licenses/Apache-2.0.txt](licenses/Apache-2.0.txt).
