package com.runb.api.modules.course.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.TooManyRequestsException;
import com.runb.api.modules.course.client.OrsClient;
import com.runb.api.modules.course.dto.WalkingRouteRequest;
import com.runb.api.modules.course.dto.WalkingRouteResponse;
import com.runb.api.modules.course.repository.RouteRateLimitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;

/**
 * 코스 직접 그리기의 보행자 경로 조회
 * 구간 길이(1km) 제한, 길이 0 구간 무시, 순환 코스 판정은 프론트가 처리하고, 서버는 경로만 돌려준다.
 */
@Service
public class WalkingRouteService {

    private final OrsClient orsClient;
    private final RouteRateLimitRepository rateLimitRepository;
    private final Clock clock;
    private final int limitPerMinute;

    public WalkingRouteService(
            OrsClient orsClient,
            RouteRateLimitRepository rateLimitRepository,
            Clock clock,
            @Value("${ors.rate-limit-per-minute}") int limitPerMinute
    ) {
        this.orsClient = orsClient;
        this.rateLimitRepository = rateLimitRepository;
        this.clock = clock;
        this.limitPerMinute = limitPerMinute;
    }

    public WalkingRouteResponse getWalkingRoute(Long memberId, WalkingRouteRequest request) {
        if (request == null || !request.isValid()) {
            throw new BadRequestException("INVALID_ROUTE_REQUEST");
        }

        // 회원별 분당 호출 제한 (ORS 한도 초과와 같은 429 로 내려서 프론트가 같은 안내를 띄운다)
        long epochMinute = clock.millis() / 60_000;
        if (rateLimitRepository.increment(memberId, epochMinute) > limitPerMinute) {
            throw new TooManyRequestsException("ROUTE_RATE_LIMIT_EXCEEDED");
        }

        return orsClient.getWalkingRoute(request.from(), request.to());
    }
}
