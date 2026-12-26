package com.neumarket.repository;

/** One row of a grouped count. Ids whose count is zero have no row. */
public interface CountById {

  Long getId();

  int getTotal();
}
