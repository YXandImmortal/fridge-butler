package com.yx.fridgebutler.job;

import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.FreshnessScoreService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FreshnessSnapshotJobTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private FreshnessScoreService freshnessScoreService;

    @InjectMocks
    private FreshnessSnapshotJob job;

    @Test
    void dailySnapshotUsesSingleFixedShanghaiDateForAllUsers() {
        SysUser first = SysUser.builder().id(1L).isDeleted(false).build();
        SysUser second = SysUser.builder().id(2L).isDeleted(false).build();
        when(sysUserRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(first, second)));

        job.dailySnapshot();

        ArgumentCaptor<LocalDate> dateCaptor = ArgumentCaptor.forClass(LocalDate.class);
        verify(freshnessScoreService).calculate(eq(1L), dateCaptor.capture());
        verify(freshnessScoreService).calculate(eq(2L), dateCaptor.capture());
        assertThat(dateCaptor.getAllValues())
                .hasSize(2)
                .containsOnly(LocalDate.now(ZONE));
        verify(freshnessScoreService, never()).calculate(anyLong());
    }
}
