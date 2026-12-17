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

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IotdbQueryInterceptorTest {

    @Test
    void noArgumentExecuteUsesExecuteQueryAndCachesTheResultSet() throws Exception {
        AtomicBoolean executeCalled = new AtomicBoolean();
        AtomicBoolean executeQueryCalled = new AtomicBoolean();
        ResultSet resultSet = (ResultSet) Proxy.newProxyInstance(
                ResultSet.class.getClassLoader(),
                new Class<?>[]{ResultSet.class},
                (proxy, method, args) -> null);
        PreparedStatement delegate = (PreparedStatement) Proxy.newProxyInstance(
                PreparedStatement.class.getClassLoader(),
                new Class<?>[]{PreparedStatement.class},
                (proxy, method, args) -> {
                    if ("execute".equals(method.getName())) {
                        executeCalled.set(true);
                        return false;
                    }
                    if ("executeQuery".equals(method.getName())) {
                        executeQueryCalled.set(true);
                        return resultSet;
                    }
                    return null;
                });

        PreparedStatement wrapped = IotdbQueryInterceptor.queryStatement(delegate);

        assertTrue((Boolean) wrapped.execute());
        assertSame(resultSet, wrapped.getResultSet());
        assertTrue(executeQueryCalled.get());
        assertFalse(executeCalled.get());
    }
}
