package com.qst.smartbuildings;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 建筑安全智能监控平台启动类
 */
@SpringBootApplication
@MapperScan("com.qst.smartbuildings.mapper")
@EnableScheduling
public class SmartBuildingsApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartBuildingsApplication.class, args);
        System.out.println("""

                ==================================================
                  建筑安全智能监控平台服务端启动成功
                  REST API : http://localhost:8080
                  Swagger  : http://localhost:8080/swagger-ui.html
                  TCP 接入 : 0.0.0.0:8888
                ==================================================
                """);
    }
}
