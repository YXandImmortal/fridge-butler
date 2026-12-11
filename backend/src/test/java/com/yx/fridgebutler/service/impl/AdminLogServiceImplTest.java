package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.admin.AdminLogQueryRequest;
import com.yx.fridgebutler.entity.SysOperLog;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.vo.PageResult;
import com.yx.fridgebutler.vo.admin.AdminLogVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminLogServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Mock
    private SysOperLogRepository sysOperLogRepository;

    @InjectMocks
    private AdminLogServiceImpl adminLogService;

    @Test
    void shouldQueryLogsWithPaginationStatusAndDateRange() {
        AdminLogQueryRequest request = new AdminLogQueryRequest();
        request.setPage(2);
        request.setSize(5);
        request.setKeyword("alice");
        request.setMethod("GET");
        request.setStatusCode(200);
        request.setStartDate("2026-12-01");
        request.setEndDate("2026-12-02");
        Instant start = LocalDate.of(2026, 12, 1).atStartOfDay(ZONE).toInstant();
        Instant end = LocalDate.of(2026, 12, 2).atTime(23, 59, 59).atZone(ZONE).toInstant();
        SysOperLog log = SysOperLog.builder()
                .id(1L).traceId("trace-1").username("alice").method("GET")
                .uri("/api/fridges").ip("127.0.0.1").statusCode(200)
                .durationMs(25).createTime(BASE_TIME).build();
        when(sysOperLogRepository.findByConditions(
                eq("alice"), eq("GET"), eq(200), eq(299), eq(start), eq(end),
                org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(log)));

        PageResult<AdminLogVO> result = adminLogService.getLogList(request);

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getList()).hasSize(1);
        assertThat(result.getList().getFirst().getTraceId()).isEqualTo("trace-1");
        assertThat(result.getList().getFirst().getCreateTime()).isEqualTo("2026-12-09 08:00:00");
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(sysOperLogRepository).findByConditions(
                eq("alice"), eq("GET"), eq(200), eq(299), eq(start), eq(end), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isEqualTo(1);
        assertThat(captor.getValue().getPageSize()).isEqualTo(5);
    }
}
