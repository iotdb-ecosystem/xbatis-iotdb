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
package io.github.iotdbecosystem.xbatis.iotdb.integration;

import cn.xbatis.core.mybatis.configuration.MybatisConfiguration;
import cn.xbatis.core.sql.executor.chain.QueryChain;
import cn.xbatis.db.IdAutoType;
import cn.xbatis.db.annotations.Table;
import cn.xbatis.db.annotations.TableField;
import cn.xbatis.db.annotations.TableId;
import cn.xbatis.ddl.auto.DDLBuilder;
import io.github.iotdbecosystem.xbatis.iotdb.IotdbSupport;
import io.github.iotdbecosystem.xbatis.iotdb.IotdbDbType;
import io.github.iotdbecosystem.xbatis.iotdb.IotdbQueryInterceptor;
import io.github.iotdbecosystem.xbatis.iotdb.annotation.Attribute;
import io.github.iotdbecosystem.xbatis.iotdb.annotation.Tag;
import io.github.iotdbecosystem.xbatis.iotdb.model.DeviceReading;
import org.apache.ibatis.datasource.pooled.PooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.defaults.DefaultSqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Opt-in integration test for an IoTDB 2.0 table-model server.
 *
 * <p>Set {@code IOTDB_JDBC_URL} to a table-model URL including a database,
 * for example {@code jdbc:iotdb://127.0.0.1:6667/iotdb_it?sql_dialect=table}.
 * {@code IOTDB_USERNAME} and {@code IOTDB_PASSWORD} default to root/root.</p>
 */
@EnabledIfEnvironmentVariable(named = "IOTDB_JDBC_URL",
        matches = "(?i)jdbc:iotdb:.*sql_dialect=table.*")
class IotdbTableIntegrationTest {

    private static final String EVOLUTION_TABLE = "iotdb_it_evolution";

    private static PooledDataSource dataSource;
    private static SqlSessionFactory sessionFactory;

    @BeforeAll
    static void setUp() {
        IotdbSupport.initialize();
        IotdbSupport.installTableOnlyParser();
        String jdbcUrl = requireEnv("IOTDB_JDBC_URL");
        String username = envOrDefault("IOTDB_USERNAME", "root");
        String password = envOrDefault("IOTDB_PASSWORD", "root");

        dataSource = new PooledDataSource();
        dataSource.setDriver("org.apache.iotdb.jdbc.IoTDBDriver");
        dataSource.setUrl(jdbcUrl);
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        dataSource.setDefaultAutoCommit(true);

        Environment environment = new Environment(
                "xbatis-iotdb-it", new JdbcTransactionFactory(), dataSource);
        MybatisConfiguration configuration = new MybatisConfiguration(environment);
        configuration.onInit();
        configuration.addInterceptor(new IotdbQueryInterceptor());
        configuration.addMapper(IotdbDeviceReadingMapper.class);
        sessionFactory = new DefaultSqlSessionFactory(configuration);
    }

    @AfterAll
    static void tearDown() throws Exception {
        if (dataSource != null) {
            dropTable("device_reading");
            dropTable(EVOLUTION_TABLE);
            dataSource.forceCloseAll();
        }
    }

    @Test
    void generatedDdlCreatesTableAndXbatisQueriesTableModelRows() throws Exception {
        dropTable("device_reading");
        DDLBuilder ddlBuilder = IotdbSupport.getDDLBuilder();
        execute(ddlBuilder.createTableSqlList(IotdbDbType.IOTDB, DeviceReading.class));

        long t0 = 1767225600000L;
        long t1 = t0 + 60_000L;
        long t2 = t0 + 120_000L;

        try (SqlSession session = sessionFactory.openSession(true)) {
            IotdbDeviceReadingMapper mapper = session.getMapper(IotdbDeviceReadingMapper.class);
            mapper.save(reading(t0, "d1", 10.0));
            mapper.save(reading(t0, "d2", 20.0));
            mapper.save(reading(t1, "d1", 11.0));
            mapper.save(reading(t2, "d1", 12.0));
        }

        try (SqlSession session = sessionFactory.openSession(true)) {
            IotdbDeviceReadingMapper mapper = session.getMapper(IotdbDeviceReadingMapper.class);

            List<DeviceReading> sameTime = QueryChain.of(mapper)
                    .eq(DeviceReading::getTime, t0)
                    .orderByAsc(DeviceReading::getTime, DeviceReading::getDeviceId)
                    .list();
            assertEquals(2, sameTime.size());
            assertEquals("d1", sameTime.get(0).getDeviceId());
            assertEquals("d2", sameTime.get(1).getDeviceId());

            List<DeviceReading> firstPage = QueryChain.of(mapper)
                    .eq(DeviceReading::getTime, t0)
                    .orderByAsc(DeviceReading::getTime, DeviceReading::getDeviceId)
                    .limit(0, 1)
                    .list();
            List<DeviceReading> secondPage = QueryChain.of(mapper)
                    .eq(DeviceReading::getTime, t0)
                    .orderByAsc(DeviceReading::getTime, DeviceReading::getDeviceId)
                    .limit(1, 1)
                    .list();
            assertEquals(1, firstPage.size());
            assertEquals(1, secondPage.size());
            assertEquals("d1", firstPage.get(0).getDeviceId());
            assertEquals("d2", secondPage.get(0).getDeviceId());

            List<DeviceReading> d1Rows = QueryChain.of(mapper)
                    .eq(DeviceReading::getDeviceId, "d1")
                    .gte(DeviceReading::getTime, t0)
                    .orderByAsc(DeviceReading::getTime)
                    .limit(1, 2)
                    .list();
            assertEquals(2, d1Rows.size());
            assertNotNull(d1Rows.get(0).getTime());
            assertEquals(11.0, d1Rows.get(0).getTemperature());
            assertEquals(12.0, d1Rows.get(1).getTemperature());
        }
    }

    @Test
    void generatedAlterAddsMissingAttributeColumn() throws Exception {
        dropTable(EVOLUTION_TABLE);
        DDLBuilder ddlBuilder = IotdbSupport.getDDLBuilder();
        execute(ddlBuilder.createTableSqlList(IotdbDbType.IOTDB, EvolutionV1.class));
        execute(ddlBuilder.addColumnSqlList(IotdbDbType.IOTDB, EvolutionV2.class, "model"));

        try (Connection connection = dataSource.getConnection();
             PreparedStatement insert = connection.prepareStatement(
                     "INSERT INTO " + EVOLUTION_TABLE
                             + "(device_id, time, temperature, model) VALUES (?, ?, ?, ?)")) {
            insert.setString(1, "d1");
            insert.setTimestamp(2, Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 0, 0)));
            insert.setDouble(3, 12.5);
            insert.setString(4, "model-x");
            insert.executeUpdate();
        }

        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(
                     "SELECT model FROM " + EVOLUTION_TABLE)) {
            assertEquals(true, resultSet.next());
            assertEquals("model-x", resultSet.getString(1));
        }
    }

    private static DeviceReading reading(long time, String deviceId, Double temperature) {
        DeviceReading reading = new DeviceReading();
        reading.setTime(time);
        reading.setDeviceId(deviceId);
        reading.setModel("model");
        reading.setTemperature(temperature);
        reading.setHumidity(50);
        reading.setAlarm(false);
        return reading;
    }

    private static void dropTable(String table) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS " + table);
        }
    }

    private static void execute(List<String> sqlList) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            for (String sql : sqlList) {
                statement.execute(sql);
            }
        }
    }

    private static String requireEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException("Environment variable " + name + " is required");
        }
        return value;
    }

    private static String envOrDefault(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.trim().isEmpty() ? defaultValue : value;
    }

    @Table(EVOLUTION_TABLE)
    static class EvolutionV1 {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Tag
        @TableField("device_id")
        private String deviceId;

        private Double temperature;
    }

    @Table(EVOLUTION_TABLE)
    static class EvolutionV2 {
        @TableId(IdAutoType.NONE)
        private LocalDateTime time;

        @Tag
        @TableField("device_id")
        private String deviceId;

        private Double temperature;

        @Attribute
        private String model;
    }

}
