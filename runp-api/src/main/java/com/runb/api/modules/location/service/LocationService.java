package com.runb.api.modules.location.service;

import com.runb.api.modules.location.dto.LocationListResponse;
import com.runb.api.modules.location.dto.LocationResponse;
import com.runb.api.modules.location.repository.LocationRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LocationService {

    private final LocationRepository locationRepository;

    /**
     * 자치구 목록 조회
     * 1. DB에서 삭제되지 않은 구를 이름 가나다순으로, 코드·이름만 응답 상자(LocationResponse)로 꺼냄 (25개)
     *    -> 경계(boundary) 같은 큰 값은 처음부터 들고 오지 않음
     * 2. 명세 모양 { "locations": [...] } 에 맞게 LocationListResponse 로 감싸서 돌려줌
     */
    public LocationListResponse getLocations() {
        List<LocationResponse> locations = locationRepository.findAllLocationResponses();

        return new LocationListResponse(locations);
    }
}
