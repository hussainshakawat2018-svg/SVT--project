package com.codesnipvault.svt.support;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * JDBC-backed implementation of {@link DatabaseGateway} targeting MySQL / MariaDB.
 */
public class JdbcDatabaseGateway implements DatabaseGateway {

    private final Connection connection;
    private long lastInsertId;

    public JdbcDatabaseGateway(Connection connection) {
        this.connection = connection;
    }

    @Override
    public StatementGateway prepare(String sql) throws SQLException {
        return new JdbcStatementGateway(sql);
    }

    @Override
    public long lastInsertId() {
        return lastInsertId;
    }

    @Override
    public void beginTransaction() throws SQLException {
        connection.setAutoCommit(false);
    }

    @Override
    public void commit() throws SQLException {
        try {
            connection.commit();
        } finally {
            connection.setAutoCommit(true);
        }
    }

    @Override
    public void rollBack() throws SQLException {
        try {
            connection.rollback();
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private final class JdbcStatementGateway implements StatementGateway {

        private final String sql;
        private List<Map<String, Object>> rows = List.of();
        private int cursor = 0;

        private JdbcStatementGateway(String sql) {
            this.sql = sql;
        }

        @Override
        public boolean execute(Object... params) throws SQLException {
            this.rows = new ArrayList<>();
            this.cursor = 0;

            boolean isSelect = sql.trim().toUpperCase(Locale.ROOT).startsWith("SELECT");
            try (PreparedStatement ps = isSelect
                    ? connection.prepareStatement(sql)
                    : connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

                bindParameters(ps, params);

                if (isSelect) {
                    try (ResultSet rs = ps.executeQuery()) {
                        ResultSetMetaData meta = rs.getMetaData();
                        int colCount = meta.getColumnCount();
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<>();
                            for (int i = 1; i <= colCount; i++) {
                                row.put(meta.getColumnLabel(i), rs.getObject(i));
                            }
                            rows.add(row);
                        }
                    }
                } else {
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (keys.next()) {
                            lastInsertId = keys.getLong(1);
                        }
                    }
                }
            }
            return true;
        }

        @Override
        public Map<String, Object> fetch() {
            if (cursor < rows.size()) {
                return rows.get(cursor++);
            }
            return null;
        }

        @Override
        public List<Map<String, Object>> fetchAll() {
            return new ArrayList<>(rows);
        }

        @Override
        public List<String> fetchColumnList() {
            List<String> values = new ArrayList<>(rows.size());
            for (Map<String, Object> row : rows) {
                if (row.isEmpty()) {
                    values.add(null);
                } else {
                    Object first = row.values().iterator().next();
                    values.add(first == null ? null : String.valueOf(first));
                }
            }
            return values;
        }

        @Override
        public Object fetchColumn() {
            if (rows.isEmpty()) {
                return null;
            }
            Map<String, Object> row = rows.get(0);
            if (row.isEmpty()) {
                return null;
            }
            return row.values().iterator().next();
        }

        private void bindParameters(PreparedStatement ps, Object... params) throws SQLException {
            if (params == null) {
                return;
            }
            for (int i = 0; i < params.length; i++) {
                Object val = params[i];
                int index = i + 1;
                if (val == null) {
                    ps.setNull(index, Types.VARCHAR);
                } else if (val instanceof Integer n) {
                    ps.setInt(index, n);
                } else if (val instanceof Long l) {
                    ps.setLong(index, l);
                } else if (val instanceof Boolean b) {
                    ps.setBoolean(index, b);
                } else {
                    ps.setString(index, String.valueOf(val));
                }
            }
        }
    }
}

