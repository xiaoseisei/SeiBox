package com.seibox.seibox;

import com.seibox.seibox.community.CommunityCacheProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(CommunityCacheProperties.class)
public class SeiBoxApplication {

    public static void main(String[] args) {
        SpringApplication.run(SeiBoxApplication.class, args);
    }
}
