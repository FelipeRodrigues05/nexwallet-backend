package dev.labs.nexwallet.common.utils;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import static org.assertj.core.api.Assertions.assertThat;

class PageRequestsTest {

    @Test
    void clampsSizeToMaximum() {
        Pageable pageable = PageRequests.of(0, 10_000);
        assertThat(pageable.getPageSize()).isEqualTo(PageRequests.MAX_SIZE);
    }

    @Test
    void replacesNonPositiveSizeAndNegativePage() {
        Pageable pageable = PageRequests.of(-3, 0);
        assertThat(pageable.getPageNumber()).isZero();
        assertThat(pageable.getPageSize()).isEqualTo(1);
    }

    @Test
    void defaultSizeParamMatchesConstant() {
        assertThat(Integer.parseInt(PageRequests.DEFAULT_SIZE_PARAM)).isEqualTo(PageRequests.DEFAULT_SIZE);
    }

    @Test
    void newestFirstSortsByCreatedAtThenId() {
        Pageable pageable = PageRequests.of(1, 20, PageRequests.NEWEST_FIRST);
        assertThat(pageable.getSort().toString()).isEqualTo("createdAt: DESC,id: DESC");
        assertThat(pageable.getOffset()).isEqualTo(20);
    }
}
