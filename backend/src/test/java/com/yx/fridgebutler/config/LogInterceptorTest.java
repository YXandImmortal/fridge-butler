package com.yx.fridgebutler.config;

import com.yx.fridgebutler.entity.SysOperLog;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 请求日志拦截器操作日志降噪测试。
 */
@ExtendWith(MockitoExtension.class)
class LogInterceptorTest {

    @Mock
    private SysOperLogRepository sysOperLogRepository;

    @InjectMocks
    private LogInterceptor logInterceptor;

    @Test
    void shouldSkipOperLogPersistenceForSuccessfulLightPollRequests() throws Exception {
        for (String uri : new String[]{
                "/api/notification/poll",
                "/api/notification/unread-count",
                "/api/notification/latest-important"
        }) {
            performRequest("GET", uri, 200, null);
        }

        Thread.sleep(150);
        verifyNoInteractions(sysOperLogRepository);
    }

    @Test
    void shouldPersistOperLogForPollClientError() throws Exception {
        performRequest("GET", "/api/notification/poll", 401, null);

        verify(sysOperLogRepository, timeout(2000)).save(any(SysOperLog.class));
    }

    @Test
    void shouldPersistOperLogForPollException() throws Exception {
        performRequest("GET", "/api/notification/poll", 500, new RuntimeException("boom"));

        verify(sysOperLogRepository, timeout(2000)).save(any(SysOperLog.class));
    }

    @Test
    void shouldPersistOperLogForNormalBusinessGetRequest() throws Exception {
        performRequest("GET", "/api/fridge/list", 200, null);

        verify(sysOperLogRepository, timeout(2000)).save(any(SysOperLog.class));
    }

    @Test
    void shouldPersistOperLogForNonGetPollRequest() throws Exception {
        performRequest("POST", "/api/notification/poll", 200, null);

        verify(sysOperLogRepository, timeout(2000)).save(any(SysOperLog.class));
    }

    private void performRequest(String method, String uri, int status, Exception exception) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod(method);
        request.setRequestURI(uri);
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(status);

        logInterceptor.preHandle(request, response, new Object());
        logInterceptor.afterCompletion(request, response, new Object(), exception);
    }
}
