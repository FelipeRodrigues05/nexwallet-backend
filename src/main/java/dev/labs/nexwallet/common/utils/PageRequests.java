package dev.labs.nexwallet.common.utils;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Bounded page requests for list endpoints whose results grow over time.
 *
 * <p>The endpoints keep returning a plain JSON array (the mobile app reads them that
 * way); {@code page} and {@code size} are optional query parameters. Without them a
 * client gets the newest {@value #DEFAULT_SIZE} items instead of the whole history.
 */
public final class PageRequests {

    public static final int DEFAULT_SIZE = 50;
    public static final int MAX_SIZE = 200;
    public static final String DEFAULT_SIZE_PARAM = "50";

    /** Newest first, with the id as a tie-breaker so pages are stable. */
    public static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private PageRequests() {
    }

    public static Pageable of(int page, int size, Sort sort) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        return PageRequest.of(safePage, safeSize, sort);
    }

    public static Pageable of(int page, int size) {
        return of(page, size, Sort.unsorted());
    }
}
