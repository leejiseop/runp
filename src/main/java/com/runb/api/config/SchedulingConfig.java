package com.runb.api.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// @Scheduled 작업(예: 매너 점수 지연 반영 MannerscoreScheduler)을 켠다.
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
