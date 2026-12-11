package com.jule.practical.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * Jackson 全局序列化配置：把 Java 的 Long / long 统一输出为 JSON 字符串。
 *
 * <p>背景：预设设备主键使用 MyBatis-Plus 的 assign_id（雪花算法），数值可达 19 位，
 * 超过 JavaScript 的 Number.MAX_SAFE_INTEGER（2^53-1 ≈ 16 位）。
 * 若按 JSON 数字输出，前端 JSON.parse 会立刻丢失精度，导致编辑 / 删除打到错误的记录上。
 *
 * <p>处理方式：响应里的所有 Long 字段（id、deviceId、total 等）一律序列化为字符串，
 * 例如 {@code {"id":2131270558720696322}} 变为 {@code {"id":"2131270558720696322"}}。
 * 请求侧无需改动——Spring 的查询参数绑定和 Jackson 反序列化都能把数字或数字字符串转回 Long。
 *
 * <p>注意：不能使用 {@code write-numbers-as-strings} 把所有数字都转成字符串，
 * 否则业务状态码 code 也会变成字符串，前端的 {@code code === 200} 判断会失效。
 */
@Configuration
public class JacksonLongSupport {

    /**
     * 注册 Long → 字符串 的序列化器。
     * 与 {@link JacksonProtobufSupport} 相同，通过 JsonMapperBuilderCustomizer 装配。
     */
    @Bean
    public JsonMapperBuilderCustomizer longAsStringCustomizer() {
        return builder -> builder.addModule(new SimpleModule("long-as-string")
                .addSerializer(Long.class, LongAsStringSerializer.INSTANCE)
                .addSerializer(Long.TYPE, LongAsStringSerializer.INSTANCE));
    }

    /**
     * 把 Long 写成 JSON 字符串的序列化器。
     * 为 null 时写 null，其余情况写十进制字符串，保证位数不丢失。
     */
    static final class LongAsStringSerializer extends ValueSerializer<Long> {

        static final LongAsStringSerializer INSTANCE = new LongAsStringSerializer();

        @Override
        public void serialize(Long value, JsonGenerator gen, SerializationContext context)
                throws JacksonException {
            if (value == null) {
                gen.writeNull();
            } else {
                gen.writeString(Long.toString(value));
            }
        }
    }
}
