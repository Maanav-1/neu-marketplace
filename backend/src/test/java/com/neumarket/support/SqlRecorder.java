package com.neumarket.support;

import org.hibernate.resource.jdbc.spi.StatementInspector;

import java.util.ArrayList;
import java.util.List;

/**
 * Records the SQL that Hibernate runs on the current thread. MockMvc handles a request on the
 * test's own thread, so background jobs do not disturb the result.
 */
public class SqlRecorder implements StatementInspector {

  private static final ThreadLocal<List<String>> RECORDED = new ThreadLocal<>();

  public interface Action {
    void run() throws Exception;
  }

  public static List<String> record(Action action) throws Exception {
    List<String> statements = new ArrayList<>();
    RECORDED.set(statements);
    try {
      action.run();
    } finally {
      RECORDED.remove();
    }
    return statements;
  }

  @Override
  public String inspect(String sql) {
    if (RECORDED.get() != null) {
      RECORDED.get().add(sql);
    }
    return sql;
  }
}
