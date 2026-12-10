package com.jule.practical.config;

import com.hubspot.jackson3.datatype.protobuf.ProtobufModule;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Jackson protobuf 支持
 */
@Configuration
public class JacksonProtobufSupport {


    @Bean
    public JsonMapperBuilderCustomizer protobufCustomizer() {
        return builder -> builder.addModule(new ProtobufModule());
    }
}