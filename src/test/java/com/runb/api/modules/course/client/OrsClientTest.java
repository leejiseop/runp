package com.runb.api.modules.course.client;

import com.runb.api.exception.BadGatewayException;
import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.TooManyRequestsException;
import com.runb.api.modules.course.dto.RoutePoint;
import com.runb.api.modules.course.dto.WalkingRouteResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OrsClientTest {

    private static final String URL = "https://ors.test/v2/directions/foot-walking/geojson";
    private static final RoutePoint FROM = new RoutePoint(37.5284, 126.9326);
    private static final RoutePoint TO = new RoutePoint(37.5300, 126.9290);

    private MockRestServiceServer server;
    private OrsClient orsClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://ors.test");
        server = MockRestServiceServer.bindTo(builder).build();
        orsClient = new OrsClient(builder.build(), "test-key");
    }

    @Test
    void 경도_위도_순서로_요청하고_응답을_lat_lng와_km로_바꾼다() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "test-key"))
                .andExpect(content().json("{\"coordinates\":[[126.9326,37.5284],[126.929,37.53]]}"))
                .andRespond(withSuccess("""
                        {"type":"FeatureCollection","features":[{"type":"Feature",
                          "properties":{"summary":{"distance":420.0,"duration":302.4}},
                          "geometry":{"type":"LineString","coordinates":[[126.93262,37.52841],[126.93,37.529],[126.92905,37.53001]]}}]}
                        """, MediaType.APPLICATION_JSON));

        WalkingRouteResponse route = orsClient.getWalkingRoute(FROM, TO);

        assertThat(route.distanceKm()).isEqualTo(0.42);
        assertThat(route.coordinates()).hasSize(3);
        assertThat(route.coordinates().getFirst()).isEqualTo(new RoutePoint(37.52841, 126.93262));
        assertThat(route.coordinates().getLast()).isEqualTo(new RoutePoint(37.53001, 126.92905));
        server.verify();
    }

    @Test
    void summary에_distance가_없으면_0km() {
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                {"features":[{"properties":{"summary":{}},"geometry":{"coordinates":[[126.9326,37.5284],[126.9326,37.5284]]}}]}
                """, MediaType.APPLICATION_JSON));

        assertThat(orsClient.getWalkingRoute(FROM, FROM).distanceKm()).isZero();
    }

    @Test
    void ORS_에러코드_2010이면_ROUTE_POINT_NOT_FOUND() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"code\":2010,\"message\":\"Could not find routable point\"},\"info\":{}}"));

        assertThatThrownBy(() -> orsClient.getWalkingRoute(FROM, TO))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("ROUTE_POINT_NOT_FOUND");
    }

    @Test
    void ORS가_429면_ROUTE_RATE_LIMIT_EXCEEDED() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> orsClient.getWalkingRoute(FROM, TO))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessage("ROUTE_RATE_LIMIT_EXCEEDED");
    }

    @Test
    void 그_외_ORS_오류는_ROUTE_FAILED() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"code\":2009,\"message\":\"Route could not be found\"}}"));

        assertThatThrownBy(() -> orsClient.getWalkingRoute(FROM, TO))
                .isInstanceOf(BadGatewayException.class)
                .hasMessage("ROUTE_FAILED");
    }

    @Test
    void 타임아웃은_ROUTE_FAILED() {
        server.expect(requestTo(URL)).andRespond(withException(new java.net.SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> orsClient.getWalkingRoute(FROM, TO))
                .isInstanceOf(BadGatewayException.class)
                .hasMessage("ROUTE_FAILED");
    }

    @Test
    void 키가_없으면_호출하지_않고_ROUTE_FAILED() {
        OrsClient noKeyClient = new OrsClient(RestClient.create("https://ors.test"), "");

        assertThatThrownBy(() -> noKeyClient.getWalkingRoute(FROM, TO))
                .isInstanceOf(BadGatewayException.class)
                .hasMessage("ROUTE_FAILED");
    }
}
