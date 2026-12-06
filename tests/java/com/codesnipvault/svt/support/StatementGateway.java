package com.codesnipvault.svt.support;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * Statement abstraction analogous to PHP PDOStatement for Mockito stubbing and JDBC execution.
 */
public interface StatementGateway {

    boolean execute(Object... params) throws SQLException;

    Map<String, Object> fetch() throws SQLException;

    List<Map<String, Object>> fetchAll() throws SQLException;

    List<String> fetchColumnList() throws SQLException;

    Object fetchColumn() throws SQLException;
}

