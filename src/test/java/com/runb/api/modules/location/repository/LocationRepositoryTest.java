package com.runb.api.modules.location.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.runb.api.modules.location.entity.Location;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * 실제 서울 자치구 경계(Flyway V2)로 자치구 판정이 맞게 되는지 확인
 * 테스트 DB도 Flyway가 V1 -> V2 순서로 적용되므로 서울 25개 구가 이미 들어있음
 * -> 따로 자치구 데이터를 만들지 않고, 실제 서울 장소 좌표로 경로를 만들어 확인
 *
 * WKT는 "경도 위도" 순서 (CoordinateRequest의 위도, 경도 순서와 반대)
 */
@SpringBootTest
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용
@Transactional  // 저장하는 건 없지만 다른 테스트와 같은 방식으로 맞춤
class LocationRepositoryTest {

    @Autowired
    private LocationRepository locationRepository;

    @Test
    void 여의도공원_안을_달리면_영등포구로_판정된다() {
        // 여의도 공원 안의 짧은 길 (약 417m)
        String path = "LINESTRING(126.9220 37.5260, 126.9260 37.5280)";

        List<Location> locations = locationRepository.findTop2ByPathOrderByOverlapDesc(path);

        // 한 구에서만 달렸으니 결과는 1개
        assertThat(locations).hasSize(1);
        assertThat(locations.get(0).getName()).isEqualTo("영등포구");
    }

    @Test
    void 올림픽공원_안을_달리면_송파구로_판정된다() {
        // 올림픽공원 안의 짧은 길 (약 553m)
        String path = "LINESTRING(127.1210 37.5190, 127.1260 37.5220)";

        List<Location> locations = locationRepository.findTop2ByPathOrderByOverlapDesc(path);

        assertThat(locations).hasSize(1);
        assertThat(locations.get(0).getName()).isEqualTo("송파구");
    }

    @Test
    void 강남역을_가로지르면_강남구가_대표_서초구가_두번째로_판정된다() {
        // 강남역 근처를 동서로 가로지르는 길 (약 1,769m)
        // 강남대로를 경계로 서쪽은 서초구(약 674m), 동쪽은 강남구(약 1,094m)
        String path = "LINESTRING(127.0200 37.4979, 127.0400 37.4979)";

        List<Location> locations = locationRepository.findTop2ByPathOrderByOverlapDesc(path);

        // 많이 지나간 순서대로 2개: 첫 번째가 대표 자치구(location), 두 번째가 location2
        assertThat(locations).hasSize(2);
        assertThat(locations.get(0).getName()).isEqualTo("강남구");
        assertThat(locations.get(1).getName()).isEqualTo("서초구");
    }

    @Test
    void 서울_밖을_달리면_자치구를_찾지_못한다() {
        // 성남시 판교 근처 (서울 밖)
        String path = "LINESTRING(127.1050 37.3950, 127.1150 37.3950)";

        List<Location> locations = locationRepository.findTop2ByPathOrderByOverlapDesc(path);

        // 빈 목록 → GpsCourseService가 COURSE_LOCATION_NOT_FOUND로 거절함
        assertThat(locations).isEmpty();
    }
}
