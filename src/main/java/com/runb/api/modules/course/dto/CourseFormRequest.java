package com.runb.api.modules.course.dto;

import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.modules.course.entity.CourseType;
import java.util.List;

/**
 * GPS 등록과 그리기 등록의 요청 양식이 함께 가진 칸
 * 서비스의 공통 저장 로직이 두 양식을 같은 방식으로 읽을 수 있게 해 줌
 */
public interface CourseFormRequest {
    String courseName();
    String description();
    String photoKey();
    CourseType courseType();
    Integer distanceM();
    List<CoordinateRequest> path();
    Long terrainTagId();
    Long surfaceTagId();
    Long restroomTagId();
    String etcTag();
    String thumbnailKey();
}
