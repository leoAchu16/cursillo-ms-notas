package org.cursillo.cursillomsfeaturea;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching
@EntityScan(basePackages = {"org.cursillo.commons.entities", "org.cursillo.cursillomsfeaturea"})
public class CursilloMsFeatureAApplication extends SpringBootServletInitializer {
    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(CursilloMsFeatureAApplication.class);
    }

    public static void main(String[] args) {
        SpringApplication.run(CursilloMsFeatureAApplication.class, args);
    }
}