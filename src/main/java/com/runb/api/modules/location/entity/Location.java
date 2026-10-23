package com.runb.api.modules.location.entity;

import com.runb.api.global.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.locationtech.jts.geom.MultiPolygon;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "LOCATION")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class Location extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", columnDefinition = "INT UNSIGNED")
    private Long id;

    @Column(name = "name", length = 10, nullable = false)
    private String name;

    @Column(name = "code", length = 3, nullable = false)
    private String code;

    @Column(name = "sigungu", length = 10, nullable = true)
    private String sigungu;

    @Column(name = "boundary", columnDefinition = "geometry(MultiPolygon, 4326)", nullable = false)
    private MultiPolygon boundary;
}
