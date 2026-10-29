package com.runb.api.modules.course.client;

import com.runb.api.exception.BadGatewayException;
import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.TooManyRequestsException;
import com.runb.api.modules.course.dto.RoutePoint;
import com.runb.api.modules.course.dto.WalkingRouteResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

/**
 * ORS(OpenRouteService) 보행자 경로 호출
 * ORS 키를 브라우저에 노출하지 않으려고 서버가 대신 호출한다. 키는 환경변수 ORS_API_KEY 로만 받는다.
 * ORS 는 좌표를 [경도, 위도] 순서로 주고받으므로 { lat, lng } 와 서로 바꿔 준다.
 *
 * 에러 → 프론트가 분기하는 message
 * - ORS error.code 2010 (근처에 보행자 도로 없음) → 400 ROUTE_POINT_NOT_FOUND
 * - ORS 429 (호출 한도 초과) → 429 ROUTE_RATE_LIMIT_EXCEEDED
 * - 그 외 ORS 오류·타임아웃·키 미설정 → 502 ROUTE_FAILED
 */
@Slf4j
@Component
public class OrsClient {

    private static final String DIRECTIONS_PATH = "/v2/directions/foot-walking/geojson";
    private static final int POINT_NOT_FOUND_CODE = 2010;

    private final RestClient restClient;
    private final String apiKey;

    public OrsClient(RestClient orsRestClient, @Value("${ors.api-key:}") String apiKey) {
        this.restClient = orsRestClient;  // 주소·타임아웃은 OrsConfig 에서 정한다
        this.apiKey = apiKey;
    }

    public WalkingRouteResponse getWalkingRoute(RoutePoint from, RoutePoint to) {
        if (apiKey.isBlank()) {
            log.error("ORS_API_KEY 가 설정되지 않아 보행자 경로를 조회할 수 없습니다.");
            throw new BadGatewayException("ROUTE_FAILED");
        }

        Map<String, Object> body = Map.of("coordinates", List.of(
                List.of(from.lng(), from.lat()),
                List.of(to.lng(), to.lat())
        ));

        OrsRouteResponse response;
        try {
            response = restClient.post()
                    .uri(DIRECTIONS_PATH)
                    .header(HttpHeaders.AUTHORIZATION, apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON, MediaType.valueOf("application/geo+json"))
                    .body(body)
                    .retrieve()
                    .body(OrsRouteResponse.class);
        } catch (RestClientResponseException e) {
            throw toRouteException(e);
        } catch (RestClientException e) {
            // 타임아웃, 연결 실패, 응답 파싱 실패
            log.warn("ORS 호출 실패: {}", e.getMessage());
            throw new BadGatewayException("ROUTE_FAILED");
        }

        return toWalkingRoute(response);
    }

    private RuntimeException toRouteException(RestClientResponseException e) {
        if (e.getStatusCode().value() == HttpStatus.TOO_MANY_REQUESTS.value()) {
            log.warn("ORS 호출 한도 초과");
            return new TooManyRequestsException("ROUTE_RATE_LIMIT_EXCEEDED");
        }
        Integer errorCode = readErrorCode(e);
        if (errorCode != null && errorCode == POINT_NOT_FOUND_CODE) {
            return new BadRequestException("ROUTE_POINT_NOT_FOUND");
        }
        log.warn("ORS 오류 응답: status={}, body={}", e.getStatusCode().value(), e.getResponseBodyAsString());
        return new BadGatewayException("ROUTE_FAILED");
    }

    // ORS 에러 본문: { "error": { "code": 2010, "message": "..." }, "info": { ... } }
    private Integer readErrorCode(RestClientResponseException e) {
        try {
            OrsErrorResponse error = e.getResponseBodyAs(OrsErrorResponse.class);
            return error == null || error.error() == null ? null : error.error().code();
        } catch (RuntimeException parseError) {
            return null;
        }
    }

    private WalkingRouteResponse toWalkingRoute(OrsRouteResponse response) {
        if (response == null || response.features() == null || response.features().isEmpty()) {
            log.warn("ORS 응답에 경로(features)가 없습니다.");
            throw new BadGatewayException("ROUTE_FAILED");
        }
        OrsFeature feature = response.features().getFirst();
        if (feature.geometry() == null || feature.geometry().coordinates() == null
                || feature.geometry().coordinates().isEmpty()) {
            log.warn("ORS 응답에 경로 좌표가 없습니다.");
            throw new BadGatewayException("ROUTE_FAILED");
        }

        // [경도, 위도] → { lat, lng }
        List<RoutePoint> coordinates = feature.geometry().coordinates().stream()
                .map(lngLat -> new RoutePoint(lngLat.get(1), lngLat.get(0)))
                .toList();

        // 같은 지점을 다시 찍으면 summary 에 distance 가 빠질 수 있어 0 으로 본다 (길이 0 구간은 프론트가 무시)
        double distanceM = feature.properties() == null || feature.properties().summary() == null
                || feature.properties().summary().distance() == null
                ? 0 : feature.properties().summary().distance();

        return new WalkingRouteResponse(coordinates, distanceM / 1000);
    }

    // ORS 응답 중 필요한 칸만 받는다 (나머지 칸은 무시)
    record OrsRouteResponse(List<OrsFeature> features) {}
    record OrsFeature(OrsGeometry geometry, OrsProperties properties) {}
    record OrsGeometry(List<List<Double>> coordinates) {}
    record OrsProperties(OrsSummary summary) {}
    record OrsSummary(Double distance) {}

    record OrsErrorResponse(OrsError error) {}
    record OrsError(Integer code, String message) {}
}
