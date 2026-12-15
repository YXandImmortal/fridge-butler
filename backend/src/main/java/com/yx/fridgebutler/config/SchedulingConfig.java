package com.yx.fridgebutler.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 定时任务配置类。
 * <p>启用 Spring 的 @Scheduled 注解支持。</p>
 * <p>当前系统按单实例部署，定时任务无分布式锁；如后续多实例部署，
 * 需另行引入分布式任务锁与共享缓存/限流方案。</p>
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
