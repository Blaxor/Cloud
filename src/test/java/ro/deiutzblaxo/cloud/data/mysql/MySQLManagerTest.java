package ro.deiutzblaxo.cloud.data.mysql;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ro.deiutzblaxo.cloud.expcetions.NoFoundException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MySQLManagerTest {

    private Connection connection;
    private PreparedStatement statement;
    private ResultSet resultSet;
    private MySQLManager manager;

    @BeforeEach
    void setUp() throws SQLException {
        connection = mock(Connection.class);
        statement = mock(PreparedStatement.class);
        resultSet = mock(ResultSet.class);
        MySQLConnection mySQLConnection = mock(MySQLConnection.class);
        when(mySQLConnection.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        manager = mock(MySQLManager.class, CALLS_REAL_METHODS);
        doReturn(mySQLConnection).when(manager).getConnection();
    }

    @Test
    void exists_bindsValueAndClosesResources() throws SQLException {
        when(resultSet.next()).thenReturn(true);
        String value = "x' OR '1'='1";

        assertTrue(manager.exists("PLAYERS", "NAME", value));

        verify(connection).prepareStatement("SELECT 1 FROM PLAYERS WHERE NAME = ? LIMIT 1;");
        verify(statement).setObject(1, value);
        verify(resultSet).close();
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void exists_noRow_returnsFalse() throws SQLException {
        when(resultSet.next()).thenReturn(false);

        assertFalse(manager.exists("PLAYERS", "UUID", "abc"));
        verify(resultSet).close();
        verify(statement).close();
    }

    @Test
    void exists_queryFails_returnsFalseAndClosesStatement() throws SQLException {
        when(statement.executeQuery()).thenThrow(new SQLException("boom"));

        assertFalse(manager.exists("PLAYERS", "UUID", "abc"));
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void deleteRow_bindsValue() throws SQLException {
        manager.deleteRow("PLAYERS", "UUID", "a'b");

        verify(connection).prepareStatement("DELETE FROM PLAYERS WHERE UUID = ?;");
        verify(statement).setObject(1, "a'b");
        verify(statement).execute();
        verify(statement).close();
    }

    @Test
    void get_closesResultSetAndStatement() throws Exception {
        when(resultSet.next()).thenReturn(true);
        when(resultSet.getObject("NAME", String.class)).thenReturn("Steve");

        assertEquals("Steve", manager.get("PLAYERS", "NAME", "UUID", "abc", String.class));
        verify(statement).setObject(1, "abc");
        verify(resultSet).close();
        verify(statement).close();
    }

    @Test
    void get_noRow_throwsAndClosesResources() throws SQLException {
        when(resultSet.next()).thenReturn(false);

        assertThrows(NoFoundException.class, () -> manager.get("PLAYERS", "NAME", "UUID", "abc", String.class));
        verify(resultSet).close();
        verify(statement).close();
    }

    @Test
    void getLikeString_closesResultSetAndStatement() throws Exception {
        when(resultSet.next()).thenReturn(true);
        when(resultSet.getString("UUID")).thenReturn("abc");

        assertEquals("abc", manager.getLikeString("NAMES", "NAME", "Steve", "UUID"));
        verify(resultSet).close();
        verify(statement).close();
    }

    @Test
    void insert_closesStatement() throws SQLException {
        manager.insert("PLAYERS", new String[]{"UUID", "NAME"}, new Object[]{"abc", "Steve"});

        verify(statement).setObject(1, "abc");
        verify(statement).setObject(2, "Steve");
        verify(statement).execute();
        verify(statement).close();
        verify(statement, never()).executeQuery();
    }
}
