package fh.server.dao.jdbc;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * 极简数据库连接池。
 * 通过 DriverManager 建立连接，MySQL 驱动（lib/mysql-connector-j）经
 * ServiceLoader 自动加载，因此编译期无需依赖驱动 jar。
 */
public class ConnectionPool {
    private final String url;
    private final String user;
    private final String password;
    private final BlockingQueue<Connection> idle;
    private boolean closed = false;

    public ConnectionPool(String url, String user, String password, int size) throws Exception {
        this.url = url;
        this.user = user;
        this.password = password;
        this.idle = new ArrayBlockingQueue<Connection>(size);
        for (int i = 0; i < size; i++) {
            idle.add(open());
        }
    }

    private Connection open() throws Exception {
        return DriverManager.getConnection(url, user, password);
    }

    public Connection getConnection() throws Exception {
        synchronized (this) {
            if (closed) {
                throw new IllegalStateException("连接池已关闭");
            }
        }
        return idle.take();
    }

    public void release(Connection c) {
        if (c == null) {
            return;
        }
        synchronized (this) {
            if (closed) {
                try {
                    c.close();
                } catch (Exception ignored) {
                }
                return;
            }
        }
        idle.offer(c);
    }

    public synchronized void close() {
        closed = true;
        for (Connection c : idle) {
            try {
                c.close();
            } catch (Exception ignored) {
            }
        }
        idle.clear();
    }
}