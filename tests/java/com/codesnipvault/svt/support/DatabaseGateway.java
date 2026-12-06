package com.codesnipvault.svt.support;

import java.sql.SQLException;

/**
 * Database gateway abstraction analogous to PHP PDO for Mockito stubbing and JDBC execution.
 */
public interface DatabaseGateway {

    StatementGateway prepare(String sql) throws SQLException;

    long lastInsertId() throws SQLException;

    void beginTransaction() throws SQLException;

    void commit() throws SQLException;

    void rollBack() throws SQLException;
}

