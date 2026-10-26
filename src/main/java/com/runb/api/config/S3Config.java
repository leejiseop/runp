package com.runb.api.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProviderChain;
import software.amazon.awssdk.auth.credentials.EnvironmentVariableCredentialsProvider;
import software.amazon.awssdk.auth.credentials.ProfileCredentialsProvider;
import software.amazon.awssdk.auth.credentials.SystemPropertyCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration
public class S3Config {

    // Lightsail 인스턴스에는 IAM Role 을 붙일 수 없어서 인스턴스 메타데이터(IMDS) 자격증명은 쓸 수 없다.
    // SDK 기본 체인은 키가 없으면 IMDS 까지 내려가 원인을 알기 어려운 오류를 내므로, 체인에서 IMDS 를 뺀다.
    //   서버(dev/prod): deploy/.env 의 AWS_ACCESS_KEY_ID / AWS_SECRET_ACCESS_KEY
    //   개발자 PC: 위 환경변수 또는 ~/.aws/credentials 프로필(AWS_PROFILE)
    @Bean
    public AwsCredentialsProvider awsCredentialsProvider() {
        return AwsCredentialsProviderChain.of(
                EnvironmentVariableCredentialsProvider.create(),
                SystemPropertyCredentialsProvider.create(),
                ProfileCredentialsProvider.create()
        );
    }

    // 업로드 확인(HeadObject)용. 자격증명은 실제 요청 시점에 읽으므로 키가 없어도 앱은 뜬다.
    @Bean
    public S3Client s3Client(@Value("${aws.region}") String region, AwsCredentialsProvider credentialsProvider) {
        return S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(credentialsProvider)
                .build();
    }

    // presigned URL 서명은 로컬 계산이라 S3 를 호출하지 않는다.
    @Bean
    public S3Presigner s3Presigner(@Value("${aws.region}") String region, AwsCredentialsProvider credentialsProvider) {
        return S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(credentialsProvider)
                .build();
    }

}
