# Xbatis IoTDB 扩展

[English](README.md) | 中文

`xbatis-iotdb` 是面向 Apache IoTDB 2.0 表模型的小型 Xbatis 扩展。它注册
`IOTDB` 数据库类型，根据 Xbatis 实体生成 IoTDB 表 DDL，并提供 IoTDB JDBC
驱动所需的 MyBatis 预处理查询兼容处理。

本实现以 `xbatis-iotdb` 产物从 `iotdb-ecosystem/xbatis-iotdb` 仓库交付。
它是独立扩展，基于 Xbatis 的公开扩展点实现。

> **非官方项目。** 这是独立社区项目，不是 Timecho 或 Apache Software Foundation
> 的官方项目，也不与上述组织存在关联、背书或赞助关系。Apache、Apache IoTDB
> 和 IoTDB 徽标是 Apache Software Foundation 的商标。

## 功能

- 通过 Xbatis 公开的 `DbTypes.register(...)` 扩展点注册 `IOTDB` `IDbType`。
- 识别 `jdbc:iotdb:` URL，并提供只接受表模型的 URL 解析器，拒绝树模型 URL。
- 根据 `@Tag` 和 `@Attribute` 注解，以显式 `TIME`、`TAG`、`ATTRIBUTE`、
  `FIELD` 类别生成表模型 DDL。
- 在返回 DDL 之前强制校验 IoTDB 对 `TAG`、`ATTRIBUTE` 列只允许 `STRING` 的
  限制。
- 提供 `IotdbQueryInterceptor`，让 MyBatis 预处理查询对 IoTDB JDBC 使用
  `executeQuery()`。
- 不修改 Xbatis 核心，不捆绑 IoTDB JDBC 驱动。

## 兼容性与范围

- **数据模型与协议：** 通过 JDBC 访问 Apache IoTDB 2.0 **表模型**。连接 URL
  必须包含 `sql_dialect=table`。
- **Xbatis：** 基线为 1.10.9，也已用 1.10.16 验证。扩展针对
  `xbatis-ddl-auto` 1.10.2 编译。
- **JDK 与驱动：** 扩展主产物面向 Java 8。集成测试覆盖 JDK 8 下的 IoTDB
  JDBC 2.0.10，以及 JDK 17 下的 JDBC 2.0.12。
- **本版本不包含：** 树模型支持、Xbatis 内置 `DDLAuto` 对 IoTDB 的执行、
  事务、通用 ORM `UPDATE`/`DELETE` 语义、索引与序列 DDL、专用批量写入器、
  时序 ID 生成器，以及 Solon 适配器工厂。不捆绑 IoTDB JDBC 驱动。

## 必须处理的 IoTDB JDBC 行为

以下行为来自测试过的 IoTDB JDBC 表模型驱动，不是 Xbatis 能够自行检测或修正的
特性。

**预处理查询。** 测试过的驱动可能从 `PreparedStatement.execute()` 返回 `true`，
但不会通过 `getResultSet()` 暴露结果集。MyBatis 的预处理 SELECT 依赖这两个调用，
因此查询可能返回空行。每个连接 IoTDB 的 MyBatis 配置都要注册
`IotdbQueryInterceptor`：

```java
configuration.addInterceptor(new IotdbQueryInterceptor());
```

该拦截器将预处理查询改为调用 `executeQuery()`，并保持语句与结果集的所有权。
它改编自 Apache IoTDB Extras 的 `IoTDBQueryInterceptor`。请只在 IoTDB 的
SqlSessionFactory 或 MyBatis 配置上注册，不要用于无关数据库。

**列顺序。** IoTDB JDBC 按表的物理列顺序关联预处理查询的结果列，而 Xbatis 按
实体字段声明顺序生成 SELECT 列表。两者必须一致。因此，DDL 构建器按实体字段
声明顺序输出列，并忽略用于排序的 `@ColumnDefinition(index)`。推荐顺序是 time、
`TAG`、`ATTRIBUTE`、`FIELD`，但真正的规则是物理表列顺序必须与实体声明顺序一致。
新增列必须追加在实体末尾；重新排列已有列必须重建表。

**时间值与精度。** 示例使用 `Long`，值为服务端当前时间精度下的 tick。测试过的
驱动中，MyBatis 默认的 `LocalDateTimeTypeHandler` 会通过 `setObject(...)` 传入
`LocalDateTime`，表模型驱动会拒绝该调用。请使用 `Long` tick，或注册调用驱动所
支持的 timestamp 方法的类型处理器。扩展不做时间单位换算。

**写入结果行数。** 即使写入成功，IoTDB JDBC 驱动也可能返回 `-1` 作为影响行数。
不要以正数返回值作为成功依据；以抛出的异常判断失败。

## 依赖

在项目发布到 Maven 仓库前，先在当前工作副本构建并安装：

```bash
mvn clean install
```

然后在应用中添加：

```xml
<dependency>
    <groupId>io.github.iotdb-ecosystem</groupId>
    <artifactId>xbatis-iotdb</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

应用还需显式加入 Xbatis 宿主依赖（例如 Solon 使用
`xbatis-solon-plugin`）和 IoTDB JDBC 驱动。所有 `cn.xbatis` 组件请保持同一
Xbatis 版本。驱动不包含在本扩展中。

## 快速开始

### 在 Xbatis 解析数据源之前注册

在 Xbatis 创建 MyBatis 配置前调用这两个方法：

```java
IotdbSupport.initialize();
IotdbSupport.installTableOnlyParser();
```

`initialize()` 是幂等的，用于注册 `IOTDB` 类型。`installTableOnlyParser()` 安装
`IotdbDbTypeParser`，用于拒绝树模型的 `jdbc:iotdb:` URL。Xbatis 的全局解析器
只能设置一次，因此如果其他解析器已经生效，该方法会失败。不安装时，Xbatis 默认
解析器会同时把树模型和表模型都识别为 `IOTDB`。

在同一个 MyBatis 配置中注册 `IotdbQueryInterceptor`。使用
`mybatis-solon-plugin` 的 Solon 应用示例如下：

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

数据源名称（`iotdb`）必须与 `mybatis` 下的节名称一致。请勿为本扩展配置
`mybatis.*.ddlAuto`；本扩展不支持自动 DDL 执行（见下文）。

Spring Boot 或普通 MyBatis/Xbatis 项目请在创建 `SqlSessionFactory` 前调用上述
两个支持方法，并把拦截器注册为 MyBatis 插件（例如通过 `Interceptor` Bean 或
`<plugin>` 元素）。

### 定义实体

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

    // getter 和 setter
}
```

必须恰好有一个 `@TableId` 字段，其物理列名必须是 `time`，且时间字段类型必须是
时间类 Java 类型或 `Long`。该字段不接受 `IdAutoType.AUTO` 和 `IdAutoType.SQL`；
请使用 `IdAutoType.NONE` 并显式提供 tick 值，或使用自定义 `GENERATOR`。其他
字段是普通的 `TAG`、`ATTRIBUTE` 或 `FIELD` 列。每个字段最多标注一个类别；未标注
的非时间字段默认为 `FIELD`。

`TAG` 和 `ATTRIBUTE` 字段必须是 `String` 字段，并解析为 `STRING` 数据类型。构建器
会在返回 DDL 前拒绝其他 Java 类型或 DDL 类型，且不会转换 TAG 或 ATTRIBUTE 的值。

字段声明顺序要与物理表列顺序一致。上面的示例采用推荐的常规顺序。

### Mapper、写入与查询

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

`limit(offset, size)` 对应 IoTDB 的 `LIMIT size OFFSET offset`。上述 tick 值假定
服务端为毫秒精度。

## DDL 生成

```java
DDLBuilder ddlBuilder = IotdbSupport.getDDLBuilder();
List<String> createSql = ddlBuilder.createTableSqlList(
        IotdbDbType.IOTDB, DeviceReading.class);
```

对上面的实体会生成：

```sql
CREATE TABLE IF NOT EXISTS device_reading ("time" TIMESTAMP TIME, device_id STRING TAG, model STRING ATTRIBUTE, temperature DOUBLE FIELD, humidity INT32 FIELD, alarm BOOLEAN FIELD)
```

在类末尾追加新的实体字段，然后生成只追加列的 ALTER 语句：

```java
@Table("device_reading")
public class DeviceReading {
    // 现有字段，保持现有顺序……
    private Double pressure;
}

List<String> alterSql = ddlBuilder.addColumnSqlList(
        IotdbDbType.IOTDB, DeviceReading.class, "pressure");
// ALTER TABLE device_reading ADD COLUMN IF NOT EXISTS pressure DOUBLE FIELD
```

用 JDBC 或迁移工具执行生成的语句。扩展有意不安装 Solon 自动 DDL 适配器，也不
支持 Xbatis 内置的 `DDLAuto` 执行：在测试过的驱动上，`xbatis-ddl-auto` 使用的
某些 `DatabaseMetaData` 调用会返回 `null` 结果集。请改用构建器生成的 SQL，或
自行接入迁移执行器。

**类型。** 推断的 IoTDB 类型如下：

| Java 类型 | IoTDB 类型 |
|---|---|
| `boolean` / `Boolean` | `BOOLEAN` |
| `byte`、`short`、`int` 及其包装类型 | `INT32` |
| `long` / `Long`（非时间列） | `INT64` |
| `float` / `Float` | `FLOAT` |
| `double` / `Double` | `DOUBLE` |
| `String` | `STRING` |
| `byte[]` | `BLOB` |
| `LocalDate` | `DATE` |
| 时间类类型 | `TIMESTAMP` |

可用 `@ColumnDefinition(definition = "...")` 覆盖类型。允许的显式类型为
`BOOLEAN`、`INT32`、`INT64`、`FLOAT`、`DOUBLE`、`TEXT`、`STRING`、`BLOB`、
`TIMESTAMP`、`DATE`。其他 `@ColumnDefinition` 属性（可空、默认值、唯一、注释、
长度/精度/小数位以及 `index` 排序）不会输出到 IoTDB。`DATE` 和 `BLOB` 值可能需要
驱动支持的类型处理器；本版本不提供。

上表描述的是 `FIELD` 列与时间列的类型。`TAG` 和 `ATTRIBUTE` 列只允许
`STRING`；即使通过显式定义指定其他类型也会被拒绝。

## 限制

- **仅支持表模型。** 树模型使用不同的 SQL 语义，不受支持。如必须拒绝树模型 URL，
  请安装 `IotdbDbTypeParser`。
- **不支持自动 DDL 执行。** 请将 `IotdbDDLBuilder` 的输出交给迁移执行器。本扩展
  不提供 Solon 适配器工厂。
- **不支持事务和通用按行 ORM 写入。** IoTDB 在这里没有关系型事务或代理主键语义。
  表键涉及时间列和 TAG 列；只以 `@TableId` 时间列为条件的 Xbatis 更新/删除可能
  影响多个设备。请使用显式 SQL/XML 执行更新和删除。
- **仅追加式模式演进。** IoTDB 通过追加方式新增列。新字段请加在实体末尾；如需
  调整列顺序，必须重建表。
- **未包含写入辅助工具。** 标准 Xbatis Mapper 写入可用，但本版本不提供专用批量
  写入器或 ID 生成器。影响行数可能为 `-1`，请以异常判断失败。
- **依赖列顺序。** 如果物理表没有按预期列顺序创建，在测试过的 IoTDB JDBC 预处理
  查询路径下可能读出错位的数据。请重建该表，或让物理列顺序与实体一致。

## 构建与测试

要求：Maven 3.8.6+ 和 JDK 8+。扩展按 Java 8 编译。

```bash
mvn clean verify
```

默认构建运行 25 个单元测试，并生成 jar 和 sources jar。CI 在 JDK 8 和 17 上，分别
用 Xbatis 1.10.9 与 1.10.16 运行单元测试。

可选的集成测试需要运行中的 IoTDB 表模型服务和已存在的数据库。URL 必须包含该
数据库以及 `sql_dialect=table`：

```bash
export IOTDB_JDBC_URL='jdbc:iotdb://127.0.0.1:6667/iotdb_it?sql_dialect=table'
export IOTDB_USERNAME='root'
export IOTDB_PASSWORD='root'

# JDK 8 + IoTDB JDBC 2.0.10
mvn -Pintegration-tests verify

# JDK 17 + IoTDB JDBC 2.0.12
mvn -Pintegration-tests verify -Diotdb.jdbc.version=2.0.12
```

测试会在所选数据库中创建并删除表 `device_reading` 和 `iotdb_it_evolution`。
不要对共享或生产数据库运行。通过端口映射访问 IoTDB 容器时，其 `dn_rpc_address`
必须能从宿主机访问（例如 `0.0.0.0`）。

可选测试覆盖生成 DDL 的执行、Xbatis 写入、时间范围与 TAG 过滤查询、多列排序、
同一时间戳分页、追加式 DDL 以及查询拦截器。未设置 `IOTDB_JDBC_URL` 或其未选择
表模型方言时，这些测试会被跳过。

## 项目结构

```text
src/main/java/io/github/iotdbecosystem/xbatis/iotdb/
├── IotdbDbType.java              # IOTDB IDbType
├── IotdbDbTypeParser.java        # 只接受表模型的 JDBC URL 解析器
├── IotdbSupport.java             # 注册与 DDL 构建器入口
├── IotdbQueryInterceptor.java    # 预处理查询兼容拦截器
├── annotation/Tag.java           # TAG 列类别
├── annotation/Attribute.java     # ATTRIBUTE 列类别
└── ddl/IotdbDDLBuilder.java      # 表模型 DDL 生成
```

## 许可证与归属

Apache-2.0。见 [LICENSE](LICENSE) 和 [NOTICE](NOTICE)。NOTICE 保留扩展骨架与
Xbatis 集成方式的既有版权归属。`IotdbQueryInterceptor` 改编自 Apache IoTDB
Extras。改编作品的 Apache-2.0 许可证文本见
[licenses/Apache-2.0.txt](licenses/Apache-2.0.txt)。
