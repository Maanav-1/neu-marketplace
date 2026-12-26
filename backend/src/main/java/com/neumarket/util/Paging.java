package com.neumarket.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class Paging {

  public static final int MAX_PAGE_SIZE = 100;

  private Paging() {
  }

  /** A page of at most {@link #MAX_PAGE_SIZE} rows, however many the caller asked for. */
  public static Pageable of(int page, int size, Sort sort) {
    int limitedSize = Math.min(size, MAX_PAGE_SIZE);
    // The database takes the offset (page * size) as an int
    int limitedPage = Math.min(page, Integer.MAX_VALUE / limitedSize);
    return PageRequest.of(limitedPage, limitedSize, sort);
  }
}
